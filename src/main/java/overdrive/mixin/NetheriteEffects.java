package overdrive.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.nbt.NBTTagCompound;
import org.spongepowered.asm.mixin.Mixin;
import overdrive.NumericSingleEffect;

@Mixin(targets = "tinkersbackports.modifiers.TBModifiers$1", remap = false)
public abstract class NetheriteEffects {
    @WrapMethod(method = "applyEffect")
    private void multiplyNumericEffects(NBTTagCompound root, NBTTagCompound modifier, Operation<Void> original) {
        NumericSingleEffect.apply(root, modifier, original, false);
    }
}

