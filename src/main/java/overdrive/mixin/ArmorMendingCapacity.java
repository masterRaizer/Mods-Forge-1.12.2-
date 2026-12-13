package overdrive.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.TinkersOverdrive;

@Mixin(targets = "c4.conarm.common.armor.modifiers.ModMending", remap = false)
public abstract class ArmorMendingCapacity {
    @Inject(method = "getMaxXp", at = @At("HEAD"), cancellable = true)
    private void extendCapacity(int level, CallbackInfoReturnable<Integer> result) {
        if (TinkersOverdrive.extendedModifiers() && level > 3) {
            result.setReturnValue((int) Math.min(Integer.MAX_VALUE, 270L * (level - 2)));
        }
    }
}

