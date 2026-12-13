package overdrive.mixin;

import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.TinkersOverdrive;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.tools.modifiers.ModBlasting;

@Mixin(value = ModBlasting.class, remap = false)
public abstract class BlastingProbability {
    @Inject(method = "getBlockDestroyChange", at = @At("HEAD"), cancellable = true)
    private void preserveVanillaTierChance(ItemStack tool, CallbackInfoReturnable<Float> result) {
        if (TinkersOverdrive.extendedModifiers()) {
            int level = ModifierNBT.readTag(TinkerUtil.getModifierTag(tool, "blasting")).level;
            result.setReturnValue(Math.max(0f, Math.min(1f, level / 3f)));
        }
    }
}

