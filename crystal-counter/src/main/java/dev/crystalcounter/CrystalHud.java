package dev.crystalcounter;

import dev.crystalcounter.ui.Ui;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Map;

/** The in-game counter list, drawn as a small glass card. */
public final class CrystalHud {
	public static final int MARGIN = 4;
	private static final int PAD = 6;
	private static final int ROW = 12;
	private static final int TITLE = 13;

	public static final List<Map.Entry<String, Integer>> PREVIEW = List.of(
			Map.entry("Gegner", 14), Map.entry("Teammate", 9), Map.entry("Du", 6));

	private CrystalHud() {}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		CrystalConfig cfg = CrystalConfig.get();
		if (!cfg.hudEnabled) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;
		if (mc.screen instanceof dev.crystalcounter.ui.HudEditorScreen) return;

		List<Map.Entry<String, Integer>> entries = CrystalCounter.sortedEntries();
		if (entries.isEmpty()) return;
		float[] b = bounds(entries, g.guiWidth(), g.guiHeight());
		draw(g, entries, b[0], b[1]);
	}

	/** Unscaled size {w, h} of the card for these entries. */
	public static float[] size(List<Map.Entry<String, Integer>> entries) {
		CrystalConfig cfg = CrystalConfig.get();
		Font font = Minecraft.getInstance().font;
		int n = Math.min(entries.size(), cfg.maxEntries);
		int nameW = cfg.hudTitle ? font.width("CRYSTALS") + 8 : 0;
		int pillW = 0;
		for (int i = 0; i < n; i++) {
			nameW = Math.max(nameW, font.width(entries.get(i).getKey()));
			pillW = Math.max(pillW, font.width(String.valueOf(entries.get(i).getValue())) + 8);
		}
		float w = Math.max(84, PAD + nameW + 10 + pillW + PAD);
		float h = PAD + (cfg.hudTitle ? TITLE : 0) + n * ROW - 2 + PAD;
		return new float[]{w, h};
	}

	/** On-screen box {x, y, w, h} (scaled) for the current config. */
	public static float[] bounds(List<Map.Entry<String, Integer>> entries, int screenW, int screenH) {
		CrystalConfig cfg = CrystalConfig.get();
		float[] s = size(entries);
		float w = s[0] * cfg.hudScale, h = s[1] * cfg.hudScale;
		float x = MARGIN + cfg.hudX * Math.max(0, screenW - w - 2 * MARGIN);
		float y = MARGIN + cfg.hudY * Math.max(0, screenH - h - 2 * MARGIN);
		return new float[]{x, y, w, h};
	}

	public static void draw(GuiGraphics g, List<Map.Entry<String, Integer>> entries, float x, float y) {
		CrystalConfig cfg = CrystalConfig.get();
		Font font = Minecraft.getInstance().font;
		float[] s = size(entries);
		float w = s[0], h = s[1];
		int accent = cfg.accentColor();

		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(cfg.hudScale, cfg.hudScale);

		if (cfg.hudBackground && cfg.hudOpacity > 0.01f) {
			Ui.glass(g, 0, 0, w, h, 6, cfg.hudOpacity);
		}

		float cy = PAD;
		if (cfg.hudTitle) {
			Ui.circle(g, PAD + 2.5f, cy + 3.5f, 2.5f, accent);
			Ui.textShadow(g, "CRYSTALS", PAD + 9, cy, Ui.TEXT_DIM);
			cy += TITLE;
		}

		int n = Math.min(entries.size(), cfg.maxEntries);
		for (int i = 0; i < n; i++) {
			Map.Entry<String, Integer> e = entries.get(i);
			String count = String.valueOf(e.getValue());
			Ui.textShadow(g, e.getKey(), PAD, cy + 1, Ui.TEXT);
			int pw = font.width(count) + 8;
			float px = w - PAD - pw;
			Ui.round(g, px, cy - 0.5f, pw, 10, 5, Ui.withAlpha(accent, i == 0 ? 0xE6 : 0x8C), 0);
			Ui.text(g, count, px + 4, cy + 1, 0xFFFFFFFF);
			cy += ROW;
		}

		g.pose().popMatrix();
	}
}
