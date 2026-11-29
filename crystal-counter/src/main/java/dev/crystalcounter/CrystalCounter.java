package dev.crystalcounter;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.crystalcounter.ui.CrystalMenuScreen;
import dev.crystalcounter.ui.HudEditorScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Client-side crystal counter.
 *
 * The server never tells the client who placed an End Crystal, so we guess:
 * when a crystal entity appears, it is credited to the closest player within
 * reach who is holding End Crystals (main hand or off hand).
 */
public class CrystalCounter implements ClientModInitializer {
	public static final String MOD_ID = "crystalcounter";
	public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
	public static String VERSION = "?";

	/** Max distance (eyes -> crystal) at which a player can have placed a crystal. */
	private static final double PLACE_REACH = 6.5;
	/** Ignore crystals that appear further away than this from us (tracking-range edge, chunk loads). */
	private static final double MAX_DISTANCE_FROM_SELF = 48.0;
	/** Ticks after joining a world in which spawned crystals are ignored (already existing crystals). */
	private static final int JOIN_GRACE_TICKS = 40;

	private static final Map<UUID, Integer> COUNTS = new HashMap<>();
	private static final Map<UUID, String> NAMES = new HashMap<>();
	private static final Set<UUID> DEAD = new HashSet<>();

	private static int graceTicks = 0;
	private static Screen pendingScreen;

