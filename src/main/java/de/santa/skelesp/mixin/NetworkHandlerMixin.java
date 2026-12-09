package de.santa.skelesp.mixin;

import de.santa.skelesp.Tracker;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Faengt Block-Entity-Daten direkt aus den Paketen ab – auch fuer Spawner, die der Server als anderen Block tarnt. */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class NetworkHandlerMixin {
    @Inject(method = "onChunkData", at = @At("HEAD"))
    private void skelesp$chunk(ChunkDataS2CPacket packet, CallbackInfo ci) {
        try {
            packet.getChunkData().getBlockEntities(packet.getChunkX(), packet.getChunkZ())
                    .accept((pos, type, nbt) -> Tracker.ingest(pos, type, nbt));
        } catch (Throwable t) {
            Tracker.onError(t);
        }
    }

    @Inject(method = "onBlockEntityUpdate", at = @At("HEAD"))
    private void skelesp$update(BlockEntityUpdateS2CPacket packet, CallbackInfo ci) {
        try {
            Tracker.ingest(packet.getPos(), packet.getBlockEntityType(), packet.getNbt());
        } catch (Throwable t) {
            Tracker.onError(t);
        }
    }
}
