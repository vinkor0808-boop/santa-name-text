package dev.crystalcounter;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Map;

/** Small list in the top-left corner: "Name  12". */
public final class CrystalHud {
	private static final int MAX_LINES = 8;

	private CrystalHud() {}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		if (!CrystalCounter.hudEnabled) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) return;

		List<Map.Entry<String, Integer>> entries = CrystalCounter.sortedEntries();
		if (entries.isEmpty()) return;

		Font font = mc.font;
		int x = 4;
		int y = 4;
		g.drawString(font, "Crystals", x, y, 0xFFD67CFF, true);
		y += 11;
		int shown = 0;
		for (Map.Entry<String, Integer> e : entries) {
			if (shown++ >= MAX_LINES) break;
			String name = e.getKey();
			String count = String.valueOf(e.getValue());
			g.drawString(font, name, x, y, 0xFFFFFFFF, true);
			g.drawString(font, count, x + font.width(name) + 6, y, 0xFFFF77FF, true);
			y += 10;
		}
	}
}
