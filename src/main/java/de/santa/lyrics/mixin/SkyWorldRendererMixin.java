package de.santa.lyrics.mixin;

import de.santa.lyrics.SkyText;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class SkyWorldRendererMixin {
    @Inject(method = "collectGizmos", at = @At("HEAD"))
    private void skylyrics$collect(CallbackInfo ci) {
        try (GizmoDrawing.CollectorScope scope = ((WorldRenderer) (Object) this).startDrawingGizmos()) {
            SkyText.draw();
        } catch (Throwable t) {
            SkyText.onError(t);
        }
    }
}
