package overdrive;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.IModifier;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.modifiers.TinkerGuiException;
import slimeknights.tconstruct.library.utils.TinkerUtil;

final class RepeatedApplicationAspect extends ModifierAspect {
    private final String id;
    private final int limit;

    RepeatedApplicationAspect(IModifier modifier, int limit) {
        super(modifier);
        this.id = modifier.getIdentifier();
        this.limit = limit;
    }

    static int applications(ItemStack tool, String id) {
        return applications(ModifierNBT.readTag(TinkerUtil.getModifierTag(tool, id)), id);
    }

    private static int applications(ModifierNBT data, String id) {
        return id.equals(data.identifier) ? Math.max(1, data.level) : 0;
    }

    @Override
    public boolean canApply(ItemStack oldTool, ItemStack newTool) throws TinkerGuiException {
        if (applications(oldTool, id) >= limit) {
            throw new TinkerGuiException(slimeknights.tconstruct.library.Util.translate("gui.error.max_level_modifier", id));
        }
        return true;
    }

    @Override
    public void updateNBT(NBTTagCompound root, NBTTagCompound modifier) {
        ModifierNBT data = ModifierNBT.readTag(modifier);
        data.level = applications(data, id) + 1;
        data.write(modifier);
    }
}



