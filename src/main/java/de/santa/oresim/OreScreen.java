package de.santa.oresim;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

/** Hauptmenue von Snows Ancient Finder: Liquid-Glass-Panel im Stil des Snow-Crystal-Menues. */
public class OreScreen extends Screen {
    private static final int W = 300;
    private static final int H = 248;
    private static final int COL_W = 132;
    private static final int[] ACCENTS = {0xFF7A1F, 0xFFD60A, 0x30D158, 0x33E8FF, 0xBF5AF2, 0xFF2D92};

    private final Screen parent;
    private final OreConfig c = OreConfig.INSTANCE;
    private final List<Toggle> toggles = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private final List<Bind> binds = new ArrayList<>();

    private int px, py;
    private long lastFrame;
    private float dt;
    private Slider dragging;
    private Bind listening;

    private TextFieldWidget seedField;
    private String seedText;
    private String hint = "";
    private int hintColor = Ui.TEXT_FAINT;
    private long hintUntil;

    public OreScreen(Screen parent) {
        super(Text.literal("Snows Ancient Finder"));
        this.parent = parent;
        this.seedText = c.hasSeed ? Long.toString(c.seed) : "";
    }

    private int accent() { return 0xFF000000 | (OreRender.color(OreSim.Kind.DEBRIS, null) & 0xFFFFFF); }

    @Override
    protected void init() {
        px = (width - W) / 2;
        py = Math.max(2, (height - H) / 2);
        toggles.clear();
        sliders.clear();
        binds.clear();

        toggles.add(new Toggle("Ancient Finder aktiv", () -> c.enabled, v -> { c.enabled = v; OreConfig.save(); }));
        toggles.add(new Toggle("Ancient Miner (AUTO)", de.santa.oresim.miner.AncientMiner::isActive, v -> de.santa.oresim.miner.AncientMiner.setActive(v)));
        toggles.add(new Toggle("Durch Wände sehen", () -> c.throughWalls, v -> c.throughWalls = v));
        toggles.add(new Toggle("Regenbogen", () -> c.rainbow, v -> c.rainbow = v));

        sliders.add(new Slider("Radius", 16, 256, 4, () -> (double) c.radius, v -> c.radius = (int) Math.round(v),
                v -> Math.round(v) + " Blöcke"));
        sliders.add(new Slider("Füllung", 0, 100, 5, () -> (double) c.fillOpacity, v -> c.fillOpacity = (int) Math.round(v),
                v -> Math.round(v) + "%"));
        sliders.add(new Slider("Linie", 10, 60, 5, () -> (double) c.lineWidth, v -> c.lineWidth = (int) Math.round(v),
                v -> String.format("%.1f px", v / 10.0)));

        binds.add(new Bind("Menü", SantaOreSim.menuKey));
        binds.add(new Bind("Menü 2", SantaOreSim.menuKey2));
        binds.add(new Bind("ESP an/aus", SantaOreSim.toggleKey));

        int lx = px + 14;
        seedField = new TextFieldWidget(textRenderer, lx + 7, py + 133 + 5, COL_W - 14, 10, Text.literal("Seed"));
        seedField.setDrawsBackground(false);
        seedField.setMaxLength(64);
        seedField.setText(seedText);
        seedField.setChangedListener(s -> seedText = s);
        addDrawableChild(seedField);
        lastFrame = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        long now = System.currentTimeMillis();
        dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        double mx = mouseX, my = mouseY;
        int accent = accent();

        Ui.glass(g, px, py, W, H, 12);

        // Kopf
        Ui.round(g, px + W / 2f - 40, py, 80, 2, 1, accent, 0);
        g.drawText(textRenderer, Text.literal("SNOWS ANCIENT FINDER").formatted(Formatting.BOLD), px + 14, py + 12, Ui.TEXT, false);
        Ui.text(g, "Ancient-Debris-ESP  ·  " + status(), px + 14, py + 23, Ui.TEXT_FAINT);

        float cx = px + W - 24, cyb = py + 10;
        boolean closeHover = Ui.inside(mx, my, cx, cyb, 14, 14);
        Ui.round(g, cx, cyb, 14, 14, 7, closeHover ? 0x33FFFFFF : 0x14FFFFFF, closeHover ? 0x50FFFFFF : 0x20FFFFFF);
        Ui.textCentered(g, "×", cx + 7.5f, cyb + 3, closeHover ? Ui.TEXT : Ui.TEXT_DIM);

        Ui.round(g, px + 14, py + 35, W - 28, 1, 0, 0x18FFFFFF, 0);

        int lx = px + 14, rx = px + W - 14 - COL_W;
        Ui.text(g, "ANZEIGE", lx, py + 42, Ui.TEXT_FAINT);
        Ui.text(g, "AUSSEHEN", rx, py + 42, Ui.TEXT_FAINT);

        for (int i = 0; i < toggles.size(); i++) toggles.get(i).render(g, lx, py + 53 + i * 16, mx, my, accent);
        for (int i = 0; i < sliders.size(); i++) sliders.get(i).render(g, rx, py + 53 + i * 22, mx, my, accent);

        // Seed + Farbe
        Ui.text(g, "WELT-SEED", lx, py + 122, Ui.TEXT_FAINT);
        if (now < hintUntil) Ui.text(g, hint, lx + COL_W - Ui.textWidth(hint), py + 122, hintColor);
        Ui.well(g, lx, py + 133, COL_W, 18);

        Ui.text(g, "Farbe", rx, py + 122, Ui.TEXT_DIM);
        for (int i = 0; i < ACCENTS.length; i++) {
            float sx = rx + i * 22 + 7, sy = py + 142;
            boolean sel = (c.debrisColor & 0xFFFFFF) == ACCENTS[i] && !c.rainbow;
            boolean hov = Ui.inside(mx, my, sx - 8, sy - 8, 16, 16);
            if (sel) Ui.circle(g, sx, sy, 8, Ui.a(0xFFFFFF, 0xD0));
            Ui.circle(g, sx, sy, sel ? 6.5f : hov ? 6.5f : 6f, 0xFF000000 | ACCENTS[i]);
        }

        // Aktionen
        button(g, "Seed setzen", lx, py + 164, COL_W, 18, mx, my, accent, true);
        button(g, "Neu berechnen", rx, py + 164, COL_W, 18, mx, my, accent, false);

        // Hotkeys
        Ui.text(g, "HOTKEYS", lx, py + 196, Ui.TEXT_FAINT);
        for (int i = 0; i < binds.size(); i++) {
            int bx = i % 2 == 0 ? lx : rx;
            int by = py + 207 + (i / 2) * 20;
            binds.get(i).render(g, bx, by, mx, my, accent, now);
        }

        super.render(g, mouseX, mouseY, delta);
        if (seedText.isEmpty() && !seedField.isFocused()) Ui.text(g, "z. B. 123456789", lx + 7, py + 138, Ui.TEXT_FAINT);
    }

