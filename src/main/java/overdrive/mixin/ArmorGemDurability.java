package overdrive.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.nbt.NBTTagCompound;
import org.spongepowered.asm.mixin.Mixin;
import overdrive.NumericSingleEffect;

@Mixin(targets = {"c4.conarm.common.armor.modifiers.ModDiamond", "c4.conarm.common.armor.modifiers.ModEmerald"}, remap = false)
public abstract class ArmorGemDurability {
    @WrapMethod(method = "applyEffect")
    private void multiplyNumericEffects(NBTTagCompound root, NBTTagCompound modifier, Operation<Void> original) {
        NumericSingleEffect.apply(root, modifier, original, true);
    }
}

