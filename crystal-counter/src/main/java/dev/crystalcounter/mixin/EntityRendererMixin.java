package dev.crystalcounter.mixin;

import dev.crystalcounter.CrystalCounter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Appends " [N]" to player nametags when they have placed crystals. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true, require = 0)
	private void crystalcounter$appendCount(Entity entity, CallbackInfoReturnable<Component> cir) {
		if (!CrystalCounter.nametagEnabled || !(entity instanceof Player player)) return;
		Component original = cir.getReturnValue();
		if (original == null) return;
		int count = CrystalCounter.getCount(player.getUUID());
		if (count <= 0) return;
		cir.setReturnValue(original.copy()
				.append(Component.literal(" [" + count + "]").withStyle(ChatFormatting.LIGHT_PURPLE)));
	}
}
