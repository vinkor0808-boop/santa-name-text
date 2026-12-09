package de.santa.oresim.miner;

import java.util.List;

import de.santa.oresim.OreConfig;
import de.santa.oresim.OreSim;
import de.santa.oresim.OreTracker;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Ancient Miner: laeuft zum naechsten (seed-berechneten) Ancient Debris, gräbt sich durch den Fels,
 * meidet Lava und isst bei Lava-Schaden einen goldenen Apfel.
 */
public final class AncientMiner {
    private AncientMiner() {}

    private enum S { PICK, WALK, MINE, COLLECT }

    private static final String P = "§6[Ancient Miner]§r ";
    private static final double REACH = 4.4;

    private static boolean active;
    private static S state = S.PICK;
    private static BlockPos target;
    private static List<long[]> path;
    private static int idx;
    private static final LongOpenHashSet SKIP = new LongOpenHashSet();
    /** Bloecke, die sich nicht abbauen liessen (Ghost-Blocks: Client sieht Block, Server nicht). */
    private static final LongOpenHashSet BAD = new LongOpenHashSet();
    private static long breakKey = Long.MIN_VALUE;
    private static int breakTicks;

    private static int stuck, replans, mineWait, collectTicks, eatTicks, eatCooldown, idleTicks, validateTick;
    private static boolean eating;
    private static float lastHealth = 20f;
    private static Vec3d lastPos = Vec3d.ZERO;
    private static BlockPos safePos;
    private static int mined;

    public static boolean isActive() { return active; }

    public static String status() {
        if (!active) return "aus";
        if (eating) return "isst Apfel";
        if (target == null) return "sucht Ziel";
        return switch (state) {
            case WALK -> "läuft zu " + target.getX() + " " + target.getY() + " " + target.getZ();
            case MINE -> "baut ab";
            case COLLECT -> "sammelt ein";
            default -> "plant";
        } + " (" + mined + " geholt)";
    }

