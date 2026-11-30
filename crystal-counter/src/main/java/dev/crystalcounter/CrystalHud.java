package dev.crystalcounter;

import dev.crystalcounter.ui.HudEditorScreen;
import dev.crystalcounter.ui.Ui;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Map;

/** All movable HUD widgets: the crystal list and the FPS pill. */
public final class CrystalHud {
	public static final int MARGIN = 4;

	public static final List<Map.Entry<String, Integer>> PREVIEW = List.of(
			Map.entry("Gegner", 14), Map.entry("Teammate", 9), Map.entry("Du", 6));

	public static final Element CRYSTALS = new CrystalList();
	public static final Element FPS = new FpsPill();
	public static final List<Element> ELEMENTS = List.of(CRYSTALS, FPS);

	private CrystalHud() {}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
		if (mc.screen instanceof HudEditorScreen) return;
		for (Element e : ELEMENTS) {
			if (e.visible(false)) e.render(g, false);
		}
	}

	// ------------------------------------------------------------------ base

	/** A widget with a fractional position and its own scale. */
	public abstract static class Element {
		public abstract String name();

		public abstract boolean visible(boolean editor);

		/** Unscaled size {w, h}. */
		public abstract float[] size(boolean editor);

		protected abstract void drawContent(GuiGraphics g, float w, float h, boolean editor);

		public abstract float fracX();

		public abstract float fracY();

		public abstract float scale();

		public abstract void setFrac(float x, float y);

		public abstract void setScale(float s);

		public abstract void resetLayout();

		/** On-screen box {x, y, w, h}. */
		public float[] bounds(int screenW, int screenH, boolean editor) {
			float[] s = size(editor);
			float w = s[0] * scale(), h = s[1] * scale();
			float x = MARGIN + fracX() * Math.max(0, screenW - w - 2 * MARGIN);
			float y = MARGIN + fracY() * Math.max(0, screenH - h - 2 * MARGIN);
			return new float[]{x, y, w, h};
		}

		/** Moves the box so its top-left lands at (x, y). */
		public void setPos(float x, float y, int screenW, int screenH, boolean editor) {
			float[] b = bounds(screenW, screenH, editor);
			float freeW = Math.max(1, screenW - b[2] - 2 * MARGIN);
			float freeH = Math.max(1, screenH - b[3] - 2 * MARGIN);
			setFrac(clamp01((x - MARGIN) / freeW), clamp01((y - MARGIN) / freeH));
		}

		public void render(GuiGraphics g, boolean editor) {
			float[] s = size(editor);
			float[] b = bounds(g.guiWidth(), g.guiHeight(), editor);
			g.pose().pushMatrix();
			g.pose().translate(b[0], b[1]);
			g.pose().scale(scale(), scale());
			drawContent(g, s[0], s[1], editor);
			g.pose().popMatrix();
		}
	}

	private static float clamp01(float f) {
		return Math.max(0f, Math.min(1f, f));
	}

	// ------------------------------------------------------------------ crystal list

	private static final class CrystalList extends Element {
		private static final int PAD = 6;
		private static final int ROW = 12;
		private static final int TITLE = 13;

		private List<Map.Entry<String, Integer>> entries(boolean editor) {
			List<Map.Entry<String, Integer>> real = CrystalCounter.sortedEntries();
			return editor && real.isEmpty() ? PREVIEW : real;
		}

		@Override
		public String name() {
			return "Crystals";
		}

		@Override
		public boolean visible(boolean editor) {
			return CrystalConfig.get().hudEnabled && !entries(editor).isEmpty();
		}

		@Override
		public float[] size(boolean editor) {
			CrystalConfig cfg = CrystalConfig.get();
			Font font = Minecraft.getInstance().font;
			List<Map.Entry<String, Integer>> list = entries(editor);
			int n = Math.min(list.size(), cfg.maxEntries);
			int nameW = cfg.hudTitle ? font.width("CRYSTALS") + 8 : 0;
			int pillW = 0;
			for (int i = 0; i < n; i++) {
				nameW = Math.max(nameW, font.width(list.get(i).getKey()));
				pillW = Math.max(pillW, font.width(String.valueOf(list.get(i).getValue())) + 8);
			}
			float w = Math.max(84, PAD + nameW + 10 + pillW + PAD);
			float h = PAD + (cfg.hudTitle ? TITLE : 0) + Math.max(1, n) * ROW - 2 + PAD;
			return new float[]{w, h};
		}

		@Override
		protected void drawContent(GuiGraphics g, float w, float h, boolean editor) {
			CrystalConfig cfg = CrystalConfig.get();
			Font font = Minecraft.getInstance().font;
			int accent = cfg.accentColor();

			if (cfg.hudBackground && cfg.hudOpacity > 0.01f) Ui.glass(g, 0, 0, w, h, 6, cfg.hudOpacity);

			float cy = PAD;
			if (cfg.hudTitle) {
				Ui.circle(g, PAD + 2.5f, cy + 3.5f, 2.5f, accent);
				Ui.textShadow(g, "CRYSTALS", PAD + 9, cy, Ui.TEXT_DIM);
				cy += TITLE;
			}
			List<Map.Entry<String, Integer>> list = entries(editor);
			int n = Math.min(list.size(), cfg.maxEntries);
			for (int i = 0; i < n; i++) {
				Map.Entry<String, Integer> e = list.get(i);
				String count = String.valueOf(e.getValue());
				Ui.textShadow(g, e.getKey(), PAD, cy + 1, Ui.TEXT);
				int pw = font.width(count) + 8;
				float px = w - PAD - pw;
				Ui.round(g, px, cy - 0.5f, pw, 10, 5, Ui.withAlpha(accent, i == 0 ? 0xE6 : 0x8C), 0);
				Ui.text(g, count, px + 4, cy + 1, 0xFFFFFFFF);
				cy += ROW;
			}
		}

		@Override
		public float fracX() { return CrystalConfig.get().hudX; }

		@Override
		public float fracY() { return CrystalConfig.get().hudY; }

		@Override
		public float scale() { return CrystalConfig.get().hudScale; }

		@Override
		public void setFrac(float x, float y) {
			CrystalConfig.get().hudX = x;
			CrystalConfig.get().hudY = y;
		}

		@Override
		public void setScale(float s) { CrystalConfig.get().hudScale = s; }

		@Override
		public void resetLayout() { CrystalConfig.get().resetHudLayout(); }
	}

	// ------------------------------------------------------------------ fps pill

	private static final class FpsPill extends Element {
		private static final int PAD = 6;
		private static final int H = 16;

		@Override
		public String name() {
			return "FPS";
		}

		@Override
		public boolean visible(boolean editor) {
			return CrystalConfig.get().fpsEnabled;
		}

		private static String number() {
			return String.valueOf(Minecraft.getInstance().getFps());
		}

		@Override
		public float[] size(boolean editor) {
			Font font = Minecraft.getInstance().font;
			// reserve room for 3 digits so the pill doesn't jitter
			int numW = Math.max(font.width(number()), font.width("000"));
			return new float[]{PAD + 7 + numW + 3 + font.width("FPS") + PAD, H};
		}

		@Override
		protected void drawContent(GuiGraphics g, float w, float h, boolean editor) {
			CrystalConfig cfg = CrystalConfig.get();
			Font font = Minecraft.getInstance().font;
			int fps = Minecraft.getInstance().getFps();
			int dot = fps >= 120 ? 0xFF30D158 : fps >= 60 ? 0xFFFFD60A : 0xFFFF453A;

			if (cfg.hudBackground && cfg.hudOpacity > 0.01f) Ui.glass(g, 0, 0, w, h, h / 2f, cfg.hudOpacity);

			Ui.circle(g, PAD + 2.5f, h / 2f, 2.5f, dot);
			String num = number();
			int numW = Math.max(font.width(num), font.width("000"));
			float tx = PAD + 7;
			Ui.textShadow(g, num, tx + numW - font.width(num), (h - 8) / 2f + 0.5f, Ui.TEXT);
			Ui.textShadow(g, "FPS", tx + numW + 3, (h - 8) / 2f + 0.5f, Ui.TEXT_DIM);
		}

		@Override
		public float fracX() { return CrystalConfig.get().fpsX; }

		@Override
		public float fracY() { return CrystalConfig.get().fpsY; }

		@Override
		public float scale() { return CrystalConfig.get().fpsScale; }

		@Override
		public void setFrac(float x, float y) {
			CrystalConfig.get().fpsX = x;
			CrystalConfig.get().fpsY = y;
		}

		@Override
		public void setScale(float s) { CrystalConfig.get().fpsScale = s; }

		@Override
		public void resetLayout() { CrystalConfig.get().resetFpsLayout(); }
	}
}
