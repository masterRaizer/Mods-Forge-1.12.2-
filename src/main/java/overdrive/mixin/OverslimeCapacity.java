package overdrive.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import overdrive.TinkersOverdrive;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

@Mixin(targets = "tinkersbackports.traits.TraitOverslime", remap = false)
public abstract class OverslimeCapacity {
    @Shadow
    public static int capacity(ItemStack tool) {
        throw new AssertionError();
    }

    @ModifyExpressionValue(method = "capacity", at = @At(value = "FIELD",
        target = "Ltinkersbackports/TBConfig;overslimeBase:I", opcode = Opcodes.GETSTATIC))
    private static int extendBaseCapacity(int original, ItemStack tool) {
        int level = overdriveOverslimeLevel(tool);
        if (level <= 1) {
            return original;
        }
        net.minecraft.nbt.NBTTagCompound root = TagUtil.getTagSafe(tool);
        int multiplier = TinkerUtil.hasTrait(root, "overcast") ? 2 : 1;
        int overlord = TinkerUtil.hasTrait(root, "overlord")
            ? Math.round(ToolHelper.getMaxDurability(tool) * 0.15f / (1f - 0.15f))
            : 0;
        long room = (Integer.MAX_VALUE - (long) overlord) / multiplier;
        return (int) Math.min(room, (long) original * level);
    }

    @WrapOperation(method = "onUpdate", at = @At(value = "INVOKE", ordinal = 0,
        target = "Ltinkersbackports/traits/TraitOverslime;set(Lnet/minecraft/item/ItemStack;I)V"))
    private void refillProportionately(ItemStack tool, int next, Operation<Void> original) {
        int level = overdriveOverslimeLevel(tool);
        int amount = level <= 1 ? next : (int) Math.min(capacity(tool), (long) next + level - 1);
        original.call(tool, amount);
    }

    @Unique
    private static int overdriveOverslimeLevel(ItemStack tool) {
        return TinkersOverdrive.extendedModifiers()
            ? ModifierNBT.readTag(TinkerUtil.getModifierTag(tool, "overslime")).level
            : 0;
    }
}
