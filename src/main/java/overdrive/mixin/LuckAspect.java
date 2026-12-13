package overdrive.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.ExtendedLuck;

@Mixin(targets = "slimeknights.tconstruct.tools.modifiers.ModLuck$LuckAspect", remap = false)
public abstract class LuckAspect {
    @Inject(method = "getMaxForLevel", at = @At("HEAD"), cancellable = true)
    private void extendedIngredientBudget(int level, CallbackInfoReturnable<Integer> callback) {
        if (ExtendedLuck.enabled()) {
            callback.setReturnValue(ExtendedLuck.ingredientLimit(level));
        }
    }

    @Inject(method = "getLevel", at = @At("HEAD"), cancellable = true)
    private void extendedTier(int ingredientCount, CallbackInfoReturnable<Integer> callback) {
        if (ExtendedLuck.enabled()) {
            callback.setReturnValue(ExtendedLuck.completedTier(ingredientCount));
        }
    }
}

