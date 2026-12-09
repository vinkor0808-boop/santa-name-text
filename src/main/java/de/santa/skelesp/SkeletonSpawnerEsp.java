package de.santa.skelesp;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkeletonSpawnerEsp implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("skelesp");
    private static final String P = "§7[Skeleton ESP]§r ";
    private static KeyBinding toggleKey;

    @Override
    public void onInitializeClient() {
        Config.load();
        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("skelesp", "main"));
        toggleKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.skelesp.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat));

        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            while (toggleKey.wasPressed()) {
                Config.INSTANCE.enabled = !Config.INSTANCE.enabled;
                Config.save();
                msg(c, "ESP " + (Config.INSTANCE.enabled ? "§aAN" : "§cAUS"));
            }
            Tracker.tick(c);
        });

        HudRenderCallback.EVENT.register((ctx, tick) -> {
            try { Render.drawLabels(ctx); } catch (Throwable t) { Render.onError(t); }
        });

        ClientCommandRegistrationCallback.EVENT.register((d, reg) -> d.register(
                ClientCommandManager.literal("skelespawner")
                        .executes(c -> { c.getSource().sendFeedback(Text.literal(P + "/skelespawner on|off|all|labels|ring|range <16-256>")); return 1; })
                        .then(ClientCommandManager.literal("on").executes(c -> { Config.INSTANCE.enabled = true; Config.save(); c.getSource().sendFeedback(Text.literal(P + "§aAN")); return 1; }))
                        .then(ClientCommandManager.literal("off").executes(c -> { Config.INSTANCE.enabled = false; Config.save(); c.getSource().sendFeedback(Text.literal(P + "§cAUS")); return 1; }))
                        .then(ClientCommandManager.literal("all").executes(c -> {
                            Config.INSTANCE.onlySkeleton = !Config.INSTANCE.onlySkeleton; Config.save();
                            c.getSource().sendFeedback(Text.literal(P + (Config.INSTANCE.onlySkeleton ? "nur Skeleton" : "alle Spawner"))); return 1; }))
                        .then(ClientCommandManager.literal("labels").executes(c -> {
                            Config.INSTANCE.labels = !Config.INSTANCE.labels; Config.save();
                            c.getSource().sendFeedback(Text.literal(P + "Labels " + Config.INSTANCE.labels)); return 1; }))
                        .then(ClientCommandManager.literal("ring").executes(c -> {
                            Config.INSTANCE.ring = !Config.INSTANCE.ring; Config.save();
                            c.getSource().sendFeedback(Text.literal(P + "Ring " + Config.INSTANCE.ring)); return 1; }))
                        .then(ClientCommandManager.literal("range")
                                .then(ClientCommandManager.argument("blocks", IntegerArgumentType.integer(16, 256)).executes(c -> {
                                    Config.INSTANCE.range = IntegerArgumentType.getInteger(c, "blocks"); Config.save();
                                    c.getSource().sendFeedback(Text.literal(P + "Reichweite " + Config.INSTANCE.range)); return 1; })))));
    }

    private static void msg(MinecraftClient c, String s) {
        if (c.player != null) c.player.sendMessage(Text.literal(P + s), false);
    }
}
