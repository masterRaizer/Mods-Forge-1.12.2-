package overdrive.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.Packet;
import net.minecraftforge.common.ForgeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import overdrive.MinecraftRuntime;
import overdrive.TinkersOverdrive;

@Mixin(value = ForgeHooks.class, remap = false)
public abstract class ForgeBreakPrediction {
    // Forge 2860 sends a speculative AIR packet before BreakEvent. Keep the two cancellation/TE packets intact.
    @WrapOperation(method = "onBlockBreakEvent", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/network/NetHandlerPlayServer;func_147359_a(Lnet/minecraft/network/Packet;)V"))
    private static void waitForBreakEvent(NetHandlerPlayServer connection, Packet<?> packet, Operation<Void> original) {
        if (!TinkersOverdrive.fixExtraBlockPrediction() || !MinecraftRuntime.usingTinkerTool(connection)) {
            original.call(connection, packet);
        }
    }
}
