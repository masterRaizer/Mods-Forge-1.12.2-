package overdrive.mixin;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overdrive.ArmorMovement;

@Mixin(targets = "c4.conarm.common.armor.modifiers.ModHighStride", remap = false)
public abstract class ArmorStride {
    @Inject(method = "onArmorTick", at = @At("HEAD"))
    private void updateServerStepHeight(ItemStack armor, World world, EntityPlayer wearer, CallbackInfo callback) {
        ArmorMovement.updateStride(armor, wearer);
    }

    @ModifyArg(method = "onArmorTick", index = 0, at = @At(value = "INVOKE",
        target = "Lc4/conarm/common/network/SetStepHeightPacket;<init>(F)V"))
    private float safeClientStepHeight(float height) {
        return ArmorMovement.stride(height);
    }

    @Inject(method = "onArmorRemoved", at = @At("HEAD"))
    private void restoreServerStepHeight(ItemStack armor, EntityPlayer wearer, int index, CallbackInfo callback) {
        ArmorMovement.clearStride(wearer);
    }
}
