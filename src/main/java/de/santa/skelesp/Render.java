package de.santa.skelesp;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

public final class Render {
    private Render() {}

    private static boolean errorLogged;

    public static void onError(Throwable t) {
        if (!errorLogged) {
            errorLogged = true;
            SkeletonSpawnerEsp.LOGGER.error("Skeleton-ESP Render-Fehler", t);
        }
    }

    /** Boxen und Reichweiten-Ring (im Gizmo-System, durch Waende sichtbar). */
    public static void draw() {
        Config c = Config.INSTANCE;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!c.enabled || mc.player == null) return;
        int stroke = 0xFF000000 | (c.color & 0xFFFFFF);
        int fill = (Math.round(c.fillOpacity / 100f * 255) << 24) | (c.color & 0xFFFFFF);
        for (Tracker.Spawner s : Tracker.visible()) {
            DrawStyle style = c.fillOpacity > 0 ? DrawStyle.filledAndStroked(stroke, 3f, fill) : DrawStyle.stroked(stroke, 3f);
            var box = GizmoDrawing.box(s.pos(), style);
            if (c.throughWalls) box.ignoreOcclusion();
            if (c.ring && s.range() > 0 && s.pos().getSquaredDistance(mc.player.getX(), mc.player.getY(), mc.player.getZ()) < 160.0 * 160.0) {
                boolean inside = s.pos().getSquaredDistance(mc.player.getX(), mc.player.getY(), mc.player.getZ()) <= (double) s.range() * s.range();
                int alpha = Math.round((inside ? 0.8f : 0.4f) * 255);
                int col = (alpha << 24) | (c.color & 0xFFFFFF);
                Vec3d ctr = Vec3d.ofCenter(s.pos());
                Vec3d prev = null;
                for (int i = 0; i <= 64; i++) {
                    double a = Math.PI * 2 * i / 64.0;
                    Vec3d p = ctr.add(Math.cos(a) * s.range(), 0, Math.sin(a) * s.range());
                    if (prev != null) {
                        var line = GizmoDrawing.line(prev, p, col, 1.5f);
                        if (c.throughWalls) line.ignoreOcclusion();
                    }
                    prev = p;
                }
            }
        }
    }

    /** Beschriftung ueber dem Spawner (2D-Projektion). */
    public static void drawLabels(DrawContext ctx) {
        Config c = Config.INSTANCE;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!c.enabled || !c.labels || mc.player == null || mc.options.hudHidden) return;
        double fov = Math.toRadians(mc.options.getFov().getValue());
        double yaw = Math.toRadians(mc.player.getYaw());
        double pitch = Math.toRadians(mc.player.getPitch());
        Vec3d f = new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        Vec3d r = new Vec3d(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3d u = r.crossProduct(f);
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        double aspect = (double) w / h, t = Math.tan(fov / 2);
        Vec3d eye = mc.player.getEyePos();
        int n = 0;
        for (Tracker.Spawner s : Tracker.visible()) {
            if (n++ >= 24) break;
            Vec3d d = Vec3d.ofCenter(s.pos()).add(0, 1.2, 0).subtract(eye);
            double depth = d.dotProduct(f);
            if (depth < 0.3) continue;
            double sx = w / 2.0 * (1 + d.dotProduct(r) / (depth * t * aspect));
            double sy = h / 2.0 * (1 - d.dotProduct(u) / (depth * t));
            if (sx < -50 || sx > w + 50 || sy < -20 || sy > h + 20) continue;
            BlockPos p = s.pos();
            long dist = Math.round(Math.sqrt(p.getSquaredDistance(eye.x, eye.y, eye.z)));
            String l1 = s.mobName();
            String l2 = dist + "m" + (s.range() > 0 ? "  ·  " + s.range() + "b" : "") + (s.leaked() ? "  ·  hidden" : "");
            var tr = mc.textRenderer;
            int col = 0xFF000000 | (c.color & 0xFFFFFF);
            ctx.drawText(tr, l1, (int) sx - tr.getWidth(l1) / 2, (int) sy - 10, col, true);
            ctx.drawText(tr, l2, (int) sx - tr.getWidth(l2) / 2, (int) sy, 0xFFBBBBBB, true);
        }
    }
}
