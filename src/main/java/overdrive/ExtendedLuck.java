package overdrive;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import slimeknights.tconstruct.tools.TinkerModifiers;

public final class ExtendedLuck {
    private static final ResourceLocation FORTUNE = new ResourceLocation("minecraft", "fortune");
    private static final ResourceLocation LOOTING = new ResourceLocation("minecraft", "looting");
    private static boolean enabled;

    private ExtendedLuck() {}

    static void enable() {
        enabled = true;
    }

    public static boolean enabled() {
        return enabled;
    }

    public static int effectiveLevel(Enchantment enchantment, ItemStack stack, int vanillaLevel) {
        if (!enabled || vanillaLevel <= 0 || !(MinecraftRuntime.item(stack) instanceof slimeknights.tconstruct.library.tinkering.TinkersItem)) {
            return vanillaLevel;
        }
        ResourceLocation id = enchantment.getRegistryName();
        if (!FORTUNE.equals(id) && !LOOTING.equals(id)) {
            return vanillaLevel;
        }
        return Math.max(vanillaLevel, TinkerModifiers.modLuck.getLuckLevel(stack));
    }

    public static int ingredientLimit(int tier) {
        if (tier <= 3) {
            return Math.max(0, tier * (tier + 1) * 30);
        }
        return (int) Math.min(Integer.MAX_VALUE, 360L + (tier - 3L) * 180L);
    }

    public static int completedTier(int ingredientCount) {
        if (ingredientCount >= 360) {
            return 3 + (ingredientCount - 360) / 180;
        }
        if (ingredientCount >= 180) {
            return 2;
        }
        return ingredientCount >= 60 ? 1 : 0;
    }
}


