package de.santa.oresim.miner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Wegsuche durch Fels fuer den Ancient Miner (reine Logik, ohne Minecraft-Klassen).
 *
 * Ein Knoten ist die Fussposition (Block) des Spielers. Bewegt wird in 4 Richtungen, mit
 * Treppen hoch/runter. Feste Bloecke im Weg werden mit Zusatzkosten abgebaut, Lava und alles
 * neben Lava ist verboten.
 */
public final class Planner {
    private Planner() {}

    /** Zugriff auf die Welt. */
    public interface Grid {
        boolean loaded(int x, int y, int z);
        /** Fester Block mit Kollision (man kann darauf stehen, er blockiert). */
        boolean solid(int x, int y, int z);
        boolean lava(int x, int y, int z);
        /** Schadensquellen: Feuer, Magma, Kaktus usw. (nicht betretbar). */
        boolean danger(int x, int y, int z);
        /** Fester Block, der sich abbauen laesst (nicht Bedrock, Obsidian ...). */
        boolean breakable(int x, int y, int z);
    }

    public static final double INF = Double.POSITIVE_INFINITY;
    private static final double BREAK = 4.0;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (long) (y & 0xFFF);
    }

    public static int ux(long v) { return (int) (v >> 38); }
    public static int uy(long v) { return (int) (v << 52 >> 52); }
    public static int uz(long v) { return (int) (v << 26 >> 38); }

    /** Lava in einem der 6 Nachbarn (oder im Block selbst). */
    public static boolean lavaNear(Grid g, int x, int y, int z) {
        return g.lava(x, y, z) || g.lava(x + 1, y, z) || g.lava(x - 1, y, z)
                || g.lava(x, y + 1, z) || g.lava(x, y - 1, z) || g.lava(x, y, z + 1) || g.lava(x, y, z - 1);
    }

    /** Lava irgendwo im Wuerfel mit Radius r um die Zelle. */
    public static boolean lavaCube(Grid g, int x, int y, int z, int r) {
        for (int dx = -r; dx <= r; dx++)
            for (int dy = -r; dy <= r; dy++)
                for (int dz = -r; dz <= r; dz++)
                    if (g.lava(x + dx, y + dy, z + dz)) return true;
        return false;
    }

    /** Kosten, um eine Zelle (Fuss oder Kopf) zu betreten; INF = verboten. */
    private static double cell(Grid g, int x, int y, int z, int tx, int ty, int tz) {
        if (x == tx && y == ty && z == tz) return INF; // das Erz selbst gehoert nicht zum Weg
        if (!g.loaded(x, y, z)) return INF;
        if (g.danger(x, y, z) || lavaNear(g, x, y, z)) return INF;
        if (g.solid(x, y, z)) return g.breakable(x, y, z) && !lavaCube(g, x, y, z, 1) ? BREAK : INF; // Drill baut 3x3: Nachbarn werden mit abgebaut
        return 0;
    }

    /** Darf man auf (x,y-1,z) stehen? */
    private static boolean floorOk(Grid g, int x, int y, int z) {
        int fy = y - 1;
        return g.loaded(x, fy, z) && g.solid(x, fy, z) && !g.danger(x, fy, z) && !lavaNear(g, x, fy, z);
    }

    private static final class Node implements Comparable<Node> {
        final long key;
        final double g, f;
        Node(long key, double g, double f) { this.key = key; this.g = g; this.f = f; }
        public int compareTo(Node o) { return Double.compare(f, o.f); }
    }

    /**
     * @return Liste der Fuss-Zellen vom Start (erstes Element) bis zum Ziel, oder null.
     */
    public static List<long[]> plan(Grid g, int sx, int sy, int sz, int tx, int ty, int tz, int maxNodes) {
        HashMap<Long, Double> best = new HashMap<>();
        HashMap<Long, Long> from = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>();
        long start = pack(sx, sy, sz);
        best.put(start, 0.0);
        open.add(new Node(start, 0, h(sx, sy, sz, tx, ty, tz)));
        int expanded = 0;
        while (!open.isEmpty() && expanded < maxNodes) {
            Node n = open.poll();
            Double b = best.get(n.key);
            if (b == null || n.g > b + 1e-9) continue;
            expanded++;
            int x = ux(n.key), y = uy(n.key), z = uz(n.key);
            if (isGoal(x, y, z, tx, ty, tz)) return build(from, n.key);

            for (int[] d : DIRS) {
                int nx = x + d[0], nz = z + d[1];
                // 1) geradeaus
                double c1 = cell(g, nx, y, nz, tx, ty, tz) + cell(g, nx, y + 1, nz, tx, ty, tz);
                if (c1 < INF) {
                    if (floorOk(g, nx, y, nz)) {
                        relax(open, best, from, n, nx, y, nz, 1 + c1, tx, ty, tz);
                    } else if (!g.solid(nx, y - 1, nz) && !g.lava(nx, y - 1, nz)) {
                        // Absturz: bis zu 3 Bloecke fallen, Landung muss sicher sein
                        for (int k = 1; k <= 3; k++) {
                            int ny = y - k;
                            if (cell(g, nx, ny, nz, tx, ty, tz) != 0 || cell(g, nx, ny + 1, nz, tx, ty, tz) != 0) break;
                            if (floorOk(g, nx, ny, nz)) {
                                relax(open, best, from, n, nx, ny, nz, 1 + c1 + k, tx, ty, tz);
                                break;
                            }
                            if (g.solid(nx, ny - 1, nz) || g.lava(nx, ny - 1, nz)) break;
                        }
                    }
                }
                // 2) Treppe hoch: Stufe (nx,y,nz) muss fest sein
                if (g.solid(nx, y, nz) && !g.danger(nx, y, nz) && !lavaNear(g, nx, y, nz)) {
                    double c2 = cell(g, x, y + 2, z, tx, ty, tz) + cell(g, nx, y + 1, nz, tx, ty, tz) + cell(g, nx, y + 2, nz, tx, ty, tz);
                    if (c2 < INF) relax(open, best, from, n, nx, y + 1, nz, 2.5 + c2, tx, ty, tz);
                }
                // 3) Treppe runter: wir graben schraeg nach unten
                double c3 = cell(g, nx, y, nz, tx, ty, tz) + cell(g, nx, y + 1, nz, tx, ty, tz) + cell(g, nx, y - 1, nz, tx, ty, tz);
                if (c3 < INF && floorOk(g, nx, y - 1, nz)) relax(open, best, from, n, nx, y - 1, nz, 2.0 + c3, tx, ty, tz);
            }
        }
        return null;
    }

    /** Ziel: das Erz liegt direkt neben der Fuss- oder Kopfzelle. */
    public static boolean isGoal(int x, int y, int z, int tx, int ty, int tz) {
        return adj(x, y, z, tx, ty, tz) || adj(x, y + 1, z, tx, ty, tz);
    }

    private static boolean adj(int x, int y, int z, int tx, int ty, int tz) {
        return Math.abs(x - tx) + Math.abs(y - ty) + Math.abs(z - tz) == 1;
    }

    private static double h(int x, int y, int z, int tx, int ty, int tz) {
        int dx = Math.abs(x - tx), dy = Math.abs(y - ty), dz = Math.abs(z - tz);
        return 2.0 * Math.max(0, dx + dz + dy - 1);
    }

    private static void relax(PriorityQueue<Node> open, HashMap<Long, Double> best, HashMap<Long, Long> from,
                              Node n, int x, int y, int z, double cost, int tx, int ty, int tz) {
        long k = pack(x, y, z);
        double ng = n.g + cost;
        Double old = best.get(k);
        if (old != null && old <= ng) return;
        best.put(k, ng);
        from.put(k, n.key);
        open.add(new Node(k, ng, ng + h(x, y, z, tx, ty, tz)));
    }

    private static List<long[]> build(HashMap<Long, Long> from, long end) {
        List<long[]> out = new ArrayList<>();
        Long cur = end;
        while (cur != null) {
            out.add(new long[]{ux(cur), uy(cur), uz(cur)});
            cur = from.get(cur);
        }
        Collections.reverse(out);
        return out;
    }
}
