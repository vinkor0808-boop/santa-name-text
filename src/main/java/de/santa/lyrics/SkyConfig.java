package de.santa.lyrics;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

/** Einstellungen fuer die Himmels-Lyrics (eigene Datei, unabhaengig vom HUD). */
public final class SkyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("sky-lyrics-sky.json");

    public boolean enabled = true;
    public boolean title = true;
    public boolean glow = true;
    public float size = 1.0f;       // Textgroesse-Faktor
    public float height = 30f;      // Hoehe ueber dem Horizont in Grad
    public float distance = 90f;    // Abstand der Textebene in Bloecken
    public int textColor = 0xFFFFFF;
    public int glowColor = 0x3478F6;
    public int offsetMs = 0;

    public static SkyConfig INSTANCE = new SkyConfig();

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                SkyConfig c = GSON.fromJson(Files.readString(FILE), SkyConfig.class);
                if (c != null) INSTANCE = c;
            }
        } catch (Exception e) { SkyLyrics.LOGGER.warn("SkyConfig laden", e); }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(INSTANCE));
        } catch (Exception e) { SkyLyrics.LOGGER.warn("SkyConfig speichern", e); }
    }
}
