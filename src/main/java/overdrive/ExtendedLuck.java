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

    // Lapis needed per tier. Tiers 1-5 follow Tinkers (60 more per tier: 60, 120, 180, 240, 300).
    // From tier 6 every step is 2% cheaper than the one before (integer math, identical on client and server)
    // until it reaches 9 lapis, one block of lapis per tier. Level 100000 costs 911492 lapis, about 101.3k blocks.
    private static final int TINKERS_TIERS = 5;
    private static final int FLOOR_STEP = 9;
    private static final int[] CUMULATIVE;

    static {
        java.util.List<Integer> totals = new java.util.ArrayList<>();
        totals.add(0);
        int total = 0;
        int step = 0;
        for (int tier = 1; ; tier++) {
            step = tier <= TINKERS_TIERS ? 60 * tier : Math.max(FLOOR_STEP, step * 49 / 50);
            total += step;
            totals.add(total);
            if (tier > TINKERS_TIERS && step == FLOOR_STEP) {
                break;
            }
        }
        CUMULATIVE = new int[totals.size()];
        for (int i = 0; i < CUMULATIVE.length; i++) {
            CUMULATIVE[i] = totals.get(i);
        }
    }

    /** Total lapis needed to complete the given tier. */
    public static int ingredientLimit(int tier) {
        if (tier <= 0) {
            return 0;
        }
        int last = CUMULATIVE.length - 1;
        if (tier <= last) {
            return CUMULATIVE[tier];
        }
        return (int) Math.min(Integer.MAX_VALUE, CUMULATIVE[last] + (long) (tier - last) * FLOOR_STEP);
    }

    /** Highest tier fully paid by the given lapis count. */
    public static int completedTier(int ingredientCount) {
        int last = CUMULATIVE.length - 1;
        if (ingredientCount >= CUMULATIVE[last]) {
            return last + (ingredientCount - CUMULATIVE[last]) / FLOOR_STEP;
        }
        int tier = java.util.Arrays.binarySearch(CUMULATIVE, Math.max(0, ingredientCount));
        return tier >= 0 ? tier : -tier - 2;
    }
}


