package dev.crystalcounter.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crystalcounter.CrystalConfig;
import dev.crystalcounter.CrystalCounter;
import dev.crystalcounter.Keybinds;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

/** Main settings menu: liquid-glass panel with toggles, sliders, accent colours and hotkeys. */
public class CrystalMenuScreen extends Screen {
	private static final int W = 300;
	private static final int H = 258;
	private static final int COL_W = 132;

	private final List<Toggle> toggles = new ArrayList<>();
	private final List<Slider> sliders = new ArrayList<>();
	private final List<Bind> binds = new ArrayList<>();

	private long openedAt;
	private long lastFrame;
	private float dt;
	private int px, py;

	private Slider dragging;
	private Bind listening;
	private long resetFeedbackUntil;

	public CrystalMenuScreen() {
		super(Component.literal("Crystal Counter"));
	}

	@Override
	protected void init() {
		CrystalConfig c = CrystalConfig.get();
		toggles.clear();
		sliders.clear();
		binds.clear();

		toggles.add(new Toggle("HUD anzeigen", () -> c.hudEnabled, v -> c.hudEnabled = v));
		toggles.add(new Toggle("Count am Nametag", () -> c.nametagEnabled, v -> c.nametagEnabled = v));
		toggles.add(new Toggle("Tod-Nachrichten", () -> c.deathMessages, v -> c.deathMessages = v));
		toggles.add(new Toggle("Eigene mitzählen", () -> c.countSelf, v -> c.countSelf = v));
		toggles.add(new Toggle("Glas-Hintergrund", () -> c.hudBackground, v -> c.hudBackground = v));
		toggles.add(new Toggle("Titel im HUD", () -> c.hudTitle, v -> c.hudTitle = v));
		toggles.add(new Toggle("FPS anzeigen", () -> c.fpsEnabled, v -> c.fpsEnabled = v));

		sliders.add(new Slider("Größe", 0.5, 2.0, 0.05, () -> (double) c.hudScale, v -> c.hudScale = v.floatValue(),
				v -> Math.round(v * 100) + "%"));
		sliders.add(new Slider("Deckkraft", 0.0, 1.0, 0.05, () -> (double) c.hudOpacity, v -> c.hudOpacity = v.floatValue(),
				v -> Math.round(v * 100) + "%"));
		sliders.add(new Slider("Einträge", 1, 10, 1, () -> (double) c.maxEntries, v -> c.maxEntries = (int) Math.round(v),
				v -> String.valueOf(Math.round(v))));

		binds.add(new Bind("Menü", Keybinds.OPEN_MENU));
		binds.add(new Bind("HUD an/aus", Keybinds.TOGGLE_HUD));
		binds.add(new Bind("HUD verschieben", Keybinds.EDIT_HUD));
		binds.add(new Bind("Zurücksetzen", Keybinds.RESET));

		if (openedAt == 0) openedAt = Ui.millis();
		lastFrame = Ui.millis();
	}

	// ------------------------------------------------------------------ render

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		long now = Ui.millis();
		dt = Math.min(0.1f, (now - lastFrame) / 1000f);
		lastFrame = now;

		float t = Math.min(1f, (now - openedAt) / 180f);
		float ease = 1f - (float) Math.pow(1f - t, 3);
		Ui.alpha = ease;

		px = (width - W) / 2;
		py = (height - H) / 2;
		float slide = (1f - ease) * 8f;

		g.pose().pushMatrix();
		g.pose().translate(0, slide);
		double mx = mouseX, my = mouseY - slide;

		CrystalConfig c = CrystalConfig.get();
		int accent = c.accentColor();

		Ui.glass(g, px, py, W, H, 12, 1f);

		// header
		Ui.round(g, px + W / 2f - 40, py, 80, 2, 1, accent, 0);
		g.drawString(font, Component.literal("CRYSTAL COUNTER").withStyle(ChatFormatting.BOLD), px + 14, py + 12,
				Ui.fade(Ui.TEXT), false);
		Ui.text(g, "Duel-Tracker  ·  v" + CrystalCounter.VERSION, px + 14, py + 23, Ui.TEXT_FAINT);