    private void button(DrawContext g, String label, float x, float y, float w, float h, double mx, double my, int accent, boolean primary) {
        boolean hov = Ui.inside(mx, my, x, y, w, h);
        int fill = primary ? (hov ? Ui.mix(accent, 0xFFFFFFFF, 0.15f) : accent) : (hov ? 0x2EFFFFFF : 0x16FFFFFF);
        int border = primary ? Ui.a(Ui.mix(accent, 0xFFFFFFFF, 0.5f), 0xB0) : (hov ? 0x50FFFFFF : 0x24FFFFFF);
        Ui.round(g, x, y, w, h, h / 2f, fill, border);
        Ui.textCentered(g, label, x + w / 2f, y + (h - 8) / 2f + 0.5f, primary ? 0xFFFFFFFF : Ui.TEXT);
    }

    private String status() {
        if (OreSim.error() != null) return "Fehler";
        if (!c.enabled) return "aus";
        if (!OreSim.isReady()) return "lädt ...";
        return OreTracker.visible().size() + " Boxen";
    }

    @Override
    public boolean shouldPause() { return false; }

    // ------------------------------------------------------------------ Eingabe

    private void say(String s, int color) {
        hint = s;
        hintColor = color;
        hintUntil = System.currentTimeMillis() + 1800;
    }

