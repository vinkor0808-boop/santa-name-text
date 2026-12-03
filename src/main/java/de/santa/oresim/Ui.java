package de.santa.oresim;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

/**
 * Liquid-Glass-Bausteine.
 *
 * Abgerundete Formen werden in echten Bildschirmpixeln mit analytischem Anti-Aliasing gezeichnet,
 * dadurch bleiben die Ecken bei jeder GUI-Skalierung glatt.
 */
final class Ui {
    private Ui() {}

    /** Globale Deckkraft (fuer das Einblenden). */
    static float alpha = 1f;

    static final int TEXT = 0xFFF2F3F7;
    static final int TEXT_DIM = 0xFF9BA1AE;
    static final int TEXT_FAINT = 0xFF6B7180;

    // ------------------------------------------------------------ Farben

    static int fade(int argb) {
        if (alpha >= 1f) return argb;
        int a = Math.round(((argb >>> 24) & 255) * Math.max(0f, alpha));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    static int withAlpha(int argb, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (argb & 0xFFFFFF);
    }

    static int scaleAlpha(int argb, float f) {
        return withAlpha(argb, Math.round(((argb >>> 24) & 255) * f));
    }

    static int mix(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a = lerp(c1 >>> 24, c2 >>> 24, t);
        int r = lerp((c1 >> 16) & 255, (c2 >> 16) & 255, t);
        int g = lerp((c1 >> 8) & 255, (c2 >> 8) & 255, t);
        int b = lerp(c1 & 255, c2 & 255, t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerp(int a, int b, float t) { return Math.round(a + (b - a) * t); }

    // ------------------------------------------------------------ Formen

    /** Anti-aliaste Rundung mit optionalem Haarlinien-Rand. Koordinaten in GUI-Einheiten. */
    static void round(DrawContext g, float x, float y, float w, float h, float r, int fill, int border) {
        fill = fade(fill);
        border = fade(border);
        if ((fill >>> 24) == 0 && (border >>> 24) == 0) return;

        Matrix3x2fStack pose = g.getMatrices();
        float sx = pose.m00(), sy = pose.m11(), tx = pose.m20(), ty = pose.m21();
        int gs = Math.max(1, (int) Math.round(MinecraftClient.getInstance().getWindow().getScaleFactor()));

        int x0 = Math.round((sx * x + tx) * gs);
        int y0 = Math.round((sy * y + ty) * gs);
        int x1 = Math.round((sx * (x + w) + tx) * gs);
        int y1 = Math.round((sy * (y + h) + ty) * gs);
        int W = x1 - x0, H = y1 - y0;
        if (W <= 0 || H <= 0) return;

        double R = Math.max(0, Math.min(r * sx * gs, Math.min(W, H) / 2.0));
        double B = (border >>> 24) != 0 ? Math.max(1, Math.round(gs * 0.5 * sx)) : 0;

        pose.pushMatrix();
        pose.identity();
        pose.scale(1f / gs, 1f / gs);
        raster(g, x0, y0, W, H, R, B, fill, border);
        pose.popMatrix();
    }

    static void rect(DrawContext g, float x, float y, float w, float h, float r, int fill) {
        round(g, x, y, w, h, r, fill, 0);
    }

    private static void raster(DrawContext g, int X, int Y, int W, int H, double R, double B, int fill, int border) {
        int rc = (int) Math.ceil(R);
        int b = (int) Math.round(B);
        boolean hasB = b > 0;

        if (W - 2 * rc > 0) {
            if (hasB) {
                span(g, X + rc, Y, W - 2 * rc, b, border);
                span(g, X + rc, Y + H - b, W - 2 * rc, b, border);
                span(g, X + rc, Y + b, W - 2 * rc, H - 2 * b, fill);
            } else {
                span(g, X + rc, Y, W - 2 * rc, H, fill);
            }
        }
        int midH = H - 2 * rc;
        if (midH > 0 && rc > 0) {
            if (hasB) {
                span(g, X, Y + rc, b, midH, border);
                span(g, X + b, Y + rc, rc - b, midH, fill);
                span(g, X + W - b, Y + rc, b, midH, border);
                span(g, X + W - rc, Y + rc, rc - b, midH, fill);
            } else {
                span(g, X, Y + rc, rc, midH, fill);
                span(g, X + W - rc, Y + rc, rc, midH, fill);
            }
        }
        if (rc <= 0) return;

        for (int j = 0; j < rc; j++) {
            double cy = j + 0.5;
            double dy = Math.max(R - cy, 0);
            int runStart = -1;
            for (int i = 0; i < rc; i++) {
                double cx = i + 0.5;
                double dx = Math.max(R - cx, 0);
                double d = Math.sqrt(dx * dx + dy * dy);
                double outer = clamp(R - d + 0.5);
                double in = hasB ? clamp(R - B - d + 0.5) : outer;
                if (hasB && (cy < B || cx < B)) in = Math.min(in, clamp(Math.min(cy, cx) - B + 0.5));
                if (in >= 0.999 && outer >= 0.999) {
                    if (runStart < 0) runStart = i;
                    continue;
                }
                if (runStart >= 0) {
                    corners(g, X, Y, W, H, runStart, j, i - runStart, fill);
                    runStart = -1;
                }
                if (hasB && outer - in > 0.001) corners(g, X, Y, W, H, i, j, 1, scaleAlpha(border, (float) (outer - in)));
                if (in > 0.001) corners(g, X, Y, W, H, i, j, 1, scaleAlpha(fill, (float) in));
            }
            if (runStart >= 0) corners(g, X, Y, W, H, runStart, j, rc - runStart, fill);
        }
    }

    private static void corners(DrawContext g, int X, int Y, int W, int H, int i, int j, int len, int color) {
        if ((color >>> 24) == 0) return;
        int left = X + i;
        int right = X + W - i - len;
        int top = Y + j;
        int bottom = Y + H - 1 - j;
        span(g, left, top, len, 1, color);
        span(g, right, top, len, 1, color);
        span(g, left, bottom, len, 1, color);
        span(g, right, bottom, len, 1, color);
    }

    private static void span(DrawContext g, int x, int y, int w, int h, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        g.fill(x, y, x + w, y + h, color);
    }

    private static double clamp(double v) { return v < 0 ? 0 : Math.min(v, 1); }

    // ------------------------------------------------------------ Glas

    /** Liquid-Glass-Panel: weicher Schatten, milchiger Koerper, Haarlinie und Glanz oben. */
    static void glass(DrawContext g, float x, float y, float w, float h, float r) {
        for (int k = 1; k <= 5; k++) {
            round(g, x - k, y - k + 2, w + 2 * k, h + 2 * k, r + k, withAlpha(0, 14), 0);
        }
        round(g, x, y, w, h, r, withAlpha(0x0E1119, 0xC8), withAlpha(0xFFFFFF, 0x42));
        round(g, x + 1, y + 1, w - 2, Math.min(h * 0.45f, 56), Math.max(0, r - 1), withAlpha(0xFFFFFF, 0x0C), 0);
        round(g, x + r, y + 0.5f, w - 2 * r, 1, 0.5f, withAlpha(0xFFFFFF, 0x38), 0);
    }

    /** Eingelassenes Glas-Feld (Eingabe, Regler-Hintergrund). */
    static void well(DrawContext g, float x, float y, float w, float h, float r) {
        round(g, x, y, w, h, r, withAlpha(0x000000, 0x66), withAlpha(0xFFFFFF, 0x26));
    }

    static void text(DrawContext g, String s, float x, float y, int color) {
        g.drawText(MinecraftClient.getInstance().textRenderer, s, Math.round(x), Math.round(y), fade(color), false);
    }

    static void textCentered(DrawContext g, String s, float cx, float y, int color) {
        int w = MinecraftClient.getInstance().textRenderer.getWidth(s);
        text(g, s, cx - w / 2f, y, color);
    }

    static int textWidth(String s) { return MinecraftClient.getInstance().textRenderer.getWidth(s); }

    // ------------------------------------------------------------ Widgets

    /** Glas-Button. */
    static class Btn extends ClickableWidget {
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
            int a = accent.get() & 0xFFFFFF;
            int fill, border;
            if (primary) {
                fill = withAlpha(a, hov ? 0xE0 : 0xB8);
                border = withAlpha(mix(0xFF000000 | a, 0xFFFFFFFF, 0.55f), 0xC0);
            } else {
                fill = withAlpha(0xFFFFFF, hov ? 0x2A : 0x14);
                border = withAlpha(0xFFFFFF, hov ? 0x55 : 0x2C);
            }
            round(ctx, getX(), getY(), getWidth(), getHeight(), getHeight() / 2f, fill, border);
            textCentered(ctx, label.get(), getX() + getWidth() / 2f, getY() + (getHeight() - 8) / 2f + 0.5f, TEXT);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }

    /** Schalter mit Beschriftung und Schiebeknopf. */
    static final class Toggle extends ClickableWidget {
        private final String name;
        private final Supplier<Boolean> get;
        private final Consumer<Boolean> set;
        private final Supplier<Integer> accent;
        private float anim = -1f;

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
            if (anim < 0f) anim = on ? 1f : 0f;
            anim += ((on ? 1f : 0f) - anim) * 0.35f;
            int a = accent.get() & 0xFFFFFF;
            round(ctx, getX(), getY(), getWidth(), getHeight(), getHeight() / 2f,
                    withAlpha(0xFFFFFF, isHovered() ? 0x22 : 0x12), withAlpha(0xFFFFFF, 0x2A));
            // Knopfleiste
            int tw = 18, th = 10;
            float tx = getX() + 6, ty = getY() + (getHeight() - th) / 2f;
            round(ctx, tx, ty, tw, th, th / 2f, mix(0xFF4A505C, 0xFF000000 | a, anim), 0);
            float kx = tx + 1.5f + anim * (tw - th);
            round(ctx, kx, ty + 1.5f, th - 3, th - 3, (th - 3) / 2f, 0xFFFFFFFF, 0);
            text(ctx, name, tx + tw + 6, getY() + (getHeight() - 8) / 2f + 0.5f, on ? TEXT : TEXT_DIM);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }

    /** Ziehbarer Regler mit Beschriftung im Balken. */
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
            float t = (float) ((mx - getX() - 4) / (getWidth() - 8));
            t = t < 0 ? 0 : Math.min(t, 1f);
            set.accept(min + Math.round(t * (max - min)));
        }

        @Override
        protected void renderWidget(DrawContext ctx, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            well(ctx, x, y, w, h, h / 2f);
            float t = (get.get() - min) / (float) (max - min);
            int a = accent.get() & 0xFFFFFF;
            float fw = Math.max(h - 4, (w - 4) * t);
            round(ctx, x + 2, y + 2, fw, h - 4, (h - 4) / 2f, withAlpha(a, isHovered() ? 0xC8 : 0xA8), 0);
            round(ctx, x + 2 + 1, y + 2 + 0.5f, Math.max(0, fw - 2), (h - 4) * 0.45f, (h - 4) / 4f, withAlpha(0xFFFFFF, 0x30), 0);
            textCentered(ctx, label.get(), x + w / 2f, y + (h - 8) / 2f + 0.5f, TEXT);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }

    /** Runder Farbpunkt. */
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
            if (sel) round(ctx, getX() - 1.5f, getY() - 1.5f, s + 3, s + 3, (s + 3) / 2f, 0, withAlpha(0xFFFFFF, 0xF0));
            else if (isHovered()) round(ctx, getX() - 1, getY() - 1, s + 2, s + 2, (s + 2) / 2f, 0, withAlpha(0xFFFFFF, 0x80));
            round(ctx, getX(), getY(), s, s, s / 2f, 0xFF000000 | rgb, 0);
            round(ctx, getX() + 2, getY() + 1, s - 4, s * 0.4f, s * 0.2f, withAlpha(0xFFFFFF, 0x38), 0);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
    }
}
