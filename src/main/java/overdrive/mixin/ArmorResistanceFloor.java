package overdrive.mixin;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.TinkersOverdrive;

@Mixin(targets = "c4.conarm.common.armor.modifiers.ModResistantType", remap = false)
public abstract class ArmorResistanceFloor {
    @Inject(method = "onHurt", at = @At("RETURN"), cancellable = true)
    private void keepRemainingDamageNonnegative(ItemStack armor, EntityPlayer wearer, DamageSource source,
                                                 float original, float current, LivingHurtEvent event,
                                                 CallbackInfoReturnable<Float> result) {
        if (TinkersOverdrive.extendedModifiers() && result.getReturnValue() < 0f) {
            result.setReturnValue(0f);
        }
    }
}

