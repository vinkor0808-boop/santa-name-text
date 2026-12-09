package de.santa.skelesp;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("skeleton-spawner-esp.json");

    public boolean enabled = true;
    public boolean onlySkeleton = true;
    public boolean labels = true;
    public boolean ring = true;
    public boolean throughWalls = true;
    public int range = 128;
    public int color = 0x3478F6; // Santa-Client-Akzentfarbe
    public int fillOpacity = 20;

    public static Config INSTANCE = new Config();

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Config c = GSON.fromJson(Files.readString(FILE), Config.class);
                if (c != null) INSTANCE = c;
            }
        } catch (Exception e) {
            SkeletonSpawnerEsp.LOGGER.warn("Config konnte nicht geladen werden", e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(INSTANCE));
        } catch (Exception e) {
            SkeletonSpawnerEsp.LOGGER.warn("Config konnte nicht gespeichert werden", e);
        }
    }
}