		float cx = px + W - 24, cyb = py + 10;
		boolean closeHover = Ui.inside(mx, my, cx, cyb, 14, 14);
		Ui.round(g, cx, cyb, 14, 14, 7, closeHover ? 0x33FFFFFF : 0x14FFFFFF, closeHover ? 0x50FFFFFF : 0x20FFFFFF);
		Ui.textCentered(g, "×", cx + 7.5f, cyb + 3, closeHover ? Ui.TEXT : Ui.TEXT_DIM);

		Ui.rect(g, px + 14, py + 35, W - 28, 1, 0.5f, 0x18FFFFFF);

		int lx = px + 14, rx = px + W - 14 - COL_W;
		section(g, "ANZEIGE", lx, py + 42);
		section(g, "HUD", rx, py + 42);

		// toggles
		for (int i = 0; i < toggles.size(); i++) {
			toggles.get(i).render(g, lx, py + 53 + i * 16, mx, my, accent);
		}

		// sliders
		for (int i = 0; i < sliders.size(); i++) {
			sliders.get(i).render(g, rx, py + 53 + i * 22, mx, my, accent);
		}

		// accent swatches
		Ui.text(g, "Akzent", rx, py + 122, Ui.TEXT_DIM);
		for (int i = 0; i < CrystalConfig.ACCENTS.length; i++) {
			float sx = rx + i * 22 + 7, sy = py + 139;
			boolean sel = c.accent == i;
			boolean hov = Ui.inside(mx, my, sx - 8, sy - 8, 16, 16);
			if (sel) Ui.circle(g, sx, sy, 8, Ui.withAlpha(0xFFFFFF, 0xD0));
			Ui.circle(g, sx, sy, sel ? 6.5f : hov ? 6.5f : 6f, CrystalConfig.ACCENTS[i]);
		}

		// action buttons
		button(g, "HUD verschieben", lx, py + 172, COL_W, 18, mx, my, accent, true);
		boolean fb = now < resetFeedbackUntil;
		button(g, fb ? "Zurückgesetzt ✓" : "Counts zurücksetzen", rx, py + 172, COL_W, 18, mx, my, accent, false);

		// hotkeys
		section(g, "HOTKEYS", lx, py + 200);
		for (int i = 0; i < binds.size(); i++) {
			int bx = i % 2 == 0 ? lx : rx;
			int by = py + 211 + (i / 2) * 20;
			binds.get(i).render(g, bx, by, mx, my, accent, now);
		}

