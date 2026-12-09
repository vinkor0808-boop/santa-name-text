package de.santa.skelesp.mixin;

import de.santa.skelesp.Render;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @Inject(method = "collectGizmos", at = @At("HEAD"))
    private void skelesp$collect(CallbackInfo ci) {
        try (GizmoDrawing.CollectorScope scope = ((WorldRenderer) (Object) this).startDrawingGizmos()) {
            Render.draw();
        } catch (Throwable t) {
            Render.onError(t);
        }
    }
}
