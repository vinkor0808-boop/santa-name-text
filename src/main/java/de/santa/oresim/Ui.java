package de.santa.oresim;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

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
    static void round(DrawContext ctx, float fx, float fy, float fw, float fh, float fr, int fill, int border) {
        int x = Math.round(fx), y = Math.round(fy), w = Math.round(fw), h = Math.round(fh), r = Math.round(fr);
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

    static void text(DrawContext ctx, String s, float x, float y, int color) {
        ctx.drawText(MinecraftClient.getInstance().textRenderer, s, Math.round(x), Math.round(y), color, false);
    }

    static void circle(DrawContext ctx, float cx, float cy, float r, int fill) {
        round(ctx, cx - r, cy - r, r * 2, r * 2, r, fill, 0);
    }

    static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    static void textCentered(DrawContext ctx, String s, float cx, float y, int color) {
        text(ctx, s, cx - textWidth(s) / 2f, y, color);
    }

    static int textWidth(String s) { return MinecraftClient.getInstance().textRenderer.getWidth(s); }
}
