package overdrive.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import overdrive.ExtendedLuck;
import slimeknights.tconstruct.tools.modifiers.ModLuck;

@Mixin(value = ModLuck.class, remap = false)
public abstract class LuckEnchantmentStorage {
    @ModifyVariable(method = "applyEnchantments", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int keepVanillaEnchantmentTagCompatible(int level) {
        return ExtendedLuck.enabled() ? Math.min(level, 3) : level;
    }
}

