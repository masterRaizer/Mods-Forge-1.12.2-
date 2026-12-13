package overdrive.mixin;

import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.play.client.CPacketPlayerDigging;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overdrive.MinecraftRuntime;
import overdrive.TinkersOverdrive;

@Mixin(value = NetHandlerPlayServer.class, remap = false)
public abstract class DiggingConfirmation {
    @Inject(method = {"func_147345_a", "processPlayerDigging"}, at = @At("RETURN"))
    private void confirmUnfinishedDig(CPacketPlayerDigging packet, CallbackInfo callback) {
        if (TinkersOverdrive.fixExtraBlockPrediction()) {
            MinecraftRuntime.confirmDiggingStart((NetHandlerPlayServer) (Object) this, packet);
        }
    }
}
