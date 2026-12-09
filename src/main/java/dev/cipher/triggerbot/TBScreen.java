// Java 21 | Fabric 1.21.4 client mod | window-style settings GUI + on-screen indicator (Yarn mappings)
package dev.cipher.triggerbot;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public final class TBScreen extends Screen {
    // accent pairs per theme: {primary, secondary}
    private static final int[][] THEMES = {
            {0xFF8B5CF6, 0xFF6366F1}, {0xFF0EA5E9, 0xFF06B6D4}, {0xFF10B981, 0xFF22C55E}, {0xFFF43F5E, 0xFFF97316}
    };
    private static final String[] THEME_NAMES = {"Фиолет", "Океан", "Мята", "Закат"};
    private static final String[] MODE_NAMES = {"Только криты", "Умные криты", "Обычный"};
    private static final String[] TABS = {"Главная", "Цели", "Тайминг", "Криты", "Промахи", "Вид"};
    private static final String[] CORNERS = {"Лев. верх", "Прав. верх", "Лев. низ", "Прав. низ"};

    private static final int C_BG = 0xF0111119, C_SIDE = 0xFF171722, C_CARD = 0xFF1D1D2B, C_CARD_HI = 0xFF272739;
    private static final int C_TXT = 0xFFEDEDF7, C_DIM = 0xFF8D8DA6, C_OFF = 0xFF3B3B52, C_WHITE = 0xFFFFFFFF;
    private static final int C_ON = 0xFF4ADE80, C_BAD = 0xFFF87171;

    private static final int WIN_W = 360, WIN_H = 224, TITLE_H = 26, SIDE_W = 84, PAD = 10, GAP = 4;

    private static int tab = 0;
    private static int win_x = -1, win_y = -1; // -1: not placed yet

    private final Screen parent;
    private final List<WItem> items = new ArrayList<>();
    private int ww, wh;
    private long t_open, t_last;
    private float dt, fade;
    private boolean moving;
    private int move_dx, move_dy;
    private WItem active;

    public TBScreen(Screen parent) {
        super(Text.literal("Триггербот"));
        this.parent = parent;
    }

    // ---------- drawing helpers (pure math + DrawContext.fill) ----------

    static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int out = 0;
        for (int sh = 24; sh >= 0; sh -= 8) {
            int ca = (a >>> sh) & 255, cb = (b >>> sh) & 255;
            out |= (Math.round(ca + (cb - ca) * t) & 255) << sh;
        }
        return out;
    }

    static int with_alpha(int argb, float k) {
        int a = Math.round(((argb >>> 24) & 255) * Math.max(0f, Math.min(1f, k)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    // rounded rectangle from 1px rows; r = 0 gives a plain rectangle
    static void rrect(DrawContext c, int x, int y, int w, int h, int r, int col) {
        if (w <= 0 || h <= 0 || (col >>> 24) == 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            c.fill(x, y, x + w, y + h, col);
            return;
        }
        c.fill(x, y + r, x + w, y + h - r, col);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(r * (double) r - dy * dy));
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, col);
            c.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, col);
        }
    }

    static void hgrad(DrawContext c, int x, int y, int w, int h, int c1, int c2) {
        int step = 4;
        for (int i = 0; i < w; i += step) {
            c.fill(x + i, y, x + Math.min(w, i + step), y + h, mix(c1, c2, (i + step / 2f) / w));
        }
    }

    // Russian plural for ticks: 1 тик, 2 тика, 5 тиков
    static String fmt_ticks(int v) {
        int m10 = v % 10, m100 = v % 100;
        String w = (m10 == 1 && m100 != 11) ? "тик"
                : (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) ? "тика" : "тиков";
        return v + " " + w;
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int acc1() {
        return THEMES[TBConfig.get().theme][0];
    }

    private static int acc2() {
        return THEMES[TBConfig.get().theme][1];
    }

    private int fd(int col) {
        return with_alpha(col, fade);
    }

    private void rr(DrawContext c, int x, int y, int w, int h, int r, int col) {
        rrect(c, x, y, w, h, r, fd(col));
    }

    private void tx(DrawContext c, String s, int x, int y, int col, boolean shadow) {
        int col2 = fd(col);
        if ((col2 >>> 24) < 8) return; // alpha below 4 is drawn opaque by the font renderer
        c.drawText(textRenderer, s, x, y, col2, shadow);
    }

    private void txc(DrawContext c, String s, int cx, int y, int col, boolean shadow) {
        tx(c, s, cx - textRenderer.getWidth(s) / 2, y, col, shadow);
    }

    private void btn(DrawContext c, int bx, int by, boolean plus, boolean hov) {
        rr(c, bx, by, 14, 10, 3, hov ? mix(C_CARD_HI, acc1(), 0.5f) : C_CARD_HI);
        int cx = bx + 7, cy = by + 5;
        rr(c, cx - 3, cy, 7, 1, 0, C_WHITE);
        if (plus) rr(c, cx, cy - 3, 1, 7, 0, C_WHITE);
    }

    private List<String> wrap(String s, int max_w) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && textRenderer.getWidth(next) > max_w) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    // ---------- layout ----------

    private int close_x() {
        return win_x + ww - 60;
    }

    private int tab_y(int i) {
        return win_y + TITLE_H + 6 + i * 22;
    }

    private void clamp_window() {
        win_x = Math.max(0, Math.min(win_x, width - ww));
        win_y = Math.max(0, Math.min(win_y, height - wh));
    }

    private void lay_out() {
        int cx = win_x + SIDE_W + PAD, cw = ww - SIDE_W - 2 * PAD, cy = win_y + TITLE_H + PAD;
        for (WItem it : items) {
            it.x = cx;
            it.y = cy;
            it.w = cw;
            cy += it.height() + GAP;
        }
    }

    private static String mode_note(int m) {
        return switch (m) {
            case TBConfig.MODE_CRIT_ONLY -> "Бьёт только в падении после прыжка. Стоишь на земле или бежишь в спринте - не бьёт.";
            case TBConfig.MODE_SMART -> "Ждёт падения ради крита. Если не дождался или ты на земле, бьёт обычным ударом.";
            default -> "Бьёт сразу, как зарядится удар. Криты не учитываются.";
        };
    }

    private void build_items() {
        TBConfig c = TBConfig.get();
        items.clear();
        active = null;
        switch (tab) {
            case 0 -> {
                items.add(new WToggle("Триггербот", "Автоудар по цели в прицеле", () -> c.enabled, v -> c.enabled = v));
                items.add(new WSegment("Режим удара", MODE_NAMES, () -> c.mode, v -> c.mode = v));
                items.add(new WNote(() -> mode_note(c.mode)));
                items.add(new WToggle("Только меч и топор", "С пустой рукой и предметами не бьёт", () -> c.weaponOnly, v -> c.weaponOnly = v));
            }
            case 1 -> {
                items.add(new WToggle("Игроки", "Другие игроки на сервере", () -> c.players, v -> c.players = v));
                items.add(new WToggle("Враждебные мобы", "Зомби, скелеты, криперы и т.п.", () -> c.hostile, v -> c.hostile = v));
                items.add(new WToggle("Мирные мобы", "Животные, жители, големы", () -> c.passive, v -> c.passive = v));
                items.add(new WToggle("Прочие сущности", "Стойки для брони, лодки, кристаллы", () -> c.other, v -> c.other = v));
            }
            case 2 -> {
                items.add(new WNote(() -> "Бьёт, когда заряд удара достиг случайного значения между от и до. В режимах с критами меньше 93% не работает."));
                items.add(new WSlider("Заряд удара от", 50, 100, v -> v + "%", () -> c.cdMin,
                        v -> { c.cdMin = v; if (c.cdMax < v) c.cdMax = v; }));
                items.add(new WSlider("Заряд удара до", 50, 100, v -> v + "%", () -> c.cdMax,
                        v -> { c.cdMax = v; if (c.cdMin > v) c.cdMin = v; }));
                items.add(new WSlider("Реакция на цель от", 0, 10, TBScreen::fmt_ticks, () -> c.delayMin,
                        v -> { c.delayMin = v; if (c.delayMax < v) c.delayMax = v; }));
                items.add(new WSlider("Реакция на цель до", 0, 10, TBScreen::fmt_ticks, () -> c.delayMax,
                        v -> { c.delayMax = v; if (c.delayMin > v) c.delayMin = v; }));
            }
            case 3 -> {
                items.add(new WNote(() -> "Для режимов Только криты и Умные криты. 20 тиков = 1 секунда."));
                items.add(new WSlider("Пауза в падении от", 0, 10, TBScreen::fmt_ticks, () -> c.critDelayMin,
                        v -> { c.critDelayMin = v; if (c.critDelayMax < v) c.critDelayMax = v; }));
                items.add(new WSlider("Пауза в падении до", 0, 10, TBScreen::fmt_ticks, () -> c.critDelayMax,
                        v -> { c.critDelayMax = v; if (c.critDelayMin > v) c.critDelayMin = v; }));
                items.add(new WSlider("Заряд удара для крита", 91, 100, v -> v + "%", () -> c.critCharge, v -> c.critCharge = v));
                items.add(new WSlider("Умные: ждать падение не дольше", 0, 20, TBScreen::fmt_ticks, () -> c.critMaxWait,
                        v -> c.critMaxWait = v));
            }
            case 4 -> {
                items.add(new WToggle("Холостые взмахи", "Иногда машет мимо, как живой игрок", () -> c.missEnabled, v -> c.missEnabled = v));
                items.add(new WSlider("Шанс промаха", 0, 100, v -> v + "%", () -> c.missChance, v -> c.missChance = v));
                items.add(new WSlider("Ударов между промахами", 0, 20, v -> String.valueOf(v), () -> c.missGap, v -> c.missGap = v));
            }
            default -> {
                items.add(new WToggle("Индикатор на экране", "Статус бота в углу экрана", () -> c.hud, v -> c.hud = v));
                items.add(new WSegment("Угол индикатора", CORNERS, () -> c.hudPos, v -> c.hudPos = v));
                items.add(new WSegment("Цвет меню", THEME_NAMES, () -> c.theme, v -> c.theme = v));
            }
        }
    }

    // ---------- Screen ----------

    @Override
    protected void init() {
        ww = Math.min(WIN_W, width - 8);
        wh = Math.min(WIN_H, height - 8);
        if (win_x < 0) {
            win_x = (width - ww) / 2;
            win_y = (height - wh) / 2;
        }
        clamp_window();
        t_open = System.currentTimeMillis();
        t_last = System.nanoTime();
        build_items();
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - t_last) / 1.0e9f);
        t_last = now;
        float k = Math.min(1f, (System.currentTimeMillis() - t_open) / 180f);
        fade = 1f - (1f - k) * (1f - k);

        clamp_window();
        lay_out();
        TBConfig cfg = TBConfig.get();

        rr(c, 0, 0, width, height, 0, 0x88000000);
        for (int i = 3; i >= 1; i--) rr(c, win_x - i, win_y - i, ww + 2 * i, wh + 2 * i, 9 + i, 0x16000000);
        rr(c, win_x, win_y, ww, wh, 9, C_BG);

        // title bar: logo, name, state badge, close button, accent line
        rr(c, win_x + 10, win_y + 7, 12, 12, 4, acc1());
        txc(c, "T", win_x + 16, win_y + 9, C_WHITE, true);
        String title = "Триггербот";
        tx(c, title, win_x + 28, win_y + 9, C_TXT, true);
        int px = win_x + 28 + textRenderer.getWidth(title) + 8;
        boolean on = cfg.enabled;
        rr(c, px, win_y + 6, 38, 14, 7, mix(C_CARD, on ? C_ON : C_BAD, 0.22f));
        txc(c, on ? "вкл" : "выкл", px + 19, win_y + 9, on ? C_ON : C_BAD, false);
        int cbx = close_x(), cby = win_y + 5;
        rr(c, cbx, cby, 50, 16, 6, in(mx, my, cbx, cby, 50, 16) ? mix(C_CARD_HI, C_BAD, 0.4f) : C_CARD);
        txc(c, "Закрыть", cbx + 25, cby + 4, C_TXT, false);
        hgrad(c, win_x + 10, win_y + TITLE_H - 2, ww - 20, 1, fd(acc1()), fd(acc2()));

        // sidebar
        rr(c, win_x + 6, win_y + TITLE_H, SIDE_W - 6, wh - TITLE_H - 6, 7, C_SIDE);
        for (int i = 0; i < TABS.length; i++) {
            int ty = tab_y(i);
            boolean sel = i == tab;
            if (sel) {
                rr(c, win_x + 8, ty, SIDE_W - 10, 20, 5, mix(C_SIDE, acc1(), 0.3f));
                rr(c, win_x + 8, ty + 4, 3, 12, 1, acc1());
            } else if (in(mx, my, win_x + 8, ty, SIDE_W - 10, 20)) {
                rr(c, win_x + 8, ty, SIDE_W - 10, 20, 5, C_CARD);
            }
            tx(c, TABS[i], win_x + 17, ty + 6, sel ? C_TXT : C_DIM, sel);
        }
        tx(c, "G: вкл/выкл", win_x + 12, win_y + wh - 36, C_DIM, false);
        tx(c, "RShift: меню", win_x + 12, win_y + wh - 24, C_DIM, false);

        for (WItem it : items) it.draw(c, mx, my);
    }

    @Override
    public boolean mouseClicked(double mxd, double myd, int button) {
        if (button != 0) return super.mouseClicked(mxd, myd, button);
        int mx = (int) Math.floor(mxd), my = (int) Math.floor(myd);
        if (in(mx, my, close_x(), win_y + 5, 50, 16)) {
            close();
            return true;
        }
        for (int i = 0; i < TABS.length; i++) {
            if (in(mx, my, win_x + 8, tab_y(i), SIDE_W - 10, 20)) {
                if (tab != i) {
                    tab = i;
                    build_items();
                }
                return true;
            }
        }
        lay_out();
        for (WItem it : items) {
            if (it.hit(mx, my)) {
                if (it.click(mx, my)) active = it;
                return true;
            }
        }
        if (in(mx, my, win_x, win_y, ww, TITLE_H)) {
            moving = true;
            move_dx = mx - win_x;
            move_dy = my - win_y;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mxd, double myd, int button, double dx, double dy) {
        if (moving) {
            win_x = (int) mxd - move_dx;
            win_y = (int) myd - move_dy;
            clamp_window();
            return true;
        }
        if (active != null) {
            active.drag((int) Math.floor(mxd));
            return true;
        }
        return super.mouseDragged(mxd, myd, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mxd, double myd, int button) {
        moving = false;
        active = null;
        TBConfig.save();
        return super.mouseReleased(mxd, myd, button);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void removed() {
        TBConfig.save();
    }

    // ---------- widgets ----------

    private abstract class WItem {
        int x, y, w;

        abstract int height();

        abstract void draw(DrawContext c, int mx, int my);

        boolean click(int mx, int my) {
            return false;
        }

        void drag(int mx) {
        }

        boolean hit(int mx, int my) {
            return in(mx, my, x, y, w, height());
        }
    }

    private final class WToggle extends WItem {
        private final String label, hint;
        private final BooleanSupplier get;
        private final Consumer<Boolean> set;
        private float anim = -1f;

        WToggle(String label, String hint, BooleanSupplier get, Consumer<Boolean> set) {
            this.label = label;
            this.hint = hint;
            this.get = get;
            this.set = set;
        }

        @Override
        int height() {
            return 28;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            boolean on = get.getAsBoolean();
            if (anim < 0f) anim = on ? 1f : 0f;
            anim += ((on ? 1f : 0f) - anim) * Math.min(1f, dt * 16f);
            rr(c, x, y, w, 28, 6, hit(mx, my) ? C_CARD_HI : C_CARD);
            tx(c, label, x + 9, y + 5, C_TXT, true);
            tx(c, hint, x + 9, y + 16, C_DIM, false);
            int sx = x + w - 36, sy = y + 7;
            rr(c, sx, sy, 28, 14, 7, mix(C_OFF, acc1(), anim));
            rr(c, sx + 2 + Math.round(anim * 14), sy + 2, 10, 10, 5, C_WHITE);
        }

        @Override
        boolean click(int mx, int my) {
            set.accept(!get.getAsBoolean());
            return false;
        }
    }

    private final class WSegment extends WItem {
        private final String label;
        private final String[] opts;
        private final IntSupplier get;
        private final IntConsumer set;

        WSegment(String label, String[] opts, IntSupplier get, IntConsumer set) {
            this.label = label;
            this.opts = opts;
            this.get = get;
            this.set = set;
        }

        @Override
        int height() {
            return 34;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            tx(c, label, x + 2, y + 1, C_DIM, false);
            int by = y + 13, bh = 20;
            rr(c, x, by, w, bh, 6, C_CARD);
            int sel = get.getAsInt();
            for (int i = 0; i < opts.length; i++) {
                int sx = x + i * w / opts.length, ex = x + (i + 1) * w / opts.length;
                if (i == sel) {
                    rr(c, sx + 2, by + 2, ex - sx - 4, bh - 4, 5, acc1());
                } else if (in(mx, my, sx, by, ex - sx, bh)) {
                    rr(c, sx + 2, by + 2, ex - sx - 4, bh - 4, 5, C_CARD_HI);
                }
                txc(c, opts[i], (sx + ex) / 2, by + 6, i == sel ? C_WHITE : C_DIM, i == sel);
            }
        }

        @Override
        boolean click(int mx, int my) {
            if (my >= y + 13 && my < y + 33) {
                set.accept(Math.max(0, Math.min(opts.length - 1, (mx - x) * opts.length / w)));
            }
            return false;
        }
    }

    private final class WSlider extends WItem {
        private final String label;
        private final int min, max;
        private final IntFunction<String> fmt;
        private final IntSupplier get;
        private final IntConsumer set;

        WSlider(String label, int min, int max, IntFunction<String> fmt, IntSupplier get, IntConsumer set) {
            this.label = label;
            this.min = min;
            this.max = max;
            this.fmt = fmt;
            this.get = get;
            this.set = set;
        }

        @Override
        int height() {
            return 30;
        }

        private int bar_x() {
            return x + 26;
        }

        private int bar_w() {
            return w - 52;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            int v = get.getAsInt();
            rr(c, x, y, w, 30, 6, C_CARD);
            tx(c, label, x + 9, y + 4, C_TXT, true);
            String s = fmt.apply(v);
            tx(c, s, x + w - 9 - textRenderer.getWidth(s), y + 4, acc1(), true);
            int cy = y + 16, bx = bar_x(), bw = bar_w();
            btn(c, x + 8, cy, false, in(mx, my, x + 6, y + 14, 18, 14));
            btn(c, x + w - 22, cy, true, in(mx, my, x + w - 24, y + 14, 18, 14));
            rr(c, bx, cy + 3, bw, 4, 2, C_OFF);
            int fw = Math.round((v - min) * (float) bw / Math.max(1, max - min));
            if (fw > 0) rr(c, bx, cy + 3, fw, 4, 2, acc1());
            int kx = Math.max(bx - 1, Math.min(bx + bw - 7, bx + fw - 4));
            rr(c, kx, cy, 8, 10, 4, C_WHITE);
        }

        @Override
        boolean click(int mx, int my) {
            if (my < y + 14 || my >= y + 28) return false;
            if (mx >= x + 6 && mx < x + 24) {
                set.accept(Math.max(min, get.getAsInt() - 1));
                return false;
            }
            if (mx >= x + w - 24 && mx < x + w - 6) {
                set.accept(Math.min(max, get.getAsInt() + 1));
                return false;
            }
            if (mx >= x + 24 && mx < x + w - 24) {
                drag(mx);
                return true;
            }
            return false;
        }

        @Override
        void drag(int mx) {
            float t = (mx - bar_x()) / (float) Math.max(1, bar_w());
            set.accept(min + Math.round(Math.max(0f, Math.min(1f, t)) * (max - min)));
        }
    }

    private final class WNote extends WItem {
        private final Supplier<String> text;

        WNote(Supplier<String> text) {
            this.text = text;
        }

        @Override
        int height() {
            return wrap(text.get(), w - 4).size() * 10 + 2;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            int yy = y + 1;
            for (String line : wrap(text.get(), w - 4)) {
                tx(c, line, x + 2, yy, C_DIM, false);
                yy += 10;
            }
        }
    }

    // ---------- on-screen indicator ----------

    public static void draw_hud(DrawContext c) {
        TBConfig cfg = TBConfig.get();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!cfg.hud || mc.player == null || mc.currentScreen instanceof TBScreen) return;
        TextRenderer tr = mc.textRenderer;
        String l1 = cfg.enabled ? "Триггербот включён" : "Триггербот выключен";
        String l2 = !cfg.enabled ? "G: включить"
                : TriggerBot.state.isEmpty() ? MODE_NAMES[cfg.mode] : MODE_NAMES[cfg.mode] + ": " + TriggerBot.state;
        int w = Math.max(tr.getWidth(l1), tr.getWidth(l2)) + 22, h = 28;
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        int x = (cfg.hudPos & 1) == 0 ? 6 : sw - w - 6;
        int y = (cfg.hudPos & 2) == 0 ? 6 : sh - h - 6;
        rrect(c, x, y, w, h, 6, 0xC0111119);
        rrect(c, x + 5, y + 5, 3, h - 10, 1, cfg.enabled ? C_ON : C_BAD);
        c.drawText(tr, l1, x + 13, y + 5, C_TXT, true);
        c.drawText(tr, l2, x + 13, y + 16, C_DIM, false);
    }
                    }
