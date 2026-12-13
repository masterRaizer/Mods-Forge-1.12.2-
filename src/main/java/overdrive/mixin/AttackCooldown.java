package overdrive.mixin;

import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import overdrive.AttackRate;

@Mixin(value = EntityPlayer.class, remap = false)
public abstract class AttackCooldown {
    @Inject(method = {"func_184818_cX", "getCooldownPeriod"}, at = @At("RETURN"), cancellable = true)
    private void allowExtendedAttackSpeed(CallbackInfoReturnable<Float> result) {
        float original = result.getReturnValue();
        float updated = AttackRate.cooldownPeriod((EntityPlayer) (Object) this, original);
        if (updated != original) {
            result.setReturnValue(updated);
        }
    }
}
