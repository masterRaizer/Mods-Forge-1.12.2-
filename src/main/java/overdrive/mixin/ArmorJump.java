package overdrive.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.ArmorMovement;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;

@Mixin(targets = "c4.conarm.common.armor.modifiers.ModShulkerweight", remap = false)
public abstract class ArmorJump {
    @Inject(method = "getJumpBonus(Lslimeknights/tconstruct/library/modifiers/ModifierNBT$IntegerNBT;)F",
        at = @At("RETURN"), cancellable = true)
    private void capPhysicalJumpVelocity(ModifierNBT.IntegerNBT modifier, CallbackInfoReturnable<Float> callback) {
        callback.setReturnValue(ArmorMovement.jumpBonus(callback.getReturnValue()));
    }
}
