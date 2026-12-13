package overdrive;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

public final class ArmorMovement {
    private static final float ORIGINAL_STEP_HEIGHT = 0.6f;
    private static final float ORIGINAL_STRIDE = 2f;
    private static final float ORIGINAL_JUMP_BONUS = 0.4f;
    // Leave room for sideways movement under vanilla's ten-block movement check.
    private static final float STRIDE_LIMIT = 8f;
    // Keep an ordinary jump plus the modifier below the vanilla entity velocity packet limit.
    private static final float JUMP_BONUS_LIMIT = 2.6f;
    private static final Map<EntityPlayer, StepHeight> STEPS = new WeakHashMap<>();

    private ArmorMovement() {}

    public static float stride(float height) {
        float bonus = height - ORIGINAL_STEP_HEIGHT;
        if (!TinkersOverdrive.extendedModifiers() || bonus <= ORIGINAL_STRIDE) {
            return height;
        }
        float extra = bonus - ORIGINAL_STRIDE;
        return ORIGINAL_STEP_HEIGHT + ORIGINAL_STRIDE
            + (STRIDE_LIMIT - ORIGINAL_STRIDE) * (extra / (extra + 32f));
    }

    public static float jumpBonus(float original) {
        if (!TinkersOverdrive.extendedModifiers() || original <= ORIGINAL_JUMP_BONUS) {
            return original;
        }
        float extra = original / ORIGINAL_JUMP_BONUS - 1f;
        return ORIGINAL_JUMP_BONUS + (JUMP_BONUS_LIMIT - ORIGINAL_JUMP_BONUS) * (extra / (extra + 64f));
    }

    public static void updateStride(ItemStack armor, EntityPlayer wearer) {
        if (!(wearer instanceof EntityPlayerMP)) {
            return;
        }
        int level = ModifierNBT.readTag(TinkerUtil.getModifierTag(armor, "high_stride_armor")).level;
        if (!TinkersOverdrive.extendedModifiers() || level <= ORIGINAL_STRIDE || ArmorMovementRuntime.sneaking(wearer)) {
            clearStride(wearer);
            return;
        }

        float current = ArmorMovementRuntime.stepHeight(wearer);
        StepHeight previous = STEPS.get(wearer);
        float base = previous != null && previous.applied == current ? previous.base : current;
        float extended = Math.max(base, stride(ORIGINAL_STEP_HEIGHT + level));
        if (previous == null || previous.base != base || previous.applied != extended) {
            STEPS.put(wearer, new StepHeight(base, extended));
        }
        ArmorMovementRuntime.setStepHeight(wearer, extended);
    }

    public static void clearStride(EntityPlayer wearer) {
        StepHeight previous = STEPS.remove(wearer);
        if (previous != null && ArmorMovementRuntime.stepHeight(wearer) == previous.applied) {
            ArmorMovementRuntime.setStepHeight(wearer, previous.base);
        }
    }

    private static final class StepHeight {
        final float base;
        final float applied;

        StepHeight(float base, float applied) {
            this.base = base;
            this.applied = applied;
        }
    }
}
