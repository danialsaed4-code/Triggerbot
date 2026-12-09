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
    public static final int MODE_CRIT_ONLY = 0, MODE_SMART = 1, MODE_NORMAL = 2;

    public boolean enabled = false;
    public int mode = MODE_CRIT_ONLY;
    public boolean weaponOnly = false;

    // targets
    public boolean players = true, hostile = true, passive = false, other = false;

    // timing: attack charge threshold in percent, reaction delay in ticks
    public int cdMin = 93, cdMax = 100;
    public int delayMin = 0, delayMax = 2;

    // crits
    public int critDelayMin = 0, critDelayMax = 1; // ticks to wait after the fall starts
    public int critMaxWait = 12;                    // smart mode: max ticks to wait for the fall
    public int critCharge = 93;                     // % of attack charge needed before a crit hit (vanilla needs > 90)

    // misses
    public boolean missEnabled = false;
    public int missChance = 10, missGap = 3;

    // look
    public boolean hud = true;
    public int hudPos = 0; // 0 top-left, 1 top-right, 2 bottom-left, 3 bottom-right
    public int theme = 0;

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
        inst.sanitize();
    }

    public static void save() {
        if (inst == null) return;
        try (Writer w = Files.newBufferedWriter(path())) {
            GSON.toJson(inst, w);
        } catch (IOException ignored) {
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // a hand-edited or old config must never push the GUI or the logic out of range
    void sanitize() {
        mode = clamp(mode, 0, 2);
        theme = clamp(theme, 0, 3);
        hudPos = clamp(hudPos, 0, 3);
        cdMin = clamp(cdMin, 50, 100);
        cdMax = clamp(cdMax, 50, 100);
        delayMin = clamp(delayMin, 0, 10);
        delayMax = clamp(delayMax, 0, 10);
        critDelayMin = clamp(critDelayMin, 0, 10);
        critDelayMax = clamp(critDelayMax, 0, 10);
        critMaxWait = clamp(critMaxWait, 0, 20);
        critCharge = clamp(critCharge, 91, 100);
        missChance = clamp(missChance, 0, 100);
        missGap = clamp(missGap, 0, 20);
    }
}
