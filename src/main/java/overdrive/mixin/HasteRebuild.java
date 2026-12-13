package overdrive.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overdrive.TinkersOverdrive;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.tools.ToolNBT;
import slimeknights.tconstruct.tools.modifiers.ModHaste;

@Mixin(value = ModHaste.class, remap = false)
public abstract class HasteRebuild {
    @Inject(method = "applyHarvestBoost", at = @At("HEAD"), cancellable = true)
    private void accumulateExtendedSpeed(ModifierNBT.IntegerNBT data, ToolNBT stats, int tiers, CallbackInfo callback) {
        if (!TinkersOverdrive.extendedModifiers() || data.current <= 128) {
            return;
        }

        int remaining = data.current;
        float speed = stats.speed;
        while (remaining > 0 && speed <= 25f) {
            if (speed <= 15f) {
                speed += 0.15f - 0.05f * speed / 15f;
            } else {
                speed = (float) (speed + (0.1f - 0.05d * (speed - 15f) / 10d));
            }
            remaining--;
        }
        stats.speed = (float) (speed + remaining * 0.05d) + tiers * 0.5f;
        callback.cancel();
    }
}

