package overdrive.mixin;

import net.minecraft.nbt.NBTTagCompound;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overdrive.TinkersOverdrive;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.tools.modifiers.ModSharpness;

@Mixin(value = ModSharpness.class, remap = false)
public abstract class SharpnessRebuild {
    @Shadow @Final private int max;

    @Inject(method = "applyEffect", at = @At("HEAD"), cancellable = true)
    private void accumulateExtendedAttack(NBTTagCompound root, NBTTagCompound modifier, CallbackInfo callback) {
        if (!TinkersOverdrive.extendedModifiers()) {
            return;
        }
        int count = ModifierNBT.readInteger(modifier).current;
        if (count <= 128) {
            return;
        }

        float baseAttack = TagUtil.getOriginalToolStats(root).attack;
        float attack = baseAttack;
        int remaining = count;
        while (remaining > 0 && attack <= 20f) {
            if (attack <= 10f) {
                attack += 0.05f - 0.025f * attack / 10f;
            } else {
                attack = (float) (attack + (0.025f - 0.01d * attack / 20d));
            }
            remaining--;
        }

        attack = (float) (attack + remaining * 0.015d) + (count / max) * 0.25f;
        TinkersOverdrive.addAttack(TagUtil.getToolTag(root), attack - baseAttack);
        callback.cancel();
    }
}