    public static void setActive(boolean on) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (on == active) return;
        active = on;
        reset();
        if (on) { BAD.clear(); mined = 0; toolSlot = c.player != null ? c.player.getInventory().getSelectedSlot() : -1; }
        if (!on) releaseKeys(c);
        say(c, on ? "§aAN§r – nutzt das Item in deiner Hand (Drill) – Taste erneut zum Stoppen" : "§cAUS");
    }

    public static void toggle() { setActive(!active); }

    private static void reset() {
        state = S.PICK;
        target = null;
        path = null;
        idx = 0;
        stuck = 0;
        replans = 0;
        mineWait = 0;
        eating = false;
        idleTicks = 0;
    }

    // ------------------------------------------------------------------ Tick

    public static void tick(MinecraftClient c) {
        if (!active) return;
        ClientPlayerEntity p = c.player;
        ClientWorld w = c.world;
        if (p == null || w == null || c.interactionManager == null) {
            releaseKeys(c);
            return;
        }
        if (c.currentScreen != null) { releaseKeys(c); return; }
        if (!OreConfig.INSTANCE.enabled || !OreConfig.INSTANCE.hasSeed) {
            say(c, "§cESP/Seed ist aus – Miner gestoppt");
            setActive(false);
            return;
        }

        float hp = p.getHealth();
        boolean damaged = hp < lastHealth - 0.01f;
        lastHealth = hp;
        if (eatCooldown > 0) eatCooldown--;
        boolean inLava = p.isInLava();
        if (!inLava && p.isOnGround()) safePos = p.getBlockPos();

        if (eating) { tickEat(c, p); return; }

        boolean lavaish = p.isOnFire() || inLava || lavaWithin(w, p.getBlockPos(), 2);
        if (eatCooldown == 0 && ((damaged && lavaish) || (p.isOnFire() && hp <= 12f) || hp <= 6f)) {
            if (startEat(c, p)) return;
            if (hp <= 8f) {
                say(c, "§cKein goldener Apfel und wenig Leben – Miner gestoppt");
                setActive(false);
                return;
            }
        }
        if (inLava) { escapeLava(c, p); return; }

        // Fortschritt/Haenger erkennen
        Vec3d pos = p.getEntityPos();
        boolean moved = pos.squaredDistanceTo(lastPos) > 0.0004;
        lastPos = pos;

        switch (state) {
            case PICK -> tickPick(c, p, w);
            case WALK -> tickWalk(c, p, w, moved);
            case MINE -> tickMine(c, p, w);
            case COLLECT -> tickCollect(c, p, w);
        }
    }

    // ------------------------------------------------------------------ Ziel waehlen

    private static void tickPick(MinecraftClient c, ClientPlayerEntity p, ClientWorld w) {
        releaseMove(c);
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        int n = 0;
        for (OreTracker.Visible v : OreTracker.visible()) {
            if (v.kind() != OreSim.Kind.DEBRIS) continue;
            if (n++ > 400) break;
            BlockPos q = v.pos();
            if (SKIP.contains(q.asLong())) continue;
            if (!w.getChunkManager().isChunkLoaded(q.getX() >> 4, q.getZ() >> 4)) continue;
            BlockState st = w.getBlockState(q);
            if (st.isAir() || st.getFluidState().isIn(FluidTags.LAVA)) { SKIP.add(q.asLong()); continue; }
            double d = q.getSquaredDistance(p.getX(), p.getY(), p.getZ());
            if (d < bd) { bd = d; best = q; }
        }
        if (best == null) {
            if (++idleTicks % 200 == 1) say(c, "Kein Ancient in Reichweite – warte (Radius im Menü erhöhen oder weiterlaufen)");
            return;
        }
        idleTicks = 0;
        target = best;
        replanPath(c, p, w);
    }

    private static void replanPath(MinecraftClient c, ClientPlayerEntity p, ClientWorld w) {
        BlockPos s = p.getBlockPos();
        List<long[]> res = Planner.plan(grid(w), s.getX(), s.getY(), s.getZ(), target.getX(), target.getY(), target.getZ(), 150_000);
        if (res == null) {
            say(c, "§7Ziel " + target.getX() + " " + target.getY() + " " + target.getZ() + " nicht sicher erreichbar – überspringe");
            SKIP.add(target.asLong());
            target = null;
            path = null;
            state = S.PICK;
            return;
        }
        path = res;
        idx = 1;
        stuck = 0;
        state = S.WALK;
    }

    // ------------------------------------------------------------------ Laufen & Graben

    private static void tickWalk(MinecraftClient c, ClientPlayerEntity p, ClientWorld w, boolean moved) {
        if (path == null || target == null) { state = S.PICK; return; }
        BlockPos feet = p.getBlockPos();

        // aktuellen Knoten im Weg finden (ggf. mehrere ueberspringen)
        for (int k = Math.min(path.size() - 1, idx + 6); k >= idx - 1 && k >= 0; k--) {
            long[] q = path.get(k);
            if (q[0] == feet.getX() && q[1] == feet.getY() && q[2] == feet.getZ()) { idx = k + 1; break; }
        }
        if (idx >= path.size()) {
            releaseMove(c);
            state = S.MINE;
            mineWait = 0;
            return;
        }

        // Weg regelmaessig auf Lava pruefen (Lava kann beim Graben sichtbar werden)
        if (++validateTick % 4 == 0) {
            Planner.Grid g = grid(w);
            for (int k = idx; k < Math.min(path.size(), idx + 8); k++) {
                long[] q = path.get(k);
                int x = (int) q[0], y = (int) q[1], z = (int) q[2];
                if (Planner.lavaNear(g, x, y, z) || Planner.lavaNear(g, x, y + 1, z) || Planner.lavaNear(g, x, y - 1, z)
                        || g.danger(x, y, z) || g.danger(x, y - 1, z)) {
                    releaseMove(c);
                    if (++replans > 6) { skipTarget(c, "zu viel Lava auf dem Weg"); return; }
                    replanPath(c, p, w);
                    return;
                }
            }
        }

        long[] n = path.get(idx);
        int nx = (int) n[0], ny = (int) n[1], nz = (int) n[2];
        int fx = feet.getX(), fy = feet.getY(), fz = feet.getZ();

        // Zellen, die frei sein muessen
        int[][] cells;
        if (ny > fy) cells = new int[][]{{fx, fy + 2, fz}, {nx, ny, nz}, {nx, ny + 1, nz}};
        else {
            int cnt = fy + 1 - ny + 1;
            cells = new int[cnt][];
            for (int i = 0; i < cnt; i++) cells[i] = new int[]{nx, fy + 1 - i, nz};
        }
        for (int[] cc : cells) {
            BlockPos cp = new BlockPos(cc[0], cc[1], cc[2]);
            BlockState st = w.getBlockState(cp);
            if (st.getCollisionShape(w, cp).isEmpty()) continue;
            // dieser Block muss weg
            releaseMove(c);
            if (Planner.lavaCube(grid(w), cc[0], cc[1], cc[2], 2)) { // Drill 3x3: Lava bis 2 Bloecke Abstand meiden
                if (++replans > 6) { skipTarget(c, "Lava neben dem Tunnel"); return; }
                replanPath(c, p, w);
                return;
            }
            if (!breakBlock(c, p, w, cp, st)) return;
            stuck = 0;
            return;
        }

        // Weg frei: laufen
        Vec3d center = new Vec3d(nx + 0.5, p.getY(), nz + 0.5);
        boolean ok = lookAt(p, new Vec3d(center.x, p.getEyeY() - 0.2, center.z));
        c.options.forwardKey.setPressed(ok);
        c.options.jumpKey.setPressed(ny > fy && p.isOnGround());
        c.options.sneakKey.setPressed(false);
        if (!moved) {
            if (++stuck > 50) {
                stuck = 0;
                releaseMove(c);
                if (++replans > 6) { skipTarget(c, "hängt fest"); return; }
                replanPath(c, p, w);
            }
        } else stuck = 0;
    }

    private static void skipTarget(MinecraftClient c, String why) {
        say(c, "§7Ziel übersprungen: " + why);
        if (target != null) SKIP.add(target.asLong());
        target = null;
        path = null;
        replans = 0;
        state = S.PICK;
        releaseMove(c);
    }

    // ------------------------------------------------------------------ Erz abbauen

    private static void tickMine(MinecraftClient c, ClientPlayerEntity p, ClientWorld w) {
        if (target == null) { state = S.PICK; return; }
        BlockState st = w.getBlockState(target);
        if (st.isAir()) {
            OreTracker.markMined(target);
            mined++;
            pause = 3 + RND.nextInt(6);
            state = S.COLLECT;
            collectTicks = 0;
            c.interactionManager.cancelBlockBreaking();
            return;
        }
        if (!st.isOf(Blocks.ANCIENT_DEBRIS)) {
            // Server zeigt etwas anderes: kurz warten (Anti-Xray enthuellt erst nach Freilegen), dann ueberspringen
            if (++mineWait > 25) skipTarget(c, "dort ist kein Ancient Debris (Seed/Anti-Xray)");
            return;
        }
        if (Planner.lavaCube(grid(w), target.getX(), target.getY(), target.getZ(), 2)) { skipTarget(c, "Lava neben dem Erz (Drill baut 3x3)"); return; }
        Vec3d center = Vec3d.ofCenter(target);
        if (p.getEyePos().distanceTo(center) > REACH) {
            path = null;
            replanPath(c, p, w);
            return;
        }
        if (!breakBlock(c, p, w, target, st)) return;
    }

    private static void tickCollect(MinecraftClient c, ClientPlayerEntity p, ClientWorld w) {
        collectTicks++;
        BlockPos feet = p.getBlockPos();
        boolean unsafe = target == null || Planner.lavaNear(grid(w), target.getX(), target.getY(), target.getZ());
        if (unsafe || collectTicks > 30 || feet.equals(target)) {
            releaseMove(c);
            state = S.PICK;
            target = null;
            path = null;
            return;
        }
        lookAt(p, Vec3d.ofCenter(target));
        c.options.forwardKey.setPressed(true);
    }

    /** Baut einen Block ab (Werkzeug waehlen, zielen, schlagen). false = nicht moeglich. */
    private static boolean breakBlock(MinecraftClient c, ClientPlayerEntity p, ClientWorld w, BlockPos pos, BlockState st) {
        if (!selectTool(p, st)) {
            say(c, "§cKein Drill/keine passende Spitzhacke in der Hotbar – Miner gestoppt");
            setActive(false);
            return false;
        }
        // Ghost-Block-Erkennung: laesst sich der Block nicht in angemessener Zeit abbauen, gilt er als kaputt
        if (pos.asLong() != breakKey) { breakKey = pos.asLong(); breakTicks = 0; }
        if (++breakTicks > 110) {
            breakKey = Long.MIN_VALUE;
            c.interactionManager.cancelBlockBreaking();
            BAD.add(pos.asLong());
            if (pos.equals(target)) skipTarget(c, "Block laesst sich nicht abbauen (Ghost-Block?)");
            else if (++replans > 10) skipTarget(c, "zu viele Ghost-Bloecke auf dem Weg");
            else { say(c, "§7Ghost-Block bei " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " – weiche aus"); replanPath(c, p, w); }
            return false;
        }
        Vec3d ctr = Vec3d.ofCenter(pos);
        boolean aimed = lookAt(p, ctr);
        if (!aimed) { c.interactionManager.cancelBlockBreaking(); return true; }
        if (pause > 0) { pause--; return true; }
        Vec3d e = p.getEyePos();
        Direction side = Direction.getFacing(e.x - ctr.x, e.y - ctr.y, e.z - ctr.z);
        c.interactionManager.updateBlockBreakingProgress(pos, side);
        return true;
    }

    private static int toolSlot = -1;

    /** Benutzt immer den Slot, in dem beim Start der Bohrer (das gehaltene Item) lag. Kein Wechsel, keine Pruefung. */
    private static boolean selectTool(ClientPlayerEntity p, BlockState st) {
        PlayerInventory inv = p.getInventory();
        if (toolSlot < 0 || toolSlot > 8) toolSlot = inv.getSelectedSlot();
        if (inv.getSelectedSlot() != toolSlot) inv.setSelectedSlot(toolSlot);
        return true;
    }

    // ------------------------------------------------------------------ Essen & Lava

    private static boolean isApple(ItemStack s) {
        return s.isOf(Items.GOLDEN_APPLE) || s.isOf(Items.ENCHANTED_GOLDEN_APPLE);
    }

    private static boolean startEat(MinecraftClient c, ClientPlayerEntity p) {
        PlayerInventory inv = p.getInventory();
        int slot = -1;
        for (int i = 0; i < 9; i++) if (isApple(inv.getStack(i))) { slot = i; break; }
        if (slot < 0) {
            for (int i = 9; i < 36; i++) {
                if (isApple(inv.getStack(i))) {
                    c.interactionManager.clickSlot(p.playerScreenHandler.syncId, i, inv.getSelectedSlot(), SlotActionType.SWAP, p);
                    slot = inv.getSelectedSlot();
                    break;
                }
            }
        }
        if (slot < 0) return false;
        inv.setSelectedSlot(slot);
        releaseMove(c);
        c.interactionManager.cancelBlockBreaking();
        c.options.useKey.setPressed(true);
        eating = true;
        eatTicks = 0;
        eatCooldown = 80;
        return true;
    }

    private static void tickEat(MinecraftClient c, ClientPlayerEntity p) {
        eatTicks++;
        c.options.useKey.setPressed(true);
        if ((eatTicks > 10 && !p.isUsingItem()) || eatTicks > 70) {
            c.options.useKey.setPressed(false);
            eating = false;
            path = null;
            if (target != null) state = S.WALK; // Weg neu planen
            if (target != null) { path = null; state = S.PICK; }
        }
    }

    private static void escapeLava(MinecraftClient c, ClientPlayerEntity p) {
        c.options.jumpKey.setPressed(true);
        c.options.forwardKey.setPressed(true);
        if (safePos != null) lookAt(p, Vec3d.ofCenter(safePos));
        path = null;
        state = S.PICK;
    }

    private static boolean lavaWithin(ClientWorld w, BlockPos o, int r) {
        for (int x = -r; x <= r; x++)
            for (int y = -r; y <= r; y++)
                for (int z = -r; z <= r; z++)
                    if (w.getBlockState(o.add(x, y, z)).getFluidState().isIn(FluidTags.LAVA)) return true;
        return false;
    }

    // ------------------------------------------------------------------ Hilfen

    private static final java.util.Random RND = new java.util.Random();
    private static int pause;

    /** Dreht den Kopf schrittweise (menschlich) zum Ziel. Gibt true zurueck, wenn der Blick nah genug am Ziel ist. */
    private static boolean lookAt(ClientPlayerEntity p, Vec3d t) {
        Vec3d e = p.getEyePos();
        double dx = t.x - e.x, dy = t.y - e.y, dz = t.z - e.z;
        double h = Math.sqrt(dx * dx + dz * dz);
        float ty = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float tp = (float) -Math.toDegrees(Math.atan2(dy, h));
        float dyaw = net.minecraft.util.math.MathHelper.wrapDegrees(ty - p.getYaw());
        float dpitch = tp - p.getPitch();
        float maxStep = 9f + RND.nextFloat() * 5f;
        float sy = Math.max(-maxStep, Math.min(maxStep, dyaw * 0.45f + Math.signum(dyaw) * 1.5f));
        float sp = Math.max(-maxStep, Math.min(maxStep, dpitch * 0.45f + Math.signum(dpitch) * 1.0f));
        if (Math.abs(dyaw) < 1.5f) sy = dyaw;
        if (Math.abs(dpitch) < 1.0f) sp = dpitch;
        p.setYaw(p.getYaw() + sy);
        p.setPitch(net.minecraft.util.math.MathHelper.clamp(p.getPitch() + sp, -90f, 90f));
        return Math.abs(dyaw) < 6f && Math.abs(dpitch) < 6f;
    }

    private static void releaseMove(MinecraftClient c) {
        if (c.options == null) return;
        c.options.forwardKey.setPressed(false);
        c.options.jumpKey.setPressed(false);
        c.options.sneakKey.setPressed(false);
    }

    private static void releaseKeys(MinecraftClient c) {
        if (c.options == null) return;
        releaseMove(c);
        c.options.useKey.setPressed(false);
        c.options.attackKey.setPressed(false);
        if (c.interactionManager != null) c.interactionManager.cancelBlockBreaking();
    }

    private static void say(MinecraftClient c, String s) {
        if (c.player != null) c.player.sendMessage(Text.literal(P + s), false);
    }

    private static Planner.Grid grid(ClientWorld w) {
        return new Planner.Grid() {
            private final BlockPos.Mutable m = new BlockPos.Mutable();

            private BlockState at(int x, int y, int z) { return w.getBlockState(m.set(x, y, z)); }

            @Override
            public boolean loaded(int x, int y, int z) {
                return y >= w.getBottomY() && y < w.getBottomY() + w.getHeight()
                        && w.getChunkManager().isChunkLoaded(x >> 4, z >> 4);
            }

            @Override
            public boolean solid(int x, int y, int z) {
                if (!loaded(x, y, z)) return false;
                BlockState s = at(x, y, z);
                return !s.getCollisionShape(w, m).isEmpty();
            }

            @Override
            public boolean lava(int x, int y, int z) {
                if (!loaded(x, y, z)) return false;
                return at(x, y, z).getFluidState().isIn(FluidTags.LAVA);
            }

            @Override
            public boolean danger(int x, int y, int z) {
                if (!loaded(x, y, z)) return false;
                BlockState s = at(x, y, z);
                Block b = s.getBlock();
                return b == Blocks.FIRE || b == Blocks.SOUL_FIRE || b == Blocks.MAGMA_BLOCK || b == Blocks.CACTUS
                        || b == Blocks.SWEET_BERRY_BUSH || b == Blocks.WITHER_ROSE || b == Blocks.COBWEB;
            }

            @Override
            public boolean breakable(int x, int y, int z) {
                if (!loaded(x, y, z)) return false;
                if (BAD.contains(((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL))) return false;
                BlockState s = at(x, y, z);
                if (s.isOf(Blocks.OBSIDIAN) || s.isOf(Blocks.CRYING_OBSIDIAN) || s.isOf(Blocks.RESPAWN_ANCHOR)
                        || s.isOf(Blocks.SPAWNER) || s.isOf(Blocks.CHEST) || s.isOf(Blocks.ENDER_CHEST)) return false;
                return s.getHardness(w, m) >= 0;
            }
        };
    }
}
