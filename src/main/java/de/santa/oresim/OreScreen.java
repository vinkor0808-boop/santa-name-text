package de.santa.oresim;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Schlichtes Glas-Menue fuer Snows Ancient Finder. */
public class OreScreen extends Screen {
    private static final int[] SWATCHES = {
            0xFF7A1F, 0xFFB020, 0xFFE14A, 0x9BEA2C, 0x30D158,
            0x33E8FF, 0x0A84FF, 0x7C5CFF, 0xBF5AF2, 0xFF2D92};

    private final Screen parent;
    private final OreConfig c = OreConfig.INSTANCE;
    private int px, py, pw, ph, L, inner;
    private int seedY, seedW;
    private TextFieldWidget seedField;
    private String seedText;
    private String hint = "";
    private int hintColor = Ui.TEXT_FAINT;

    public OreScreen(Screen parent) {
        super(Text.literal("Snows Ancient Finder"));
        this.parent = parent;
        this.seedText = c.hasSeed ? Long.toString(c.seed) : "";
    }

    private int accent() { return OreRender.color(OreSim.Kind.DEBRIS, null); }

    @Override
    protected void init() {
        pw = 280;
        ph = 200;
        px = (width - pw) / 2;
        py = Math.max(2, (height - ph) / 2);
        L = px + 14;
        inner = pw - 28;
        int y = py + 28;

        add(new Ui.Toggle(L, y, inner, 18, "Ancient Finder aktiv", () -> c.enabled, v -> { c.enabled = v; OreConfig.save(); }, this::accent));

        y += 24;
        seedY = y;
        int setW = 70;
        seedW = inner - setW - 6;
        seedField = new TextFieldWidget(textRenderer, L + 8, y + 5, seedW - 16, 10, Text.literal("Seed"));
        seedField.setDrawsBackground(false);
        seedField.setMaxLength(64);
        seedField.setText(seedText);
        seedField.setChangedListener(s -> seedText = s);
        addDrawableChild(seedField);
        add(new Ui.Btn(L + inner - setW, y, setW, 18, () -> "Setzen", true, this::accent, this::applySeed));

        y += 24;
        add(new Ui.Slider(L, y, inner, 18, 16, 256, () -> c.radius, v -> c.radius = Math.max(16, (v / 4) * 4),
                () -> "Radius  " + c.radius, this::accent));

        y += 28;
        int n = SWATCHES.length, sw = 12;
        int gap = (inner - n * sw) / (n - 1);
        for (int i = 0; i < n; i++) {
            final int col = SWATCHES[i];
            add(new Ui.Swatch(L + i * (sw + gap), y, sw, col, () -> c.debrisColor, () -> {
                c.debrisColor = col;
                c.rainbow = false;
                OreConfig.save();
            }));
        }

        y += 22;
        int hw = (inner - 6) / 2;
        add(new Ui.Slider(L, y, hw, 18, 0, 100, () -> c.fillOpacity, v -> c.fillOpacity = v,
                () -> "Füllung  " + c.fillOpacity + "%", this::accent));
        add(new Ui.Slider(L + hw + 6, y, hw, 18, 10, 60, () -> c.lineWidth, v -> c.lineWidth = v,
                () -> "Linie  " + String.format("%.1f", c.lineWidth / 10f), this::accent));

        y += 24;
        add(new Ui.Toggle(L, y, hw, 18, "Durch Wände", () -> c.throughWalls, v -> c.throughWalls = v, this::accent));
        add(new Ui.Toggle(L + hw + 6, y, hw, 18, "Regenbogen", () -> c.rainbow, v -> c.rainbow = v, this::accent));

        y += 26;
        add(new Ui.Btn(L, y, inner, 18, () -> "Fertig", false, this::accent, this::close));
    }

    private void add(ClickableWidget w) { addDrawableChild(w); }

    private void applySeed() {
        String s = seedText.trim();
        if (s.isEmpty()) {
            hint = "Seed eingeben";
            hintColor = 0xFFFF6B6B;
            return;
        }
        long seed;
        try {
            seed = Long.parseLong(s);
        } catch (NumberFormatException e) {
            seed = s.hashCode();
        }
        c.seed = seed;
        c.hasSeed = true;
        OreConfig.save();
        OreTracker.reset();
        seedText = Long.toString(seed);
        seedField.setText(seedText);
        hint = "Seed gesetzt";
        hintColor = 0xFF30D158;
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        int a = accent();
        Ui.glass(ctx, px, py, pw, ph, 12);
        Ui.round(ctx, px + 28, py, pw - 56, 2, 1, a, 0);

        Ui.text(ctx, "SNOWS ANCIENT FINDER", L, py + 12, a);
        String st = hint.isEmpty() ? status() : hint;
        Ui.text(ctx, st, px + pw - 14 - Ui.textWidth(st), py + 12, hint.isEmpty() ? Ui.TEXT_FAINT : hintColor);

        Ui.well(ctx, L, seedY, seedW, 18);

        super.render(ctx, mx, my, delta);

        if (seedText.isEmpty() && !seedField.isFocused()) Ui.text(ctx, "Welt-Seed", L + 8, seedY + 5, Ui.TEXT_FAINT);
    }

    private String status() {
        if (OreSim.error() != null) return "Fehler";
        if (!c.enabled) return "aus";
        if (!OreSim.isReady()) return "lädt ...";
        return OreTracker.visible().size() + " Boxen";
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void removed() { OreConfig.save(); }

    @Override
    public void close() { client.setScreen(parent); }
}