	@Override
	public void onInitializeClient() {
		VERSION = FabricLoader.getInstance().getModContainer(MOD_ID)
				.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
		CrystalConfig.load();
		Keybinds.register();

		ClientEntityEvents.ENTITY_LOAD.register(CrystalCounter::onEntityLoad);

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			resetAll();
			graceTicks = JOIN_GRACE_TICKS;
		});

		ClientTickEvents.END_CLIENT_TICK.register(CrystalCounter::onTick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), CrystalHud::render);

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
				ClientCommandManager.literal("crystals")
						.executes(ctx -> {
							printList();
							return 1;
						})
						.then(ClientCommandManager.literal("menu").executes(ctx -> {
							pendingScreen = new CrystalMenuScreen();
							return 1;
						}))
						.then(ClientCommandManager.literal("edit").executes(ctx -> {
							pendingScreen = new HudEditorScreen(null);
							return 1;
						}))
						.then(ClientCommandManager.literal("reset").executes(ctx -> {
							resetAll();
							msg(Component.literal("Alle Crystal-Counts zurückgesetzt.").withStyle(ChatFormatting.GRAY));
							return 1;
						}))
						.then(ClientCommandManager.literal("get")
								.then(ClientCommandManager.argument("player", StringArgumentType.word()).executes(ctx -> {
									String name = StringArgumentType.getString(ctx, "player");
									int count = getCountByName(name);
									msg(Component.literal(name + ": ").withStyle(ChatFormatting.GRAY)
											.append(Component.literal(String.valueOf(count)).withStyle(ChatFormatting.LIGHT_PURPLE))
											.append(Component.literal(" Crystals").withStyle(ChatFormatting.GRAY)));
									return 1;
								})))
		));
	}

	private static void onEntityLoad(Entity entity, ClientLevel level) {
		if (!(entity instanceof EndCrystal crystal)) return;
		if (graceTicks > 0) return;

		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Vec3 pos = crystal.position();
		if (mc.player.position().distanceTo(pos) > MAX_DISTANCE_FROM_SELF) return;

		Player best = null;
		double bestDist = Double.MAX_VALUE;
		for (Player p : level.players()) {
			if (p.isSpectator() || !p.isAlive()) continue;
			if (!holdsCrystal(p)) continue;
			double d = p.getEyePosition().distanceTo(pos);
			if (d <= PLACE_REACH && d < bestDist) {
				best = p;
				bestDist = d;
			}
		}
		if (best == null) return;
		if (best == mc.player && !CrystalConfig.get().countSelf) return;

		UUID id = best.getUUID();
		COUNTS.merge(id, 1, Integer::sum);
		NAMES.put(id, best.getGameProfile().name());
		DEAD.remove(id);
	}

	private static boolean holdsCrystal(Player p) {
		return p.getMainHandItem().is(Items.END_CRYSTAL) || p.getOffhandItem().is(Items.END_CRYSTAL);
	}

	private static void onTick(Minecraft mc) {
		if (graceTicks > 0) graceTicks--;

		if (pendingScreen != null) {
			mc.setScreen(pendingScreen);
			pendingScreen = null;
		}
		handleKeys(mc);

		if (mc.level == null) return;
		for (Player p : mc.level.players()) {
			UUID id = p.getUUID();
			if (p.isDeadOrDying()) {
				if (DEAD.add(id)) {
					Integer count = COUNTS.remove(id);
					if (CrystalConfig.get().deathMessages && count != null && count > 0) {
						msg(Component.literal(NAMES.getOrDefault(id, "?")).withStyle(ChatFormatting.WHITE)
								.append(Component.literal(" ist gestorben nach ").withStyle(ChatFormatting.GRAY))
								.append(Component.literal(String.valueOf(count)).withStyle(ChatFormatting.LIGHT_PURPLE))
								.append(Component.literal(count == 1 ? " Crystal." : " Crystals.").withStyle(ChatFormatting.GRAY)));
					}
				}
			} else {
				DEAD.remove(id);
			}
		}
	}

	private static void handleKeys(Minecraft mc) {
		CrystalConfig cfg = CrystalConfig.get();
		while (Keybinds.OPEN_MENU.consumeClick()) {
			if (mc.screen == null) mc.setScreen(new CrystalMenuScreen());
		}
		while (Keybinds.EDIT_HUD.consumeClick()) {
			if (mc.screen == null) mc.setScreen(new HudEditorScreen(null));
		}
		while (Keybinds.TOGGLE_HUD.consumeClick()) {
			cfg.hudEnabled = !cfg.hudEnabled;
			CrystalConfig.save();
			actionBar(Component.literal("Crystal-HUD: ").withStyle(ChatFormatting.GRAY)
					.append(cfg.hudEnabled ? Component.literal("AN").withStyle(ChatFormatting.GREEN)
							: Component.literal("AUS").withStyle(ChatFormatting.RED)));
		}
		while (Keybinds.RESET.consumeClick()) {
			resetAll();
			actionBar(Component.literal("Crystal-Counts zurückgesetzt").withStyle(ChatFormatting.GRAY));
		}
	}

	public static int getCount(UUID id) {
		return COUNTS.getOrDefault(id, 0);
	}

	public static int getCountByName(String name) {
		for (Map.Entry<UUID, String> e : NAMES.entrySet()) {
			if (e.getValue().equalsIgnoreCase(name)) return COUNTS.getOrDefault(e.getKey(), 0);
		}
		return 0;
	}

	/** Entries sorted by count, highest first. */
	public static List<Map.Entry<String, Integer>> sortedEntries() {
		List<Map.Entry<String, Integer>> list = new ArrayList<>();
		for (Map.Entry<UUID, Integer> e : COUNTS.entrySet()) {
			list.add(Map.entry(NAMES.getOrDefault(e.getKey(), "?"), e.getValue()));
		}
		list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
		return list;
	}

	public static void resetAll() {
		COUNTS.clear();
		NAMES.clear();
		DEAD.clear();
	}

	private static void printList() {
		List<Map.Entry<String, Integer>> list = sortedEntries();
		if (list.isEmpty()) {
			msg(Component.literal("Noch keine Crystals gezählt.").withStyle(ChatFormatting.GRAY));
			return;
		}
		msg(Component.literal("Crystal-Counts:").withStyle(ChatFormatting.LIGHT_PURPLE));
		for (Map.Entry<String, Integer> e : list) {
			msg(Component.literal(" " + e.getKey() + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(String.valueOf(e.getValue())).withStyle(ChatFormatting.WHITE)));
		}
	}

	private static void msg(Component text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		mc.player.displayClientMessage(
				Component.literal("[Crystals] ").withStyle(ChatFormatting.DARK_PURPLE).append(text), false);
	}

	private static void actionBar(Component text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.displayClientMessage(text, true);
	}
}
