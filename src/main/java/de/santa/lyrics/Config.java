package de.santa.lyrics;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("sky-lyrics.json");

    public boolean enabled = true;
    public boolean showTitle = true;
    public boolean top = false;      // false = unten ueber der Hotbar
    public int offsetMs = 0;         // Lyrics frueher (+) / spaeter (-)
    public int color = 0x3478F6;

    public static Config INSTANCE = new Config();

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Config c = GSON.fromJson(Files.readString(FILE), Config.class);
                if (c != null) INSTANCE = c;
            }
        } catch (Exception e) { SkyLyrics.LOGGER.warn("Config laden", e); }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(INSTANCE));
        } catch (Exception e) { SkyLyrics.LOGGER.warn("Config speichern", e); }
    }
}
