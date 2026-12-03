package de.santa.oresim;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Liquid-Glass-Menue fuer Snows Ancient Finder (nur Ancient Debris). */
public class OreScreen extends Screen {
    private static final int[] SWATCHES = {
            0xFF7A1F, 0xFFB020, 0xFFE14A, 0x9BEA2C, 0x30D158, 0x00C7BE,
            0x33E8FF, 0x0A84FF, 0x7C5CFF, 0xBF5AF2, 0xFF2D92, 0xFF3B30};

    private final Screen parent;
    private final OreConfig c = OreConfig.INSTANCE;
    private int px, py, pw, ph, L, inner;

    private TextFieldWidget seedField, hexField;
    private String seedText;
    private String seedStatus = "";
    private int seedStatusColor = Ui.TEXT_FAINT;
    private int hexY, seedY;
    private long openedAt;

    public OreScreen(Screen parent) {
        super(Text.literal("Snows Ancient Finder"));
        this.parent = parent;
        this.seedText = c.hasSeed ? Long.toString(c.seed) : "";
    }

    private int accent() { return OreRender.color(OreSim.Kind.DEBRIS, null); }

    @Override
    protected void init() {
        openedAt = System.currentTimeMillis();
        pw = Math.min(width - 10, 300);
        ph = Math.min(height - 6, 232);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        L = px + 16;
        inner = pw - 32;
        int y = py + 28;

        // Hauptschalter
        add(new Ui.Toggle(L, y, inner, 20, "Ancient Finder aktiv", () -> c.enabled, v -> { c.enabled = v; OreConfig.save(); }, this::accent));

        // Seed
        y += 28;
        seedY = y;
        int applyW = 74;
        y += 10;
        int fy = y;
        seedField = new TextFieldWidget(textRenderer, L + 8, fy + 5, inner - applyW - 6 - 16, 10, Text.literal("Seed"));
        seedField.setDrawsBackground(false);
        seedField.setMaxLength(64);
        seedField.setText(seedText);
        seedField.setChangedListener(s -> seedText = s);
        addDrawableChild(seedField);
        add(new Ui.Btn(L + inner - applyW, fy, applyW, 20, () -> "Übernehmen", true, this::accent, this::applySeed));

        // Radius
        y += 26;
        add(new Ui.Slider(L, y, inner, 18, 16, 256, () -> c.radius, v -> { c.radius = Math.max(16, (v / 4) * 4); },
                () -> "Radius  " + c.radius + " Blöcke", this::accent));

        // Aussehen: Farben
        y += 30;
        hexY = y - 2;
        int n = SWATCHES.length;
        int hexW = 66;
        int swArea = inner - hexW - 8;
        int sw = 12;
        int gap = Math.max(2, (swArea - n * sw) / (n - 1));
        for (int i = 0; i < n; i++) {
            final int col = SWATCHES[i];
            add(new Ui.Swatch(L + i * (sw + gap), y + 3, sw, col, () -> c.debrisColor, () -> {
                c.debrisColor = col;
                c.rainbow = false;
                hexField.setText(hex(col));
                OreConfig.save();
            }));
        }
        hexField = new TextFieldWidget(textRenderer, L + inner - hexW + 8, y + 5, hexW - 14, 10, Text.literal("Hex"));
        hexField.setDrawsBackground(false);
        hexField.setMaxLength(7);
        hexField.setText(hex(c.debrisColor));
        hexField.setChangedListener(s -> {
            String h = s.replace("#", "").trim();
            if (h.length() == 6) {
                try { c.debrisColor = Integer.parseInt(h, 16); } catch (NumberFormatException ignored) {}
            }
        });
        addDrawableChild(hexField);

        // Schalter
        y += 26;
        int tw = (inner - 8) / 3;
        add(new Ui.Toggle(L, y, tw, 18, "Füllung", () -> c.fill, v -> c.fill = v, this::accent));
        add(new Ui.Toggle(L + tw + 4, y, tw, 18, "Durch Wände", () -> c.throughWalls, v -> c.throughWalls = v, this::accent));
        add(new Ui.Toggle(L + 2 * (tw + 4), y, tw, 18, "Regenbogen", () -> c.rainbow, v -> c.rainbow = v, this::accent));

        // Regler
        y += 24;
        int hw = (inner - 6) / 2;
        add(new Ui.Slider(L, y, hw, 18, 0, 100, () -> c.fillOpacity, v -> c.fillOpacity = v,
                () -> "Füllung  " + c.fillOpacity + " %", this::accent));
        add(new Ui.Slider(L + hw + 6, y, hw, 18, 10, 60, () -> c.lineWidth, v -> c.lineWidth = v,
                () -> "Linie  " + String.format("%.1f", c.lineWidth / 10f), this::accent));

        // Aktionen
        int by = py + ph - 32;
        int bw = (inner - 6) / 2;
        add(new Ui.Btn(L, by, bw, 20, () -> "Neu berechnen", false, this::accent, () -> {
            OreTracker.reset();
            seedStatus = "Wird neu berechnet ...";
            seedStatusColor = Ui.TEXT_DIM;
        }));
        add(new Ui.Btn(L + bw + 6, by, bw, 20, () -> "Fertig", true, this::accent, this::close));
    }

    private void add(net.minecraft.client.gui.widget.ClickableWidget w) { addDrawableChild(w); }

    private void applySeed() {
        String s = seedText.trim();
        if (s.isEmpty()) {
            seedStatus = "Bitte einen Seed eingeben.";
            seedStatusColor = 0xFFFF6B6B;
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
        seedStatus = "Seed gesetzt.";
        seedStatusColor = 0xFF30D158;
    }

    private static String hex(int rgb) { return String.format("#%06X", rgb & 0xFFFFFF); }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        Ui.alpha = Math.min(1f, (System.currentTimeMillis() - openedAt) / 180f);
        int a = accent();

        Ui.glass(ctx, px, py, pw, ph, 14);
        // Akzent-Glanz oben
        Ui.round(ctx, px + 30, py, pw - 60, 2, 1, Ui.withAlpha(a, 0xE0), 0);

        Ui.text(ctx, "SNOWS ANCIENT FINDER", L, py + 12, a);
        String st = status();
        Ui.text(ctx, st, px + pw - 16 - Ui.textWidth(st), py + 12, Ui.TEXT_FAINT);

        // Seed-Feld
        Ui.text(ctx, "WELT-SEED", L, seedY, Ui.TEXT_FAINT);
        if (!seedStatus.isEmpty()) Ui.text(ctx, seedStatus, px + pw - 16 - Ui.textWidth(seedStatus), seedY, seedStatusColor);
        Ui.well(ctx, L, seedY + 10, inner - 74 - 6, 20, 10);
        // Hex-Feld
        int hexW = 66;
        Ui.well(ctx, L + inner - hexW, hexY + 2, hexW, 20, 10);
        Ui.round(ctx, L + inner - hexW + 6, hexY + 2 + 6, 8, 8, 4, 0xFF000000 | (c.debrisColor & 0xFFFFFF), Ui.withAlpha(0xFFFFFF, 0x60));
        Ui.text(ctx, "FARBE", L, hexY - 8, Ui.TEXT_FAINT);

        super.render(ctx, mx, my, delta);

        if (seedText.isEmpty() && !seedField.isFocused())
            Ui.text(ctx, "z. B. -5746398532788178098", L + 8, seedY + 10 + 6, Ui.TEXT_FAINT);
        Ui.alpha = 1f;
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
