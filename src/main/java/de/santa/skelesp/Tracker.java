package de.santa.skelesp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;

/** Sammelt alle Spawner: aus geladenen Chunks und direkt aus den Netzwerk-Paketen (auch getarnte). */
public final class Tracker {
    private Tracker() {}

    public record Spawner(BlockPos pos, String mob, int range, boolean leaked) {
        public boolean isSkeleton() { return "minecraft:skeleton".equals(mob); }

        public String mobName() {
            if (mob == null || mob.isEmpty()) return "Spawner";
            String n = mob.startsWith("minecraft:") ? mob.substring(10) : mob;
            StringBuilder sb = new StringBuilder();
            for (String part : n.split("_")) {
                if (part.isEmpty()) continue;
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
            }
            return sb.toString().trim() + " Spawner";
        }
    }

    private static final Map<Long, Spawner> FOUND = new ConcurrentHashMap<>();
    private static volatile List<Spawner> visible = List.of();
    private static ClientWorld lastWorld;
    private static int tick;
    private static boolean errorLogged;

    public static List<Spawner> visible() { return visible; }

    public static void onError(Throwable t) {
        if (!errorLogged) {
            errorLogged = true;
            SkeletonSpawnerEsp.LOGGER.error("Skeleton-ESP Fehler", t);
        }
    }

    /** Aus einem Paket (Netty-Thread moeglich). */
    public static void ingest(BlockPos pos, BlockEntityType<?> type, NbtCompound nbt) {
        if (type != BlockEntityType.MOB_SPAWNER || nbt == null) return;
        put(pos.toImmutable(), nbt, true);
    }

    private static void put(BlockPos pos, NbtCompound nbt, boolean leaked) {
        String id = nbt.getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity").getString("id", "");
        int range = nbt.getInt("RequiredPlayerRange", 16);
        Spawner old = FOUND.get(pos.asLong());
        // Echte Chunk-Daten nicht von spaeteren leeren Paketen ueberschreiben lassen
        if (old != null && id.isEmpty() && !old.mob().isEmpty()) return;
        FOUND.put(pos.asLong(), new Spawner(pos, id, range, leaked));
    }

    public static void clear() {
        FOUND.clear();
        visible = List.of();
    }

    public static void tick(MinecraftClient c) {
        ClientWorld w = c.world;
        if (w == null || c.player == null) { lastWorld = null; return; }
        if (w != lastWorld) { clear(); lastWorld = w; }
        if (++tick % 10 != 0) return;
        Config cfg = Config.INSTANCE;
        if (!cfg.enabled) { visible = List.of(); return; }

        int pcx = c.player.getBlockX() >> 4, pcz = c.player.getBlockZ() >> 4;
        int r = Math.min(16, (cfg.range >> 4) + 1);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                WorldChunk ch = w.getChunkManager().getWorldChunk(pcx + dx, pcz + dz);
                if (ch == null) continue;
                for (BlockEntity be : ch.getBlockEntities().values()) {
                    if (be instanceof MobSpawnerBlockEntity sp) {
                        put(be.getPos().toImmutable(), sp.createNbt(w.getRegistryManager()), false);
                    }
                }
            }
        }

        double max = cfg.range * (double) cfg.range;
        double px = c.player.getX(), py = c.player.getY(), pz = c.player.getZ();
        List<Spawner> out = new ArrayList<>();
        for (Spawner s : FOUND.values()) {
            BlockPos p = s.pos();
            if (w.getChunkManager().isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) {
                var st = w.getBlockState(p);
                if (st.isAir() || !st.getFluidState().isEmpty()) { FOUND.remove(p.asLong()); continue; } // abgebaut
            }
            if (cfg.onlySkeleton && !s.isSkeleton()) continue;
            if (p.getSquaredDistance(px, py, pz) > max) continue;
            out.add(s);
        }
        out.sort(Comparator.comparingDouble(s -> s.pos().getSquaredDistance(px, py, pz)));
        visible = out;
    }
}
