package dev.crystalcounter.ui;

import dev.crystalcounter.CrystalConfig;
import dev.crystalcounter.CrystalHud;
import dev.crystalcounter.CrystalHud.Element;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/** Drag every HUD widget anywhere, scroll to resize, with edge/centre snapping and guides. */
public class HudEditorScreen extends Screen {
	private static final float SNAP = 6f;

	@Nullable
	private final Screen parent;

	@Nullable
	private Element dragging;
	@Nullable
	private Element selected;
	private double grabX, grabY;
	private boolean snapX, snapY;
	private final Map<Element, Float> hover = new HashMap<>();
	private long badgeUntil;
	private long lastFrame = Ui.millis();

	public HudEditorScreen(@Nullable Screen parent) {
		super(Component.literal("HUD verschieben"));
		this.parent = parent;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		// no blur here, so you can see where the widgets sit in the game
		g.fill(0, 0, width, height, 0x48000000);
		for (int x = 0; x < width; x += 16) g.fill(x, 0, x + 1, height, 0x0AFFFFFF);
		for (int y = 0; y < height; y += 16) g.fill(0, y, width, y + 1, 0x0AFFFFFF);
	}

	@Nullable
	private Element at(double mx, double my) {
		// topmost (last drawn) first
		for (int i = CrystalHud.ELEMENTS.size() - 1; i >= 0; i--) {
			Element e = CrystalHud.ELEMENTS.get(i);
			if (!e.visible(true)) continue;
			float[] b = e.bounds(width, height, true);
			if (Ui.inside(mx, my, b[0], b[1], b[2], b[3])) return e;
		}
		return null;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		long now = Ui.millis();
		float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;

		int accent = CrystalConfig.get().accentColor();
		Element over = dragging != null ? dragging : at(mouseX, mouseY);

		if (dragging != null && snapX) Ui.rect(g, width / 2f - 0.5f, 0, 1, height, 0.5f, Ui.withAlpha(accent, 0xC0));
		if (dragging != null && snapY) Ui.rect(g, 0, height / 2f - 0.5f, width, 1, 0.5f, Ui.withAlpha(accent, 0xC0));

		boolean any = false;
		for (Element e : CrystalHud.ELEMENTS) {
			if (!e.visible(true)) continue;
			any = true;
			float hv = Ui.approach(hover.getOrDefault(e, 0f), e == over || e == selected ? 1f : 0f, 16f, dt);
			hover.put(e, hv);

			e.render(g, true);
			float[] b = e.bounds(width, height, true);
			float pad = 3;
			float r = Math.min(b[3] / 2f, 6 * e.scale()) + pad;
			Ui.round(g, b[0] - pad, b[1] - pad, b[2] + pad * 2, b[3] + pad * 2, r,
					Ui.withAlpha(accent, Math.round(0x10 * hv)),
					Ui.withAlpha(Ui.mix(accent, 0xFFFFFFFF, 0.3f), Math.round(0x50 + 0xAF * hv)));
		}

		Element badgeFor = dragging != null ? dragging : now < badgeUntil ? selected : null;
		if (badgeFor != null) {
			float[] b = badgeFor.bounds(width, height, true);
			String s = badgeFor == dragging
					? badgeFor.name() + "  ·  " + Math.round(b[0]) + ", " + Math.round(b[1])
					: badgeFor.name() + "  ·  " + Math.round(badgeFor.scale() * 100) + "%";
			float bw = font.width(s) + 12;
			float bx = Math.max(4, Math.min(width - bw - 4, b[0] + b[2] / 2f - bw / 2f));
			float by = b[1] + b[3] + 8;
			if (by + 14 > height - 30) by = b[1] - 22;
			Ui.round(g, bx, by, bw, 14, 7, 0xD0101420, Ui.withAlpha(accent, 0xA0));
			Ui.text(g, s, bx + 6, by + 3.5f, 0xFFFFFFFF);
		}

		if (!any) {
			Ui.textCentered(g, "Alle HUD-Elemente sind ausgeschaltet", width / 2f, height / 2f - 4, Ui.TEXT_DIM);
		}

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
			Element hit = at(e.x(), e.y());
			selected = hit;
			if (hit != null) {
				float[] b = hit.bounds(width, height, true);
				dragging = hit;
				grabX = e.x() - b[0];
				grabY = e.y() - b[1];
				return true;
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (dragging == null) return super.mouseDragged(e, dx, dy);
		float[] b = dragging.bounds(width, height, true);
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

		dragging.setPos(x, y, width, height, true);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		dragging = null;
		snapX = snapY = false;
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		Element target = at(mouseX, mouseY);
		if (target == null) target = selected;
		if (target == null) return false;
		selected = target;
		// keep the widget's centre in place while resizing
		float[] before = target.bounds(width, height, true);
		float cx = before[0] + before[2] / 2f, cy = before[1] + before[3] / 2f;
		float s = Math.round((target.scale() + (float) scrollY * 0.05f) * 20f) / 20f;
		target.setScale(Math.max(0.5f, Math.min(2f, s)));
		float[] after = target.bounds(width, height, true);
		target.setPos(cx - after[2] / 2f, cy - after[3] / 2f, width, height, true);
		badgeUntil = Ui.millis() + 900;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		int key = e.key();
		if (key == GLFW.GLFW_KEY_R) {
			if (selected != null) selected.resetLayout();
			else CrystalHud.ELEMENTS.forEach(Element::resetLayout);
			badgeUntil = Ui.millis() + 900;
			return true;
		}
		if (selected != null) {
			int step = (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 ? 10 : 1;
			int dx = key == GLFW.GLFW_KEY_LEFT ? -step : key == GLFW.GLFW_KEY_RIGHT ? step : 0;
			int dy = key == GLFW.GLFW_KEY_UP ? -step : key == GLFW.GLFW_KEY_DOWN ? step : 0;
			if (dx != 0 || dy != 0) {
				float[] b = selected.bounds(width, height, true);
				selected.setPos(b[0] + dx, b[1] + dy, width, height, true);
				return true;
			}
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
