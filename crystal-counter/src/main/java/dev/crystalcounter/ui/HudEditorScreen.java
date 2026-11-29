package dev.crystalcounter.ui;

import dev.crystalcounter.CrystalConfig;
import dev.crystalcounter.CrystalCounter;
import dev.crystalcounter.CrystalHud;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Map;

/** Drag the HUD anywhere, scroll to resize, with edge/centre snapping and guides. */
public class HudEditorScreen extends Screen {
	private static final float SNAP = 6f;

	@Nullable
	private final Screen parent;

	private boolean dragging;
	private double grabX, grabY;
	private boolean snapX, snapY;
	private float hover;
	private long scaleShownUntil;
	private long lastFrame = Ui.millis();

	public HudEditorScreen(@Nullable Screen parent) {
		super(Component.literal("HUD verschieben"));
		this.parent = parent;
	}

	private List<Map.Entry<String, Integer>> entries() {
		List<Map.Entry<String, Integer>> real = CrystalCounter.sortedEntries();
		return real.isEmpty() ? CrystalHud.PREVIEW : real;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		// no blur here, so you can see where the HUD sits in the game
		g.fill(0, 0, width, height, 0x48000000);
		for (int x = 0; x < width; x += 16) g.fill(x, 0, x + 1, height, 0x0AFFFFFF);
		for (int y = 0; y < height; y += 16) g.fill(0, y, width, y + 1, 0x0AFFFFFF);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		long now = Ui.millis();
		float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;

		CrystalConfig c = CrystalConfig.get();
		int accent = c.accentColor();
		List<Map.Entry<String, Integer>> list = entries();
		float[] b = CrystalHud.bounds(list, width, height);

		boolean over = Ui.inside(mouseX, mouseY, b[0], b[1], b[2], b[3]);
		hover = Ui.approach(hover, dragging || over ? 1f : 0f, 16f, dt);

		// guides
		if (dragging && snapX) Ui.rect(g, width / 2f - 0.5f, 0, 1, height, 0.5f, Ui.withAlpha(accent, 0xC0));
		if (dragging && snapY) Ui.rect(g, 0, height / 2f - 0.5f, width, 1, 0.5f, Ui.withAlpha(accent, 0xC0));

		CrystalHud.draw(g, list, b[0], b[1]);

		// selection outline
		float pad = 3;
		Ui.round(g, b[0] - pad, b[1] - pad, b[2] + pad * 2, b[3] + pad * 2, 8 * Math.max(0.6f, c.hudScale) + pad,
				Ui.withAlpha(accent, Math.round(0x10 * hover)),
				Ui.withAlpha(Ui.mix(accent, 0xFFFFFFFF, 0.3f), Math.round(0x60 + 0x9F * hover)));

		// scale badge
		if (now < scaleShownUntil || dragging) {
			String s = dragging ? Math.round(b[0]) + ", " + Math.round(b[1]) : Math.round(c.hudScale * 100) + "%";
			float bw = font.width(s) + 12;
			float bx = b[0] + b[2] / 2f - bw / 2f;
			float by = b[1] + b[3] + pad + 5;
			if (by + 14 > height) by = b[1] - pad - 19;
			Ui.round(g, bx, by, bw, 14, 7, 0xD0101420, Ui.withAlpha(accent, 0xA0));
			Ui.text(g, s, bx + 6, by + 3.5f, 0xFFFFFFFF);
		}

		// hint bar
		String hint = "Ziehen: verschieben   ·   Mausrad: Größe   ·   Pfeile: feinjustieren   ·   R: Reset   ·   Esc: fertig";
		if (font.width(hint) + 24 > width) hint = "Ziehen · Mausrad · Pfeile · R · Esc";
		float hw = font.width(hint) + 20;
		float hx = width / 2f - hw / 2f, hy = height - 26;
		Ui.glass(g, hx, hy, hw, 18, 9, 1f);
		Ui.textCentered(g, hint, width / 2f, hy + 5, Ui.TEXT_DIM);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (e.button() == 0) {
			float[] b = CrystalHud.bounds(entries(), width, height);
			if (Ui.inside(e.x(), e.y(), b[0], b[1], b[2], b[3])) {
				dragging = true;
				grabX = e.x() - b[0];
				grabY = e.y() - b[1];
				return true;
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!dragging) return super.mouseDragged(e, dx, dy);
		CrystalConfig c = CrystalConfig.get();
		float[] b = CrystalHud.bounds(entries(), width, height);
		float w = b[2], h = b[3];
		float m = CrystalHud.MARGIN;
		float x = (float) (e.x() - grabX);
		float y = (float) (e.y() - grabY);

		snapX = false;
		snapY = false;
		float cxTarget = width / 2f - w / 2f;
		float cyTarget = height / 2f - h / 2f;
		if (Math.abs(x - m) < SNAP) x = m;
		else if (Math.abs(x - (width - w - m)) < SNAP) x = width - w - m;
		else if (Math.abs(x - cxTarget) < SNAP) { x = cxTarget; snapX = true; }
		if (Math.abs(y - m) < SNAP) y = m;
		else if (Math.abs(y - (height - h - m)) < SNAP) y = height - h - m;
		else if (Math.abs(y - cyTarget) < SNAP) { y = cyTarget; snapY = true; }

		setPos(c, x, y, w, h);
		return true;
	}

	private void setPos(CrystalConfig c, float x, float y, float w, float h) {
		float m = CrystalHud.MARGIN;
		float freeW = Math.max(1, width - w - 2 * m);
		float freeH = Math.max(1, height - h - 2 * m);
		c.hudX = Math.max(0, Math.min(1, (x - m) / freeW));
		c.hudY = Math.max(0, Math.min(1, (y - m) / freeH));
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		dragging = false;
		snapX = snapY = false;
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		CrystalConfig c = CrystalConfig.get();
		// keep the card's centre in place while resizing
		float[] before = CrystalHud.bounds(entries(), width, height);
		float centerX = before[0] + before[2] / 2f, centerY = before[1] + before[3] / 2f;
		c.hudScale = Math.max(0.5f, Math.min(2f, Math.round((c.hudScale + (float) scrollY * 0.05f) * 20f) / 20f));
		float[] after = CrystalHud.bounds(entries(), width, height);
		setPos(c, centerX - after[2] / 2f, centerY - after[3] / 2f, after[2], after[3]);
		scaleShownUntil = Ui.millis() + 900;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		CrystalConfig c = CrystalConfig.get();
		int key = e.key();
		if (key == GLFW.GLFW_KEY_R) {
			c.resetHudLayout();
			scaleShownUntil = Ui.millis() + 900;
			return true;
		}
		int step = (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 ? 10 : 1;
		int dx = key == GLFW.GLFW_KEY_LEFT ? -step : key == GLFW.GLFW_KEY_RIGHT ? step : 0;
		int dy = key == GLFW.GLFW_KEY_UP ? -step : key == GLFW.GLFW_KEY_DOWN ? step : 0;
		if (dx != 0 || dy != 0) {
			float[] b = CrystalHud.bounds(entries(), width, height);
			setPos(c, b[0] + dx, b[1] + dy, b[2], b[3]);
			return true;
		}
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
			onClose();
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public void onClose() {
		CrystalConfig.save();
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
