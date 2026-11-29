package dev.crystalcounter.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2fStack;

/**
 * Glass UI primitives.
 *
 * Rounded shapes are rasterised in real screen pixels (not GUI pixels) with analytic
 * anti-aliasing, so corners stay perfectly smooth at every GUI scale.
 */
public final class Ui {
	private Ui() {}

	/** Global opacity multiplier, used for fade-in animations. */
	public static float alpha = 1f;

	public static final int TEXT = 0xFFF2F3F7;
	public static final int TEXT_DIM = 0xFF9BA1AE;
	public static final int TEXT_FAINT = 0xFF6B7180;

	// ---------------------------------------------------------------- colours

	public static int fade(int argb) {
		if (alpha >= 1f) return argb;
		int a = Math.round(((argb >>> 24) & 255) * Math.max(0f, alpha));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	public static int withAlpha(int argb, int a) {
		return (Math.max(0, Math.min(255, a)) << 24) | (argb & 0xFFFFFF);
	}

	public static int scaleAlpha(int argb, float f) {
		int a = Math.round(((argb >>> 24) & 255) * f);
		return withAlpha(argb, a);
	}

	public static int mix(int c1, int c2, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int a = lerp(c1 >>> 24, c2 >>> 24, t);
		int r = lerp((c1 >> 16) & 255, (c2 >> 16) & 255, t);
		int g = lerp((c1 >> 8) & 255, (c2 >> 8) & 255, t);
		int b = lerp(c1 & 255, c2 & 255, t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int lerp(int a, int b, float t) {
		return Math.round(a + (b - a) * t);
	}

	public static long millis() {
		return System.nanoTime() / 1_000_000L;
	}

	/** Frame-rate independent exponential approach. */
	public static float approach(float current, float target, float speed, float dtSeconds) {
		return current + (target - current) * (1f - (float) Math.exp(-speed * dtSeconds));
	}

	// ---------------------------------------------------------------- shapes

	public static void rect(GuiGraphics g, float x, float y, float w, float h, float r, int fill) {
		round(g, x, y, w, h, r, fill, 0);
	}

	public static void circle(GuiGraphics g, float cx, float cy, float radius, int fill) {
		round(g, cx - radius, cy - radius, radius * 2, radius * 2, radius, fill, 0);
	}

	/**
	 * Anti-aliased rounded rectangle with optional hairline border.
	 * Coordinates are GUI units; the current pose (translate/scale) is respected.
	 */
	public static void round(GuiGraphics g, float x, float y, float w, float h, float r, int fill, int border) {
		fill = fade(fill);
		border = fade(border);
		if ((fill >>> 24) == 0 && (border >>> 24) == 0) return;

		Matrix3x2fStack pose = g.pose();
		float sx = pose.m00(), sy = pose.m11(), tx = pose.m20(), ty = pose.m21();
		int gs = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());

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

	private static void raster(GuiGraphics g, int X, int Y, int W, int H, double R, double B, int fill, int border) {
		int rc = (int) Math.ceil(R);
		int b = (int) Math.round(B);
		boolean hasB = b > 0;
		int inner = hasB ? border : fill;

		// central vertical band (full height)
		if (W - 2 * rc > 0) {
			if (hasB) {
				span(g, X + rc, Y, W - 2 * rc, b, border);
				span(g, X + rc, Y + H - b, W - 2 * rc, b, border);
				span(g, X + rc, Y + b, W - 2 * rc, H - 2 * b, fill);
			} else {
				span(g, X + rc, Y, W - 2 * rc, H, fill);
			}
		}
		// left / right bands between the corners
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

		// corners, per pixel with coverage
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
				// straight edges inside the corner box (beyond the arc) still need the border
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

	/** Draws a horizontal run (local corner coords) mirrored into all four corners. */
	private static void corners(GuiGraphics g, int X, int Y, int W, int H, int i, int j, int len, int color) {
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

	private static void span(GuiGraphics g, int x, int y, int w, int h, int color) {
		if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
		g.fill(x, y, x + w, y + h, color);
	}

	private static double clamp(double v) {
		return v < 0 ? 0 : Math.min(v, 1);
	}

	// ---------------------------------------------------------------- composites

	/** Liquid-glass panel: soft shadow, translucent body, hairline border and top sheen. */
	public static void glass(GuiGraphics g, float x, float y, float w, float h, float r, float opacity) {
		for (int k = 1; k <= 4; k++) {
			round(g, x - k, y - k + 2, w + 2 * k, h + 2 * k, r + k, withAlpha(0, Math.round(16 * opacity)), 0);
		}
		round(g, x, y, w, h, r, withAlpha(0x0E1119, Math.round(0xC4 * opacity)), withAlpha(0xFFFFFF, Math.round(0x40 * opacity)));
		// sheen: brighter upper half, fading highlight line
		round(g, x + 1, y + 1, w - 2, Math.min(h * 0.5f, 40), Math.max(0, r - 1), withAlpha(0xFFFFFF, Math.round(0x0B * opacity)), 0);
		round(g, x + r, y + 0.5f, w - 2 * r, 1, 0.5f, withAlpha(0xFFFFFF, Math.round(0x30 * opacity)), 0);
	}

	public static void text(GuiGraphics g, String s, float x, float y, int color) {
		g.drawString(Minecraft.getInstance().font, s, Math.round(x), Math.round(y), fade(color), false);
	}

	public static void textShadow(GuiGraphics g, String s, float x, float y, int color) {
		g.drawString(Minecraft.getInstance().font, s, Math.round(x), Math.round(y), fade(color), true);
	}

	public static void textCentered(GuiGraphics g, String s, float cx, float y, int color) {
		int w = Minecraft.getInstance().font.width(s);
		text(g, s, cx - w / 2f, y, color);
	}

	public static boolean inside(double mx, double my, float x, float y, float w, float h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}
}
