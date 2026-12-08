// Java 21 | Fabric 1.21.4 client mod | config (JSON in .minecraft/config/triggerbot.json)
package dev.cipher.triggerbot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class TBConfig {
    // main / targets
    public boolean enabled = false;
    public boolean players = true;
    public boolean hostile = true;   // net.minecraft.entity.mob.Monster
    public boolean passive = false;  // other MobEntity (animals, villagers, golems)
    public boolean other = false;    // non-mob, non-player (armor stands, boats, crystals...)
    public boolean weaponOnly = false;

    // timing (percent of attack cooldown, ticks)
    public int cdMin = 90, cdMax = 100;
    public int delayMin = 0, delayMax = 2; // reaction delay after crosshair lands on a new target

    // crits
    public boolean smartCrits = true;
    public int critDelayMin = 0, critDelayMax = 1; // ticks after fall starts
    public int critMaxWait = 12;                    // max ticks to wait for fall while rising
    public boolean critOnly = false;
    
    // misses
    public boolean missEnabled = false;
    public int missChance = 10; // percent
    public int missGap = 3;     // min hits between misses

    private static TBConfig inst;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("triggerbot.json");
    }

    public static TBConfig get() {
        if (inst == null) load();
        return inst;
    }

    public static void load() {
        try (Reader r = Files.newBufferedReader(path())) {
            inst = GSON.fromJson(r, TBConfig.class);
        } catch (Exception e) {
            inst = null;
        }
        if (inst == null) inst = new TBConfig();
    }

    public static void save() {
        if (inst == null) return;
        try (Writer w = Files.newBufferedWriter(path())) {
            GSON.toJson(inst, w);
        } catch (IOException ignored) {
        }
    }
}
