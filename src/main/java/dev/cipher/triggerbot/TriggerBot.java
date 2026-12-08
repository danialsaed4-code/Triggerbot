// Java 21 | Fabric 1.21.4 client mod | attack logic (Yarn mappings)
package dev.cipher.triggerbot;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;

import java.util.Random;

public final class TriggerBot {
    private static final Random RNG = new Random();

    private static Entity last_target;
    private static int reaction_left;
    private static float threshold = 1.0f;
    private static int crit_wait;
    private static int crit_delay_left = -1;
    private static int hits_since_miss;

    private TriggerBot() {}

    private static int rnd(int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        return lo + RNG.nextInt(hi - lo + 1);
    }

    private static void reset() {
        last_target = null;
        reaction_left = 0;
        crit_wait = 0;
        crit_delay_left = -1;
    }

    private static void new_roll(TBConfig c) {
        threshold = rnd(c.cdMin, c.cdMax) / 100f;
        crit_wait = 0;
        crit_delay_left = -1;
    }

    private static boolean allowed(TBConfig c, MinecraftClient mc, Entity e) {
        if (e == null || e == mc.player || !e.isAlive()) return false;
        if (e instanceof PlayerEntity p) return c.players && !p.isSpectator();
        if (e instanceof Monster) return c.hostile;
        if (e instanceof MobEntity) return c.passive;
        return c.other && e.isAttackable();
    }

    private static boolean holding_weapon(ClientPlayerEntity p) {
        ItemStack s = p.getMainHandStack();
        return s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.AXES);
    }

    // vanilla crit preconditions, minus cooldown and sprint
    private static boolean can_crit(ClientPlayerEntity p, Entity t) {
        return !p.isOnGround() && !p.isClimbing() && !p.isTouchingWater()
                && !p.hasStatusEffect(StatusEffects.BLINDNESS) && !p.hasVehicle()
                && t instanceof LivingEntity;
    }

    public static void tick(MinecraftClient mc) {
        TBConfig c = TBConfig.get();
        ClientPlayerEntity p = mc.player;
        if (!c.enabled || p == null || mc.world == null || mc.interactionManager == null
                || mc.currentScreen != null || p.isSpectator() || p.isUsingItem()) {
            reset();
            return;
        }
        if (!(mc.crosshairTarget instanceof EntityHitResult hit)) { reset(); return; }
        Entity t = hit.getEntity();
        if (!allowed(c, mc, t)) { reset(); return; }
        if (c.weaponOnly && !holding_weapon(p)) return;

        if (t != last_target) {
            last_target = t;
            reaction_left = rnd(c.delayMin, c.delayMax);
            new_roll(c);
        }
        if (reaction_left > 0) { reaction_left--; return; }
        if (p.getAttackCooldownProgress(0.5f) < threshold) return;

        // smart crits: airborne + not sprinting -> wait for the falling phase
               if (c.critOnly) {
            if (p.isSprinting() || !can_crit(p, t) || p.fallDistance <= 0f) return;
            if (crit_delay_left < 0) crit_delay_left = rnd(c.critDelayMin, c.critDelayMax);
            if (crit_delay_left > 0) { crit_delay_left--; return; }
        } else
                   if (c.smartCrits && !p.isSprinting() && can_crit(p, t)) {
            if (p.fallDistance <= 0f) {
                if (crit_wait++ < c.critMaxWait) return; // still rising, timeout -> hit anyway
            } else {
                if (crit_delay_left < 0) crit_delay_left = rnd(c.critDelayMin, c.critDelayMax);
                if (crit_delay_left > 0) { crit_delay_left--; return; }
            }
        }

        // planned miss: air swing, cooldown resets like a real whiff
        if (c.missEnabled && hits_since_miss >= c.missGap && RNG.nextInt(100) < c.missChance) {
            p.swingHand(Hand.MAIN_HAND);
            p.resetLastAttackedTicks();
            hits_since_miss = 0;
            new_roll(c);
            return;
        }

        mc.interactionManager.attackEntity(p, t);
        p.swingHand(Hand.MAIN_HAND);
        hits_since_miss++;
        new_roll(c);
    }
}
