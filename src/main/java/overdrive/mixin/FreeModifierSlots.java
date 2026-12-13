package overdrive.mixin;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.TinkersOverdrive;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;

@Mixin(value = ModifierAspect.FreeModifierAspect.class, remap = false)
public abstract class FreeModifierSlots {
    @Inject(method = "canApply", at = @At("HEAD"), cancellable = true)
    private void allowFreeModifiers(ItemStack oldTool, ItemStack newTool, CallbackInfoReturnable<Boolean> result) {
        if (TinkersOverdrive.skipSlotConsumption()) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "updateNBT", at = @At("HEAD"), cancellable = true)
    private void keepSlots(NBTTagCompound root, NBTTagCompound modifier, CallbackInfo callback) {
        if (TinkersOverdrive.skipSlotConsumption()) {
            callback.cancel();
        }
    }
}

