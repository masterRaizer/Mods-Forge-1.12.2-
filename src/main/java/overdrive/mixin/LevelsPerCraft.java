package overdrive.mixin;

import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.TinkersOverdrive;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

/**
 * Tinkers lets one Tool Forge craft raise a leveled modifier (Luck, Haste, Sharpness...) by a single level and stops
 * consuming ingredients at the next level boundary. At 100000 levels that is 100000 crafts. With extended modifiers a
 * craft keeps applying the ingredients it was given across level boundaries. The level cap, the ingredient cost of
 * every level and the free-slot checks of MultiAspect stay exactly as Tinkers defines them.
 */
@Mixin(value = ModifierAspect.LevelAspect.class, remap = false)
public abstract class LevelsPerCraft extends ModifierAspect {
    @Shadow @Final private int maxLevel;

    @Inject(method = "canApply", at = @At("HEAD"), cancellable = true)
    private void allowSeveralLevelsPerCraft(ItemStack stack, ItemStack original, CallbackInfoReturnable<Boolean> result) {
        if (!TinkersOverdrive.extendedModifiers()) {
            return;
        }
        int level = ModifierNBT.readTag(TinkerUtil.getModifierTag(stack, parent.getIdentifier())).level;
        if (level < maxLevel) {
            result.setReturnValue(true);
        }
        // At the cap Tinkers' own check runs and reports the maximum level.
    }
}
