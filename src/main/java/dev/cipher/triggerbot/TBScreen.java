// Java 21 | Fabric 1.21.4 client mod | menu screen
package dev.cipher.triggerbot;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class TBScreen extends Screen {
    private static final String[] TABS = {"Targets", "Timing", "Crits", "Misses"};
    private static int tab = 0;
    private final Screen parent;
    private int title_y;

    public TBScreen(Screen parent) {
        super(Text.literal("Trigger Bot"));
        this.parent = parent;
    }

    private static Text onoff(String label, boolean v) {
        return Text.literal(label + ": " + (v ? "§aON" : "§cOFF"));
    }

    private ButtonWidget toggle(int x, int y, int w, String label, BooleanSupplier g, Consumer<Boolean> s) {
        return ButtonWidget.builder(onoff(label, g.getAsBoolean()), b -> {
            boolean v = !g.getAsBoolean();
            s.accept(v);
            b.setMessage(onoff(label, v));
        }).dimensions(x, y, w, 20).build();
    }

    @Override
    protected void init() {
        TBConfig c = TBConfig.get();
        int left = width / 2 - 155, right = width / 2 + 5, full = 310, half = 150;
        int y = Math.max(20, height / 2 - 70);
        title_y = y - 12;

        addDrawableChild(toggle(left, y, full, "Trigger Bot", () -> c.enabled, v -> c.enabled = v));
        y += 26;

        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            addDrawableChild(ButtonWidget.builder(
                    Text.literal((i == tab ? "§e" : "") + TABS[i]),
                    b -> { tab = idx; clearAndInit(); })
                    .dimensions(left + i * 78, y, 76, 20).build());
        }
        y += 28;
        int r1 = y, r2 = y + 24, r3 = y + 48;

        switch (tab) {
            case 0 -> {
                addDrawableChild(toggle(left, r1, half, "Players", () -> c.players, v -> c.players = v));
                addDrawableChild(toggle(right, r1, half, "Hostile mobs", () -> c.hostile, v -> c.hostile = v));
                addDrawableChild(toggle(left, r2, half, "Peaceful mobs", () -> c.passive, v -> c.passive = v));
                addDrawableChild(toggle(right, r2, half, "Other entities", () -> c.other, v -> c.other = v));
                addDrawableChild(toggle(left, r3, full, "Sword/axe only", () -> c.weaponOnly, v -> c.weaponOnly = v));
            }
            case 1 -> {
                addDrawableChild(new ValueSlider(left, r1, half, "Cooldown min", "%", 50, 100, () -> c.cdMin, v -> c.cdMin = v));
                addDrawableChild(new ValueSlider(right, r1, half, "Cooldown max", "%", 50, 100, () -> c.cdMax, v -> c.cdMax = v));
                addDrawableChild(new ValueSlider(left, r2, half, "Delay min", " t", 0, 10, () -> c.delayMin, v -> c.delayMin = v));
                addDrawableChild(new ValueSlider(right, r2, half, "Delay max", " t", 0, 10, () -> c.delayMax, v -> c.delayMax = v));
            }
            case 2 -> {
                addDrawableChild(toggle(left, r1, half, "Smart crits", () -> c.smartCrits, v -> c.smartCrits = v));
                addDrawableChild(toggle(right, r1, half, "Crits only", () -> c.critOnly, v -> c.critOnly = v));
                addDrawableChild(new ValueSlider(left, r2, half, "Crit delay min", " t", 0, 10, () -> c.critDelayMin, v -> c.critDelayMin = v));
                addDrawableChild(new ValueSlider(right, r2, half, "Crit delay max", " t", 0, 10, () -> c.critDelayMax, v -> c.critDelayMax = v));
                addDrawableChild(new ValueSlider(left, r3, full, "Max wait for fall", " t", 0, 20, () -> c.critMaxWait, v -> c.critMaxWait = v));
            }
            case 3 -> {
                addDrawableChild(toggle(left, r1, full, "Misses", () -> c.missEnabled, v -> c.missEnabled = v));
                addDrawableChild(new ValueSlider(left, r2, half, "Miss chance", "%", 0, 100, () -> c.missChance, v -> c.missChance = v));
                addDrawableChild(new ValueSlider(right, r2, half, "Min hits between", "", 0, 20, () -> c.missGap, v -> c.missGap = v));
            }
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close())
                .dimensions(width / 2 - 50, r3 + 30, 100, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, title_y, 0xFFFFFF);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void removed() {
        TBConfig.save();
    }
}
