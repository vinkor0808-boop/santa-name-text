package de.santa.oresim;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

/** Schlichte Glas-Bausteine (nur ganze GUI-Pixel, keine Matrix-Tricks). */
final class Ui {
    private Ui() {}

    static final int TEXT = 0xFFF2F3F7;
    static final int TEXT_DIM = 0xFF9BA1AE;
    static final int TEXT_FAINT = 0xFF6B7180;

    static int a(int rgb, int alpha) { return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF); }

    static int mix(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * t);
        int g = Math.round(((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * t);
        int b = Math.round((c1 & 255) + ((c2 & 255) - (c1 & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------ Rundungen

    private static final Map<Integer, float[][][]> CORNERS = new HashMap<>();

    /** [0]=Abdeckung aussen, [1]=Abdeckung innen (Radius-1), je r x r Pixel der Ecke oben links. */
    private static float[][][] corner(int r) {
        return CORNERS.computeIfAbsent(r, rr -> {
            float[][][] t = new float[2][rr][rr];
            int S = 4;
            for (int py = 0; py < rr; py++) {
                for (int px = 0; px < rr; px++) {
                    int o = 0, in = 0;
                    for (int sy = 0; sy < S; sy++) {
                        for (int sx = 0; sx < S; sx++) {
                            double dx = rr - (px + (sx + 0.5) / S);
                            double dy = rr - (py + (sy + 0.5) / S);
                            double d = Math.sqrt(dx * dx + dy * dy);
                            if (d <= rr) o++;
                            if (d <= rr - 1) in++;
                        }
                    }
                    t[0][py][px] = o / (float) (S * S);
                    t[1][py][px] = in / (float) (S * S);
                }
            }
            return t;
        });
    }

    private static int scale(int argb, float f) {
        int al = Math.round(((argb >>> 24) & 255) * f);
        return al <= 0 ? 0 : (al << 24) | (argb & 0xFFFFFF);
    }

    private static void px(DrawContext ctx, int x, int y, int argb) {
        if ((argb >>> 24) != 0) ctx.fill(x, y, x + 1, y + 1, argb);
    }

    /** Abgerundetes, kantengeglaettetes Rechteck mit Fuellung und 1px Rand. */
    static void round(DrawContext ctx, int x, int y, int w, int h, int r, int fill, int border) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(1, Math.min(r, Math.min(w, h) / 2));
        boolean hasB = (border >>> 24) != 0;
        int bw = hasB ? 1 : 0;
        ctx.fill(x + r, y + bw, x + w - r, y + h - bw, fill);
        ctx.fill(x + bw, y + r, x + r, y + h - r, fill);
        ctx.fill(x + w - r, y + r, x + w - bw, y + h - r, fill);
        if (hasB) {
            ctx.fill(x + r, y, x + w - r, y + 1, border);
            ctx.fill(x + r, y + h - 1, x + w - r, y + h, border);
            ctx.fill(x, y + r, x + 1, y + h - r, border);
            ctx.fill(x + w - 1, y + r, x + w, y + h - r, border);
        }
        float[][][] c = corner(r);
        for (int j = 0; j < r; j++) {
            for (int i = 0; i < r; i++) {
                float o = c[0][j][i], in = hasB ? c[1][j][i] : c[0][j][i];
                int bc = hasB ? scale(border, Math.max(0, o - in)) : 0;
                int fc = scale(fill, in);
                int[] xs = {x + i, x + w - 1 - i};
                int[] ys = {y + j, y + h - 1 - j};
                for (int xx : xs) {
                    for (int yy : ys) {
                        px(ctx, xx, yy, bc);
                        px(ctx, xx, yy, fc);
                    }
                }
            }
        }
    }

    /** Glas-Panel: Schatten, dunkler Koerper, Haarlinie, Glanz. */
    static void glass(DrawContext ctx, int x, int y, int w, int h, int r) {
        round(ctx, x - 2, y - 1, w + 4, h + 5, r + 2, 0x18000000, 0);
        round(ctx, x - 1, y, w + 2, h + 2, r + 1, 0x22000000, 0);
        round(ctx, x, y, w, h, r, 0xD00D1118, 0x48FFFFFF);
        ctx.fillGradient(x + r, y + 1, x + w - r, y + 34, 0x16FFFFFF, 0x00FFFFFF);
    }

    /** Eingelassenes Feld (Eingabe, Regler-Hintergrund). */
    static void well(DrawContext ctx, int x, int y, int w, int h) {
        round(ctx, x, y, w, h, Math.min(6, h / 2), 0x70000000, 0x2AFFFFFF);
    }

    static void text(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, s, x, y, color);
    }

    static void textCentered(DrawContext ctx, String s, int cx, int y, int color) {
        ctx.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer, s, cx, y, color);
    }

    static int textWidth(String s) { return MinecraftClient.getInstance().textRenderer.getWidth(s); }

    // ------------------------------------------------------------ Widgets

    static final class Btn extends ClickableWidget {
        private final Supplier<String> label;
        private final boolean primary;
        private final Supplier<Integer> accent;
        private final Runnable action;

        Btn(int x, int y, int w, int h, Supplier<String> label, boolean primary, Supplier<Integer> accent, Runnable action) {
            super(x, y, w, h, Text.empty());
            this.label = label;
            this.primary = primary;
            this.accent = accent;
            this.action = action;
        }

        @Override
        public void onClick(Click click, boolean doubled) { action.run(); }

        @Override
        protected void renderWidget(DrawContext ctx, int mx, int my, float delta) {
            boolean hov = isHovered();
            int ac = accent.get();
            int fill = primary ? a(ac, hov ? 0xE6 : 0xBE) : a(0xFFFFFF, hov ? 0x2C : 0x16);
            int border = primary ? a(mix(ac, 0xFFFFFFFF, 0.5f), 0xB0) : a(0xFFFFFF, hov ? 0x58 : 0x2E);
            round(ctx, getX(), getY(), getWidth(), getHeight(), 6, fill, border);
            textCentered(ctx, label.get(), getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, TEXT);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }

    static final class Toggle extends ClickableWidget {
        private final String name;
        private final Supplier<Boolean> get;
        private final Consumer<Boolean> set;
        private final Supplier<Integer> accent;

        Toggle(int x, int y, int w, int h, String name, Supplier<Boolean> get, Consumer<Boolean> set, Supplier<Integer> accent) {
            super(x, y, w, h, Text.empty());
            this.name = name;
            this.get = get;
            this.set = set;
            this.accent = accent;
        }

        @Override
        public void onClick(Click click, boolean doubled) { set.accept(!get.get()); }

        @Override
        protected void renderWidget(DrawContext ctx, int mx, int my, float delta) {
            boolean on = get.get();
            round(ctx, getX(), getY(), getWidth(), getHeight(), 6, a(0xFFFFFF, isHovered() ? 0x24 : 0x12), a(0xFFFFFF, 0x2A));
            int tx = getX() + 6, ty = getY() + (getHeight() - 8) / 2;
            round(ctx, tx, ty, 16, 8, 4, on ? accent.get() : 0xFF454B57, 0);
            int kx = on ? tx + 9 : tx + 1;
            round(ctx, kx, ty + 1, 6, 6, 3, 0xFFFFFFFF, 0);
            text(ctx, name, tx + 22, getY() + (getHeight() - 8) / 2, on ? TEXT : TEXT_DIM);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }

    static final class Slider extends ClickableWidget {
        private final Supplier<String> label;
        private final int min, max;
        private final Supplier<Integer> get;
        private final IntConsumer set;
        private final Supplier<Integer> accent;

        Slider(int x, int y, int w, int h, int min, int max, Supplier<Integer> get, IntConsumer set,
               Supplier<String> label, Supplier<Integer> accent) {
            super(x, y, w, h, Text.empty());
            this.min = min;
            this.max = max;
            this.get = get;
            this.set = set;
            this.label = label;
            this.accent = accent;
        }

        @Override
        public void onClick(Click click, boolean doubled) { apply(click.x()); }

        @Override
        protected void onDrag(Click click, double dx, double dy) { apply(click.x()); }

        private void apply(double mx) {
            float t = (float) ((mx - getX() - 3) / (getWidth() - 6));
            t = t < 0 ? 0 : Math.min(t, 1f);
            set.accept(min + Math.round(t * (max - min)));
        }

        @Override
        protected void renderWidget(DrawContext ctx, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            well(ctx, x, y, w, h);
            float t = (get.get() - min) / (float) (max - min);
            int fw = Math.max(h - 4, Math.round((w - 4) * t));
            round(ctx, x + 2, y + 2, fw, h - 4, 4, a(accent.get(), isHovered() ? 0xD0 : 0xB0), 0);
            textCentered(ctx, label.get(), x + w / 2, y + (h - 8) / 2, TEXT);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }

    static final class Swatch extends ClickableWidget {
        private final int rgb;
        private final Supplier<Integer> current;
        private final Runnable action;

        Swatch(int x, int y, int size, int rgb, Supplier<Integer> current, Runnable action) {
            super(x, y, size, size, Text.empty());
            this.rgb = rgb;
            this.current = current;
            this.action = action;
        }

        @Override
        public void onClick(Click click, boolean doubled) { action.run(); }

        @Override
        protected void renderWidget(DrawContext ctx, int mx, int my, float delta) {
            boolean sel = (current.get() & 0xFFFFFF) == rgb;
            int s = getWidth();
            if (sel) round(ctx, getX() - 2, getY() - 2, s + 4, s + 4, (s + 4) / 2, 0, 0xFFFFFFFF);
            else if (isHovered()) round(ctx, getX() - 2, getY() - 2, s + 4, s + 4, (s + 4) / 2, 0, 0x80FFFFFF);
            round(ctx, getX(), getY(), s, s, s / 2, 0xFF000000 | rgb, 0);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }
}
