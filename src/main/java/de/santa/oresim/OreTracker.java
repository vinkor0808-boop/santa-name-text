package de.santa.oresim;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;

/** Haelt die simulierten Erze im Umkreis aktuell und baut die sichtbare Liste fuers Rendern. */
public final class OreTracker {
    private OreTracker() {}

    public record Visible(BlockPos pos, OreSim.Kind kind, boolean confirmed) {}

    private static final class Entry {
        List<OreSim.Ore> ores;
        boolean complete;
    }

    private static final Long2ObjectOpenHashMap<Entry> CACHE = new Long2ObjectOpenHashMap<>();
    /** Positionen, an denen ein Block beobachtet wurde, der danach verschwunden (abgebaut) ist. */
    private static final LongOpenHashSet MINED = new LongOpenHashSet();
    /** Positionen, die zuletzt als fester Block (nicht Luft) gesehen wurden. */
    private static final LongOpenHashSet SEEN_SOLID = new LongOpenHashSet();
    private static boolean forceRebuild;
    private static volatile List<Visible> visible = List.of();
    private static ClientWorld lastWorld;
    private static long lastSeed;
    private static String lastSettings = "";
    private static int tick;
    private static boolean initStarted;
    private static final OreSim.StateLookup UNKNOWN = (x, y, z) -> null;

    public static List<Visible> visible() { return visible; }

    /** Markiert eine Position als abgebaut (z. B. vom Ancient Miner). */
    public static void markMined(BlockPos p) {
        MINED.add(p.asLong());
        forceRebuild = true;
    }

    public static int cachedChunks() { return CACHE.size(); }

    public static void reset() {
        CACHE.clear();
        visible = List.of();
    }

    public static void tick(MinecraftClient client) {
        OreConfig cfg = OreConfig.INSTANCE;
        ClientWorld world = client.world;
        if (world == null || client.player == null || !cfg.enabled || !cfg.hasSeed) {
            if (!visible.isEmpty()) visible = List.of();
            return;
        }
        if (!initStarted) {
            initStarted = true;
            Thread t = new Thread(OreSim::init, "Santa-OreSim-Init");
            t.setDaemon(true);
            t.start();
        }
        if (!OreSim.isReady()) return;

        OreSim.Dim dim;
        if (world.getRegistryKey() == World.OVERWORLD) dim = OreSim.Dim.OVERWORLD;
        else if (world.getRegistryKey() == World.NETHER) dim = OreSim.Dim.NETHER;
        else { if (!visible.isEmpty()) visible = List.of(); return; }

        String settings = cfg.diamonds + "|" + cfg.debris;
        if (world != lastWorld || cfg.seed != lastSeed || !settings.equals(lastSettings)) {
            reset();
            if (world != lastWorld || cfg.seed != lastSeed) { MINED.clear(); SEEN_SOLID.clear(); }
            lastWorld = world;
            lastSeed = cfg.seed;
            lastSettings = settings;
        }

        BlockPos ppos = client.player.getBlockPos();
        ChunkPos center = new ChunkPos(ppos);
        int cr = (cfg.radius >> 4) + 1;
        OreSim.StateLookup lookup = (x, y, z) -> {
            if (!world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) return null;
            return world.getBlockState(new BlockPos(x, y, z));
        };

        // Chunks von innen nach aussen simulieren (Budget pro Tick)
        int budget = 24;
        for (int ring = 0; ring <= cr && budget > 0; ring++) {
            for (int dx = -ring; dx <= ring && budget > 0; dx++) {
                for (int dz = -ring; dz <= ring && budget > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int cx = center.x + dx, cz = center.z + dz;
                    long key = ChunkPos.toLong(cx, cz);
                    Entry e = CACHE.get(key);
                    if (e != null) continue;
                    e = new Entry();
                    // Reine Seed-Simulation: unabhaengig vom Client-Zustand, damit sich nichts beim Naeherkommen verschiebt
                    e.ores = OreSim.simulateChunk(cfg.seed, dim, cx, cz, cfg.diamonds, cfg.debris, UNKNOWN);
                    e.complete = true;
                    CACHE.put(key, e);
                    budget--;
                }
            }
        }

        // Weit entfernte Chunks verwerfen
        CACHE.long2ObjectEntrySet().removeIf(en -> {
            ChunkPos cp = new ChunkPos(en.getLongKey());
            return Math.abs(cp.x - center.x) > cr + 2 || Math.abs(cp.z - center.z) > cr + 2;
        });

        // Jeden Tick: Boxen in der Naehe pruefen, damit eine abgebaute Box sofort verschwindet
        List<Visible> near = visible;
        int n = Math.min(near.size(), 96);
        for (int i = 0; i < n; i++) {
            BlockPos p = near.get(i).pos();
            if (p.getSquaredDistance(client.player.getX(), client.player.getY(), client.player.getZ()) > 24 * 24) break;
            if (checkMined(p, lookup)) forceRebuild = true;
        }

        if (!forceRebuild && ++tick % 5 != 0) return;
        forceRebuild = false;

        // Sichtbare Liste neu aufbauen
        double r2 = (double) cfg.radius * cfg.radius;
        List<Visible> list = new ArrayList<>();
        for (Entry e : CACHE.values()) {
            for (OreSim.Ore ore : e.ores) {
                BlockPos p = ore.pos();
                double ddx = p.getX() + 0.5 - client.player.getX();
                double ddz = p.getZ() + 0.5 - client.player.getZ();
                if (ddx * ddx + ddz * ddz > r2) continue;
                BlockState state = lookup.get(p.getX(), p.getY(), p.getZ());
                checkMined(p, lookup);
                if (MINED.contains(p.asLong())) continue;
                boolean confirmed = OreSim.isOreBlock(ore.kind(), state);
                // Nach Seed: ausgeblendet wird nur, was man tatsaechlich abgebaut hat (fester Block -> Luft).
                list.add(new Visible(p, ore.kind(), confirmed));
            }
        }
        double px = client.player.getX(), py = client.player.getY(), pz = client.player.getZ();
        list.sort(Comparator.comparingDouble(v -> v.pos().getSquaredDistance(px, py, pz)));
        if (list.size() > 8000) list = new ArrayList<>(list.subList(0, 8000));
        visible = List.copyOf(list);
    }

    /** Merkt sich abgebaute Bloecke: erst als fester Block gesehen, dann Luft. Gibt true bei neu abgebaut. */
    private static boolean checkMined(BlockPos p, OreSim.StateLookup lookup) {
        long key = p.asLong();
        if (MINED.contains(key)) return false;
        BlockState st = lookup.get(p.getX(), p.getY(), p.getZ());
        if (st == null) return false;
        if (!st.isAir()) { SEEN_SOLID.add(key); return false; }
        if (SEEN_SOLID.contains(key)) { MINED.add(key); return true; }
        return false;
    }

    private static boolean areaLoaded(ClientWorld world, int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (!world.getChunkManager().isChunkLoaded(cx + dx, cz + dz)) return false;
        return true;
    }
}
