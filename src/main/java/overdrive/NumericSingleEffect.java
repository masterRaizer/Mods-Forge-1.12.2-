package overdrive;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TagUtil;

public final class NumericSingleEffect {
    private static final String[] TOOL_KEYS = {"Attack", "MiningSpeed", "AttackSpeedMultiplier"};
    private static final String[] ARMOR_KEYS = {"Defense", "Toughness"};

    private NumericSingleEffect() {}

    public static void apply(NBTTagCompound root, NBTTagCompound modifier, Operation<Void> original, boolean armor) {
        int level = ModifierNBT.readTag(modifier).level;
        if (!TinkersOverdrive.extendedModifiers() || level <= 1) {
            original.call(root, modifier);
            return;
        }

        NBTTagCompound before = TagUtil.getToolTag(root);
        int durabilityBefore = MinecraftRuntime.readInt(before, "Durability");
        String[] keys = armor ? ARMOR_KEYS : TOOL_KEYS;
        float[] previous = new float[keys.length];
        for (int i = 0; i < keys.length; i++) {
            previous[i] = MinecraftRuntime.readFloat(before, keys[i]);
        }

        original.call(root, modifier);
        NBTTagCompound after = TagUtil.getToolTag(root);
        int firstDurability = MinecraftRuntime.readInt(after, "Durability");
        if (firstDurability != durabilityBefore) {
            long change = (long) firstDurability - durabilityBefore;
            long total = durabilityBefore + change * level;
            MinecraftRuntime.writeInt(after, "Durability", (int) Math.max(0, Math.min(Integer.MAX_VALUE, total)));
        }
        for (int i = 0; i < keys.length; i++) {
            float first = MinecraftRuntime.readFloat(after, keys[i]);
            double addition = (double) first - previous[i];
            if (addition != 0 && Double.isFinite(addition)) {
                double next = previous[i] + addition * level;
                MinecraftRuntime.writeFloat(after, keys[i], (float) Math.max(-Float.MAX_VALUE, Math.min(Float.MAX_VALUE, next)));
            }
        }
    }
}

