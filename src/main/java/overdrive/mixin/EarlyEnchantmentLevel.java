package overdrive.mixin;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.ExtendedLuck;

@Mixin(value = EnchantmentHelper.class, remap = false)
public abstract class EarlyEnchantmentLevel {
    @Inject(method = {"func_77506_a", "getEnchantmentLevel"}, at = @At("RETURN"), cancellable = true)
    private static void readExtendedLuck(Enchantment enchantment, ItemStack stack, CallbackInfoReturnable<Integer> result) {
        int vanillaLevel = result.getReturnValue();
        int level = ExtendedLuck.effectiveLevel(enchantment, stack, vanillaLevel);
        if (level != vanillaLevel) {
            result.setReturnValue(level);
        }
    }
}

