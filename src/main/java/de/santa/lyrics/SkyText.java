package de.santa.lyrics;

import java.util.List;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.world.debug.gizmo.TextGizmo;

/** Zeichnet die Lyrics gross in den Himmel (Text in der Welt, folgt der Blickrichtung weich, blendet Zeilen sanft ein und aus). */
public final class SkyText {
    private SkyText() {}

    private static boolean errorLogged;
    private static float viewYaw;
    private static boolean yawInit;
    private static long lastNanos;

    private static int shownIdx = -2;
    private static String curText = "";
    private static String oldText = "";
    private static float curAlpha, oldAlpha;
    private static String lastKey = "";

    public static void onError(Throwable t) {
        if (!errorLogged) {
            errorLogged = true;
            SkyLyrics.LOGGER.error("Sky-Lyrics Render-Fehler", t);
        }
    }

    public static void draw() {
        SkyConfig c = SkyConfig.INSTANCE;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!c.enabled || mc.player == null || Media.title.isEmpty() || !Media.playing) { yawInit = false; return; }

        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;

        // Blickrichtung weich verfolgen
        float pYaw = mc.player.getYaw();
        if (!yawInit) { viewYaw = pYaw; yawInit = true; }
        float d = MathHelper.wrapDegrees(pYaw - viewYaw);
        viewYaw += d * Math.min(1f, 2.2f * dt);

        // aktuelle Zeile bestimmen
        List<Lyrics.Line> lines = Lyrics.lines;
        String key = Media.artist + "\u0000" + Media.title;
        if (!key.equals(lastKey)) { lastKey = key; shownIdx = -2; curText = ""; oldText = ""; curAlpha = 0; oldAlpha = 0; }
        int idx = lines.isEmpty() ? -1 : Lyrics.indexAt(Media.position() + c.offsetMs / 1000.0);
        String text = idx >= 0 ? lines.get(idx).text() : "";
        if (idx != shownIdx) {
            shownIdx = idx;
            if (!curText.isEmpty() && curAlpha > 0.05f) { oldText = curText; oldAlpha = curAlpha; }
            curText = text;
            curAlpha = 0f;
        }
        curAlpha = Math.min(1f, curAlpha + dt * 2.6f);
        oldAlpha = Math.max(0f, oldAlpha - dt * 2.6f);

        Vec3d eye = mc.player.getEyePos();
        float dist = c.distance;
        double yawR = Math.toRadians(viewYaw);
        double fwdX = -Math.sin(yawR), fwdZ = Math.cos(yawR);
        double rightX = -Math.cos(yawR), rightZ = -Math.sin(yawR);

        float lineDeg = 6.5f * c.size;
        if (c.title) {
            String head = Media.artist.isEmpty() ? Media.title : Media.artist + " – " + Media.title;
            put(eye, fwdX, fwdZ, rightX, rightZ, dist, c.height + lineDeg * 1.35f, head, 3.6f * c.size, 0.85f, 0xDDDDDD, false);
        }
        if (!oldText.isEmpty() && oldAlpha > 0.02f) {
            put(eye, fwdX, fwdZ, rightX, rightZ, dist, c.height + 1.6f * (1f - oldAlpha), oldText, lineDeg, oldAlpha, c.textColor, true);
        }
        if (!curText.isEmpty()) {
            float rise = 1.6f * (1f - easeOut(curAlpha));
            put(eye, fwdX, fwdZ, rightX, rightZ, dist, c.height - rise, curText, lineDeg, curAlpha, c.textColor, true);
        }
    }

    private static float easeOut(float t) { float u = 1f - t; return 1f - u * u * u; }

    private static void put(Vec3d eye, double fx, double fz, double rx, double rz, float dist, float elevDeg,
                            String text, float heightDeg, float alpha, int rgb, boolean glow) {
        if (alpha <= 0.01f) return;
        SkyConfig c = SkyConfig.INSTANCE;
        MinecraftClient mc = MinecraftClient.getInstance();
        double el = Math.toRadians(elevDeg);
        double ce = Math.cos(el), se = Math.sin(el);
        Vec3d pos = new Vec3d(eye.x + fx * ce * dist, eye.y + se * dist, eye.z + fz * ce * dist);

        // Groesse: gewuenschte Hoehe in Grad -> Welt-Skalierung (Annahme: 1 Schrift-Pixel = 0,025 Bloecke * scale)
        float px = Math.max(1, mc.textRenderer.getWidth(text));
        float scaleByHeight = (float) (dist * Math.tan(Math.toRadians(heightDeg)) / (9 * 0.025));
        float maxWidthRad = (float) Math.toRadians(110);
        float scaleByWidth = maxWidthRad * dist / (px * 0.025f);
        float scale = Math.min(scaleByHeight, scaleByWidth);

        int a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        if (glow && c.glow) {
            int ga = Math.round(a * 0.35f);
            int gc = (ga << 24) | (c.glowColor & 0xFFFFFF);
            double off = dist * Math.tan(Math.toRadians(heightDeg * 0.06));
            double[][] o = {{off, 0}, {-off, 0}, {0, off}, {0, -off}};
            for (double[] v : o) {
                Vec3d p = new Vec3d(pos.x + rx * v[0], pos.y + v[1], pos.z + rz * v[0]);
                GizmoDrawing.text(text, p, TextGizmo.Style.centered(gc).scaled(scale)).ignoreOcclusion();
            }
        }
        int col = (a << 24) | (rgb & 0xFFFFFF);
        GizmoDrawing.text(text, pos, TextGizmo.Style.centered(col).scaled(scale)).ignoreOcclusion();
    }
}
