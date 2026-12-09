// Java 21 | Fabric 1.21.4 client mod | attack logic (Yarn mappings)
package dev.cipher.triggerbot;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;

import java.util.Random;

public final class TriggerBot {
    // short status text for the on-screen indicator
    public static String state = "";

    enum Crit { READY, ON_GROUND, RISING, SPRINT, BAD_CONTEXT }

    private static final Random RNG = new Random();

    private static Entity last_target;
    private static int reaction_left;
    private static float threshold = 1.0f;
    private static int crit_wait;
    private static int crit_delay_left = -1;
    private static int hits_since_miss;

    private TriggerBot() {}

    // pure: could the next hit be a vanilla crit right now (attack cooldown is checked separately)
    static Crit crit_check(boolean on_ground, boolean bad_context, boolean sprinting, double fall_distance) {
        if (bad_context) return Crit.BAD_CONTEXT;
        if (on_ground) return Crit.ON_GROUND;
        if (sprinting) return Crit.SPRINT;
        if (fall_distance <= 0.0) return Crit.RISING;
        return Crit.READY;
    }

    private static String crit_text(Crit c) {
        return switch (c) {
            case READY -> "готов к крит-удару";
            case ON_GROUND -> "ждёт прыжок";
            case RISING -> "ждёт падение";
            case SPRINT -> "отключи спринт";
            case BAD_CONTEXT -> "крит невозможен";
        };
    }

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

    // water, ladders, blindness, riding or a non-living target cancel crits in vanilla
    private static boolean bad_context(ClientPlayerEntity p, Entity t) {
        return p.isClimbing() || p.isTouchingWater() || p.hasStatusEffect(StatusEffects.BLINDNESS)
                || p.hasVehicle() || !(t instanceof LivingEntity);
    }

    // random pause after the fall has started; true when it is time to hit
    private static boolean crit_pause(TBConfig c) {
        if (crit_delay_left < 0) crit_delay_left = rnd(c.critDelayMin, c.critDelayMax);
        if (crit_delay_left > 0) {
            crit_delay_left--;
            state = "пауза перед критом";
            return false;
        }
        return true;
    }

    public static void tick(MinecraftClient mc) {
        TBConfig c = TBConfig.get();
        ClientPlayerEntity p = mc.player;
        if (!c.enabled || p == null || mc.world == null || mc.interactionManager == null) {
            reset();
            state = "";
            return;
        }
        if (mc.currentScreen != null || p.isSpectator() || p.isUsingItem()) {
            reset();
            state = "пауза";
            return;
        }
        if (!(mc.crosshairTarget instanceof EntityHitResult hit)) {
            reset();
            state = "нет цели";
            return;
        }
        Entity t = hit.getEntity();
        if (!allowed(c, mc, t)) {
            reset();
            state = "цель не подходит";
            return;
        }
        if (c.weaponOnly && !holding_weapon(p)) {
            state = "нужен меч или топор";
            return;
        }

        if (t != last_target) {
            last_target = t;
            reaction_left = rnd(c.delayMin, c.delayMax);
            new_roll(c);
        }
        if (reaction_left > 0) {
            reaction_left--;
            state = "реакция";
            return;
        }

        // vanilla crit needs attack charge above 90%; the minimum is set on the Криты tab
        float need = c.mode == TBConfig.MODE_NORMAL ? threshold : Math.max(threshold, c.critCharge / 100f);
        float chg = p.getAttackCooldownProgress(0.5f);
        boolean charged = chg >= need;
        String wait_charge = "зарядка " + Math.round(chg * 100) + "% из " + Math.round(need * 100) + "%";
        Crit cc = crit_check(p.isOnGround(), bad_context(p, t), p.isSprinting(), p.fallDistance);

        if (c.mode == TBConfig.MODE_CRIT_ONLY) {
            // standing, walking on the ground or sprinting: never hit
            if (cc != Crit.READY) {
                crit_delay_left = -1;
                state = crit_text(cc);
                return;
            }
            if (!charged) {
                state = wait_charge;
                return;
            }
            if (!crit_pause(c)) return;
        } else if (c.mode == TBConfig.MODE_SMART) {
            if (!charged) {
                state = wait_charge;
                return;
            }
            if (cc == Crit.RISING && crit_wait++ < c.critMaxWait) {
                state = "ждёт падение";
                return;
            }
            if (cc == Crit.READY && !crit_pause(c)) return;
        } else if (!charged) {
            state = wait_charge;
            return;
        }

        // planned miss: air swing, cooldown resets like a real whiff
        if (c.missEnabled && hits_since_miss >= c.missGap && RNG.nextInt(100) < c.missChance) {
            p.swingHand(Hand.MAIN_HAND);
            p.resetLastAttackedTicks();
            hits_since_miss = 0;
            new_roll(c);
            state = "промах";
            return;
        }

        mc.interactionManager.attackEntity(p, t);
        p.swingHand(Hand.MAIN_HAND);
        hits_since_miss++;
        new_roll(c);
        state = "удар";
    }
}
