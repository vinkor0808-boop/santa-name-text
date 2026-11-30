package dev.crystalcounter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Persistent settings, stored in config/crystalcounter.json. */
public final class CrystalConfig {
	public static final int[] ACCENTS = {
			0xFF7C5CFF, // violet
			0xFF3D8BFF, // blue
			0xFF22D3EE, // cyan
			0xFF30D158, // green
			0xFFFF4FA3, // pink
			0xFFFF7A3D  // orange
	};

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("crystalcounter.json");

	private static CrystalConfig instance = new CrystalConfig();

	// display
	public boolean hudEnabled = true;
	public boolean nametagEnabled = true;
	public boolean deathMessages = true;
	public boolean countSelf = true;
	public boolean hudBackground = true;
	public boolean hudTitle = true;

	// hud layout: position is a fraction of the free space, so it survives resolution changes
	public float hudX = 0f;
	public float hudY = 0.25f;
	public float hudScale = 1f;
	public float hudOpacity = 0.85f;
	public int maxEntries = 6;

	// fps widget
	public boolean fpsEnabled = true;
	public float fpsX = 1f;
	public float fpsY = 0f;
	public float fpsScale = 1f;

	public int accent = 0;

	public static CrystalConfig get() {
		return instance;
	}

	public int accentColor() {
		return ACCENTS[Math.floorMod(accent, ACCENTS.length)];
	}

	public void resetHudLayout() {
		CrystalConfig d = new CrystalConfig();
		hudX = d.hudX;
		hudY = d.hudY;
		hudScale = d.hudScale;
	}

	public void resetFpsLayout() {
		CrystalConfig d = new CrystalConfig();
		fpsX = d.fpsX;
		fpsY = d.fpsY;
		fpsScale = d.fpsScale;
	}

	public static void load() {
		if (Files.exists(FILE)) {
			try (Reader r = Files.newBufferedReader(FILE)) {
				CrystalConfig c = GSON.fromJson(r, CrystalConfig.class);
				if (c != null) instance = c;
			} catch (Exception e) {
				CrystalCounter.LOG.warn("Could not read {}, using defaults", FILE, e);
			}
		}
		instance.clamp();
	}

	public static void save() {
		instance.clamp();
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer w = Files.newBufferedWriter(FILE)) {
				GSON.toJson(instance, w);
			}
		} catch (Exception e) {
			CrystalCounter.LOG.warn("Could not save {}", FILE, e);
		}
	}

	private void clamp() {
		hudX = clamp01(hudX);
		hudY = clamp01(hudY);
		hudScale = Math.max(0.5f, Math.min(2f, hudScale));
		hudOpacity = clamp01(hudOpacity);
		fpsX = clamp01(fpsX);
		fpsY = clamp01(fpsY);
		fpsScale = Math.max(0.5f, Math.min(2f, fpsScale));
		maxEntries = Math.max(1, Math.min(10, maxEntries));
	}

	private static float clamp01(float f) {
		return Float.isNaN(f) ? 0f : Math.max(0f, Math.min(1f, f));
	}
}