    private void applySeed() {
        String s = seedText.trim();
        if (s.isEmpty()) {
            say("Seed eingeben", 0xFFFF6B6B);
            return;
        }
        long seed;
        try {
            seed = Long.parseLong(s);
        } catch (NumberFormatException e) {
            seed = s.hashCode(); // Text-Seeds rechnet Minecraft genauso um
        }
        c.seed = seed;
        c.hasSeed = true;
        OreConfig.save();
        OreTracker.reset();
        seedText = Long.toString(seed);
        seedField.setText(seedText);
        say("Seed gesetzt ✓", 0xFF30D158);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();

        if (listening != null) {
            listening = null;
            return true;
        }
        if (button != 0) return super.mouseClicked(click, doubled);

        if (Ui.inside(mx, my, px + W - 24, py + 10, 14, 14)) {
            close();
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
        for (int i = 0; i < ACCENTS.length; i++) {
            float sx = rx + i * 22 + 7, sy = py + 142;
            if (Ui.inside(mx, my, sx - 8, sy - 8, 16, 16)) {
                c.debrisColor = ACCENTS[i];
                c.rainbow = false;
                OreConfig.save();
                return true;
            }
        }
        if (Ui.inside(mx, my, lx, py + 164, COL_W, 18)) {
            applySeed();
            return true;
        }
        if (Ui.inside(mx, my, rx, py + 164, COL_W, 18)) {
            OreTracker.reset();
            say("Neu berechnet ✓", 0xFF30D158);
            return true;
        }
        for (int i = 0; i < binds.size(); i++) {
            int bx = i % 2 == 0 ? lx : rx;
            int by = py + 207 + (i / 2) * 20;
            if (Ui.inside(mx, my, bx, by, COL_W, 16)) {
                listening = binds.get(i);
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging != null) {
            dragging.setFromMouse(click.x(), px + W - 14 - COL_W);
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (listening != null) {
            int key = input.key();
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                // abbrechen
            } else if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
                listening.set(InputUtil.UNKNOWN_KEY);
            } else {
                listening.set(InputUtil.fromKeyCode(input));
            }
            listening = null;
            return true;
        }
        if (seedField != null && seedField.isFocused()) {
            if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
                applySeed();
                return true;
            }
            return super.keyPressed(input);
        }
        // die Menue-Tasten schliessen das Menue auch wieder
        InputUtil.Key pressed = InputUtil.fromKeyCode(input);
        if (pressed.equals(KeyBindingHelper.getBoundKeyOf(SantaOreSim.menuKey))
                || pressed.equals(KeyBindingHelper.getBoundKeyOf(SantaOreSim.menuKey2))) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void removed() { OreConfig.save(); }

    @Override
    public void close() { client.setScreen(parent); }

    // ------------------------------------------------------------------ Bausteine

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

        void flip() { set.accept(!get.get()); }

        void render(DrawContext g, float x, float y, double mx, double my, int accent) {
            boolean on = get.get();
            anim += ((on ? 1f : 0f) - anim) * (1f - (float) Math.exp(-18f * dt));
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

        Slider(String label, double min, double max, double step, Supplier<Double> get, Consumer<Double> set, DoubleFunction<String> fmt) {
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

        void render(DrawContext g, float x, float y, double mx, double my, int accent) {
            double v = get.get();
            float t = (float) ((v - min) / (max - min));
            boolean hov = this == dragging || Ui.inside(mx, my, x - 2, y + 9, COL_W + 4, 10);
            Ui.text(g, label, x, y, Ui.mix(Ui.TEXT_DIM, Ui.TEXT, 0.6f));
            String val = fmt.apply(v);
            Ui.text(g, val, x + COL_W - Ui.textWidth(val), y, Ui.TEXT_DIM);

            float ty = y + 12;
            Ui.round(g, x, ty, COL_W, 4, 2, 0x26FFFFFF, 0);
            Ui.round(g, x, ty, Math.max(4, COL_W * t), 4, 2, accent, 0);
            float kx = x + COL_W * t;
            Ui.circle(g, Math.max(x + 4, Math.min(x + COL_W - 4, kx)), ty + 2, hov ? 5f : 4.5f, 0xFFFFFFFF);
        }
    }

    private final class Bind {
        final String label;
        final KeyBinding key;

        Bind(String label, KeyBinding key) {
            this.label = label;
            this.key = key;
        }

        void set(InputUtil.Key k) {
            key.setBoundKey(k);
            KeyBinding.updateKeysByCode();
            MinecraftClient.getInstance().options.write();
        }

        void render(DrawContext g, float x, float y, double mx, double my, int accent, long now) {
            boolean hov = Ui.inside(mx, my, x, y, COL_W, 16);
            boolean active = listening == this;
            Ui.text(g, label, x, y + 4, hov ? Ui.TEXT : Ui.mix(Ui.TEXT_DIM, Ui.TEXT, 0.6f));

            String name;
            if (active) {
                name = "Taste…";
            } else {
                InputUtil.Key k = KeyBindingHelper.getBoundKeyOf(key);
                name = k.equals(InputUtil.UNKNOWN_KEY) ? "—" : k.getLocalizedText().getString();
            }
            if (Ui.textWidth(name) > 50) name = name.substring(0, Math.min(name.length(), 7)) + "…";
            float cw = Math.max(34, Ui.textWidth(name) + 12), cx = x + COL_W - cw;
            int fill, border;
            if (active) {
                float pulse = 0.5f + 0.5f * (float) Math.sin(now / 160.0);
                fill = Ui.a(accent, Math.round(0x70 + 0x50 * pulse));
                border = Ui.a(Ui.mix(accent, 0xFFFFFFFF, 0.5f), 0xC0);
            } else {
                fill = hov ? 0x2EFFFFFF : 0x18FFFFFF;
                border = hov ? 0x50FFFFFF : 0x24FFFFFF;
            }
            Ui.round(g, cx, y + 1, cw, 14, 5, fill, border);
            Ui.textCentered(g, name, cx + cw / 2f, y + 4.5f, active ? 0xFFFFFFFF : Ui.TEXT);
        }
    }
}
