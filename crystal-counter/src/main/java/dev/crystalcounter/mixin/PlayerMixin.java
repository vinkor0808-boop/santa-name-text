package dev.crystalcounter.mixin;

import dev.crystalcounter.CrystalConfig;
import dev.crystalcounter.CrystalCounter;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Appends " [N]" to a player's display name on the client.
 *
 * Hooking the display name instead of the vanilla nametag renderer means the count
 * also shows up when a client (e.g. NoRisk) draws its own nametags from the display name.
 */
@Mixin(value = Player.class, priority = 1500)
public abstract class PlayerMixin {
	@Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
	private void crystalcounter$appendCount(CallbackInfoReturnable<Component> cir) {
		if (!CrystalConfig.get().nametagEnabled) return;
		Player self = (Player) (Object) this;
		if (!self.level().isClientSide()) return;
		int count = CrystalCounter.getCount(self.getUUID());
		if (count <= 0) return;
		Component original = cir.getReturnValue();
		if (original == null) return;
		cir.setReturnValue(original.copy()
				.append(Component.literal(" [" + count + "]").withStyle(ChatFormatting.LIGHT_PURPLE)));
	}
}
