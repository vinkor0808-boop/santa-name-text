package de.santa.lyrics;

import java.util.List;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyLyrics implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("skylyrics");
    private static final String P = "§b[Sky Lyrics]§r ";
    private static KeyBinding toggleKey;

    @Override
    public void onInitializeClient() {
        Config.load();
        Media.start();
        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("skylyrics", "main"));
        toggleKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.skylyrics.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat));

        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            while (toggleKey.wasPressed()) {
                Config.INSTANCE.enabled = !Config.INSTANCE.enabled;
                Config.save();
                if (c.player != null) c.player.sendMessage(Text.literal(P + (Config.INSTANCE.enabled ? "§aAN" : "§cAUS")), false);
            }
            if (Config.INSTANCE.enabled) Lyrics.update();
        });

        HudRenderCallback.EVENT.register((ctx, tick) -> {
            try { draw(ctx); } catch (Throwable t) { LOGGER.error("HUD", t); }
        });

        ClientCommandRegistrationCallback.EVENT.register((d, reg) -> d.register(
                ClientCommandManager.literal("lyrics")
                        .executes(c -> { say(c.getSource(), "/lyrics on|off|title|top|offset <ms>"); return 1; })
                        .then(ClientCommandManager.literal("on").executes(c -> { Config.INSTANCE.enabled = true; Config.save(); say(c.getSource(), "§aAN"); return 1; }))
                        .then(ClientCommandManager.literal("off").executes(c -> { Config.INSTANCE.enabled = false; Config.save(); say(c.getSource(), "§cAUS"); return 1; }))
                        .then(ClientCommandManager.literal("title").executes(c -> { Config.INSTANCE.showTitle = !Config.INSTANCE.showTitle; Config.save(); say(c.getSource(), "Titel " + Config.INSTANCE.showTitle); return 1; }))
                        .then(ClientCommandManager.literal("top").executes(c -> { Config.INSTANCE.top = !Config.INSTANCE.top; Config.save(); say(c.getSource(), Config.INSTANCE.top ? "oben" : "unten"); return 1; }))
                        .then(ClientCommandManager.literal("offset")
                                .then(ClientCommandManager.argument("ms", IntegerArgumentType.integer(-5000, 5000)).executes(c -> {
                                    Config.INSTANCE.offsetMs = IntegerArgumentType.getInteger(c, "ms"); Config.save();
                                    say(c.getSource(), "Offset " + Config.INSTANCE.offsetMs + " ms"); return 1; })))));
    }

    private static void say(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource s, String m) {
        s.sendFeedback(Text.literal(P + m));
    }

    private static void draw(DrawContext ctx) {
        Config cfg = Config.INSTANCE;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!cfg.enabled || mc.player == null || mc.options.hudHidden) return;
        if (SkyConfig.INSTANCE.enabled) return; // Himmels-Anzeige aktiv: kein HUD-Duplikat
        if (Media.title.isEmpty() || !Media.playing) return;
        TextRenderer tr = mc.textRenderer;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        int accent = 0xFF000000 | cfg.color;

        List<Lyrics.Line> l = Lyrics.lines;
        int y = cfg.top ? 24 : h - 78;
        if (cfg.showTitle) {
            String head = Media.artist.isEmpty() ? Media.title : Media.artist + " – " + Media.title;
            ctx.drawText(tr, head, (w - tr.getWidth(head)) / 2, y - 12, 0xFFAAAAAA, true);
        }
        if (l.isEmpty()) {
            String s = Lyrics.status;
            if (!s.isEmpty()) ctx.drawText(tr, s, (w - tr.getWidth(s)) / 2, y, 0xFF888888, true);
            return;
        }
        int idx = Lyrics.indexAt(Media.position() + cfg.offsetMs / 1000.0);
        String prev = idx - 1 >= 0 ? l.get(idx - 1).text() : "";
        String cur = idx >= 0 ? l.get(idx).text() : "♪";
        String next = idx + 1 < l.size() ? l.get(idx + 1).text() : "";
        if (cur.isEmpty()) cur = "♪";
        ctx.drawText(tr, prev, (w - tr.getWidth(prev)) / 2, y, 0xFF777777, true);
        ctx.drawText(tr, cur, (w - tr.getWidth(cur)) / 2, y + 11, accent, true);
        ctx.drawText(tr, next, (w - tr.getWidth(next)) / 2, y + 22, 0xFF999999, true);
    }
}
