package dev.crystalcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Hotkeys, also rebindable in Options → Controls under "Crystal Counter". */
public final class Keybinds {
	private static final KeyMapping.Category CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath(CrystalCounter.MOD_ID, "main"));

	public static KeyMapping OPEN_MENU;
	public static KeyMapping TOGGLE_HUD;
	public static KeyMapping EDIT_HUD;
	public static KeyMapping RESET;

	private Keybinds() {}

	public static void register() {
		OPEN_MENU = key("menu", GLFW.GLFW_KEY_RIGHT_SHIFT);
		TOGGLE_HUD = key("toggle_hud", GLFW.GLFW_KEY_UNKNOWN);
		EDIT_HUD = key("edit_hud", GLFW.GLFW_KEY_UNKNOWN);
		RESET = key("reset", GLFW.GLFW_KEY_UNKNOWN);
	}

	private static KeyMapping key(String name, int code) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key." + CrystalCounter.MOD_ID + "." + name, InputConstants.Type.KEYSYM, code, CATEGORY));
	}
}
