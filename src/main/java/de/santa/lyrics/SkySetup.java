package de.santa.lyrics;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.text.Text;

/** Startet Medienabfrage + Lyrics-Laden und die /skylyrics-Befehle fuer die Himmels-Anzeige. */
public class SkySetup implements ClientModInitializer {
    private static final String P = "§b[Sky Lyrics]§r ";
    private static boolean done;

    @Override
    public void onInitializeClient() {
        if (done) return;
        done = true;
        SkyConfig.load();
        Media.start();
        ClientTickEvents.END_CLIENT_TICK.register(c -> { if (SkyConfig.INSTANCE.enabled) Lyrics.update(); });

        ClientCommandRegistrationCallback.EVENT.register((d, reg) -> d.register(
                ClientCommandManager.literal("skylyrics")
                        .executes(c -> { say(c.getSource(), "/skylyrics on|off|title|glow|size <0.3-3>|height <0-80>|distance <40-150>|offset <ms>"); return 1; })
                        .then(ClientCommandManager.literal("on").executes(c -> { SkyConfig.INSTANCE.enabled = true; SkyConfig.save(); say(c.getSource(), "§aAN"); return 1; }))
                        .then(ClientCommandManager.literal("off").executes(c -> { SkyConfig.INSTANCE.enabled = false; SkyConfig.save(); say(c.getSource(), "§cAUS"); return 1; }))
                        .then(ClientCommandManager.literal("title").executes(c -> { SkyConfig.INSTANCE.title = !SkyConfig.INSTANCE.title; SkyConfig.save(); say(c.getSource(), "Titel " + SkyConfig.INSTANCE.title); return 1; }))
                        .then(ClientCommandManager.literal("glow").executes(c -> { SkyConfig.INSTANCE.glow = !SkyConfig.INSTANCE.glow; SkyConfig.save(); say(c.getSource(), "Glow " + SkyConfig.INSTANCE.glow); return 1; }))
                        .then(ClientCommandManager.literal("size").then(ClientCommandManager.argument("v", FloatArgumentType.floatArg(0.3f, 3f)).executes(c -> {
                            SkyConfig.INSTANCE.size = FloatArgumentType.getFloat(c, "v"); SkyConfig.save(); say(c.getSource(), "Größe " + SkyConfig.INSTANCE.size); return 1; })))
                        .then(ClientCommandManager.literal("height").then(ClientCommandManager.argument("v", FloatArgumentType.floatArg(0f, 80f)).executes(c -> {
                            SkyConfig.INSTANCE.height = FloatArgumentType.getFloat(c, "v"); SkyConfig.save(); say(c.getSource(), "Höhe " + SkyConfig.INSTANCE.height); return 1; })))
                        .then(ClientCommandManager.literal("distance").then(ClientCommandManager.argument("v", FloatArgumentType.floatArg(40f, 150f)).executes(c -> {
                            SkyConfig.INSTANCE.distance = FloatArgumentType.getFloat(c, "v"); SkyConfig.save(); say(c.getSource(), "Abstand " + SkyConfig.INSTANCE.distance); return 1; })))
                        .then(ClientCommandManager.literal("offset").then(ClientCommandManager.argument("ms", IntegerArgumentType.integer(-5000, 5000)).executes(c -> {
                            SkyConfig.INSTANCE.offsetMs = IntegerArgumentType.getInteger(c, "ms"); SkyConfig.save(); say(c.getSource(), "Offset " + SkyConfig.INSTANCE.offsetMs + " ms"); return 1; })))));
    }

    private static void say(FabricClientCommandSource s, String m) { s.sendFeedback(Text.literal(P + m)); }
}