		g.pose().popMatrix();
		Ui.alpha = 1f;
	}

	private void section(GuiGraphics g, String s, float x, float y) {
		Ui.text(g, s, x, y, Ui.TEXT_FAINT);
	}

	private void button(GuiGraphics g, String label, float x, float y, float w, float h, double mx, double my,
						int accent, boolean primary) {
		boolean hov = Ui.inside(mx, my, x, y, w, h);
		int fill = primary ? (hov ? Ui.mix(accent, 0xFFFFFFFF, 0.15f) : accent) : (hov ? 0x2EFFFFFF : 0x16FFFFFF);
		int border = primary ? Ui.withAlpha(Ui.mix(accent, 0xFFFFFFFF, 0.5f), 0xB0) : (hov ? 0x50FFFFFF : 0x24FFFFFF);
		Ui.round(g, x, y, w, h, h / 2f, fill, border);
		Ui.textCentered(g, label, x + w / 2f, y + (h - 8) / 2f + 0.5f, primary ? 0xFFFFFFFF : Ui.TEXT);
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.renderBackground(g, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ------------------------------------------------------------------ input

	private float slideNow() {
		float t = Math.min(1f, (Ui.millis() - openedAt) / 180f);
		return (float) Math.pow(1f - t, 3) * 8f;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		double mx = e.x(), my = e.y() - slideNow();
		int button = e.button();

		if (listening != null) {
			// mouse buttons other than left/right can be bound (side buttons etc.)
			if (button >= 2) {
				listening.set(InputConstants.Type.MOUSE.getOrCreate(button));
			}
			listening = null;
			return true;
		}
		if (button != 0) return super.mouseClicked(e, doubleClick);

		CrystalConfig c = CrystalConfig.get();
		if (Ui.inside(mx, my, px + W - 24, py + 10, 14, 14)) {
			onClose();
			return true;
		}
		int lx = px + 14, rx = px + W - 14 - COL_W;
		for (int i = 0; i < toggles.size(); i++) {
			if (Ui.inside(mx, my, lx, py + 53 + i * 16, COL_W, 14)) {
				toggles.get(i).flip();
				return true;
			}
		}
		for (int i = 0; i < sliders.size(); i++) {
			Slider s = sliders.get(i);
			if (Ui.inside(mx, my, rx - 2, py + 53 + i * 22 + 9, COL_W + 4, 10)) {
				dragging = s;
				s.setFromMouse(mx, rx);
				return true;
			}
		}
		for (int i = 0; i < CrystalConfig.ACCENTS.length; i++) {
			float sx = rx + i * 22 + 7, sy = py + 139;
			if (Ui.inside(mx, my, sx - 8, sy - 8, 16, 16)) {
				c.accent = i;
				return true;
			}
		}
		if (Ui.inside(mx, my, lx, py + 172, COL_W, 18)) {
			minecraft.setScreen(new HudEditorScreen(this));
			return true;
		}
		if (Ui.inside(mx, my, rx, py + 172, COL_W, 18)) {
			CrystalCounter.resetAll();
			resetFeedbackUntil = Ui.millis() + 1500;
			return true;
		}
		for (int i = 0; i < binds.size(); i++) {
			int bx = i % 2 == 0 ? lx : rx;
			int by = py + 211 + (i / 2) * 20;
			if (Ui.inside(mx, my, bx, by, COL_W, 16)) {
				listening = binds.get(i);
				return true;
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (dragging != null) {
			dragging.setFromMouse(e.x(), px + W - 14 - COL_W);
			return true;
		}
		return super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		dragging = null;
		return super.mouseReleased(e);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (listening != null) {
			int key = e.key();
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				// cancel
			} else if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
				listening.set(InputConstants.UNKNOWN);
			} else {
				listening.set(InputConstants.getKey(e));
			}
			listening = null;
			return true;
		}
		// the menu hotkey also closes the menu
		if (Keybinds.OPEN_MENU.matches(e)) {
			onClose();
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public void removed() {
		CrystalConfig.save();
		super.removed();
	}

	// ------------------------------------------------------------------ widgets

	private final class Toggle {
		final String label;
		final Supplier<Boolean> get;
		final Consumer<Boolean> set;
		float anim;

		Toggle(String label, Supplier<Boolean> get, Consumer<Boolean> set) {
			this.label = label;
			this.get = get;
			this.set = set;
			this.anim = get.get() ? 1f : 0f;
		}

		void flip() {
			set.accept(!get.get());
		}

		void render(GuiGraphics g, float x, float y, double mx, double my, int accent) {
			boolean on = get.get();
			anim = Ui.approach(anim, on ? 1f : 0f, 18f, dt);
			boolean hov = Ui.inside(mx, my, x, y, COL_W, 14);
			if (hov) Ui.round(g, x - 4, y - 1, COL_W + 8, 16, 5, 0x0DFFFFFF, 0);
			Ui.text(g, label, x, y + 3, hov ? Ui.TEXT : Ui.mix(Ui.TEXT_DIM, Ui.TEXT, 0.6f));

			float sw = 22, sh = 12, sx = x + COL_W - sw, sy = y + 1;
			Ui.round(g, sx, sy, sw, sh, sh / 2, Ui.mix(0x30FFFFFF, accent, anim), Ui.mix(0x28FFFFFF, 0x00FFFFFF, anim));
			float kx = sx + 6 + anim * (sw - 12);
			Ui.circle(g, kx, sy + sh / 2, 4.5f, 0xFFFFFFFF);
		}
	}

	private final class Slider {
		final String label;
		final double min, max, step;
		final Supplier<Double> get;
		final Consumer<Double> set;
		final DoubleFunction<String> fmt;

		Slider(String label, double min, double max, double step, Supplier<Double> get, Consumer<Double> set,
			   DoubleFunction<String> fmt) {
			this.label = label;
			this.min = min;
			this.max = max;
			this.step = step;
			this.get = get;
			this.set = set;
			this.fmt = fmt;
		}

		void setFromMouse(double mx, float x) {
			double t = Math.max(0, Math.min(1, (mx - x) / COL_W));
			double v = min + t * (max - min);
			v = Math.round(v / step) * step;
			set.accept(Math.max(min, Math.min(max, v)));
		}

		void render(GuiGraphics g, float x, float y, double mx, double my, int accent) {
			double v = get.get();
			float t = (float) ((v - min) / (max - min));
			boolean hov = this == dragging || Ui.inside(mx, my, x - 2, y + 9, COL_W + 4, 10);
			Ui.text(g, label, x, y, Ui.mix(Ui.TEXT_DIM, Ui.TEXT, 0.6f));
			String val = fmt.apply(v);
			Ui.text(g, val, x + COL_W - font.width(val), y, Ui.TEXT_DIM);

			float ty = y + 12;
			Ui.round(g, x, ty, COL_W, 4, 2, 0x26FFFFFF, 0);
			Ui.round(g, x, ty, Math.max(4, COL_W * t), 4, 2, accent, 0);
			float kx = x + COL_W * t;
			Ui.circle(g, Math.max(x + 4, Math.min(x + COL_W - 4, kx)), ty + 2, hov ? 5f : 4.5f, 0xFFFFFFFF);
		}
	}

	private final class Bind {
		final String label;
		final KeyMapping key;

		Bind(String label, KeyMapping key) {
			this.label = label;
			this.key = key;
		}

		void set(InputConstants.Key k) {
			key.setKey(k);
			KeyMapping.resetMapping();
			minecraft.options.save();
		}

		void render(GuiGraphics g, float x, float y, double mx, double my, int accent, long now) {
			boolean hov = Ui.inside(mx, my, x, y, COL_W, 16);
			boolean active = listening == this;
			Ui.text(g, label, x, y + 4, hov ? Ui.TEXT : Ui.mix(Ui.TEXT_DIM, Ui.TEXT, 0.6f));

			String name;
			if (active) {
				name = "Taste…";
			} else {
				InputConstants.Key k = KeyBindingHelper.getBoundKeyOf(key);
				name = k.equals(InputConstants.UNKNOWN) ? "—" : k.getDisplayName().getString();
			}
			if (font.width(name) > 50) name = font.plainSubstrByWidth(name, 46) + "…";
			float cw = Math.max(34, font.width(name) + 12), cx = x + COL_W - cw;
			int fill;
			int border;
			if (active) {
				float pulse = 0.5f + 0.5f * (float) Math.sin(now / 160.0);
				fill = Ui.withAlpha(accent, Math.round(0x70 + 0x50 * pulse));
				border = Ui.withAlpha(Ui.mix(accent, 0xFFFFFFFF, 0.5f), 0xC0);
			} else {
				fill = hov ? 0x2EFFFFFF : 0x18FFFFFF;
				border = hov ? 0x50FFFFFF : 0x24FFFFFF;
			}
			Ui.round(g, cx, y + 1, cw, 14, 5, fill, border);
			Ui.textCentered(g, name, cx + cw / 2f, y + 4.5f, active ? 0xFFFFFFFF : Ui.TEXT);
		}
	}
}
