package overdrivecheck;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import slimeknights.tconstruct.library.TinkerRegistry;
import slimeknights.tconstruct.library.modifiers.IModifier;

/**
 * Lists every registered item without a creative tab that a player can still make or use:
 * an output of a crafting or smelting recipe, or an item a Tinkers modifier accepts.
 * JEI cannot show such items, which is how the Lava Crystal went missing.
 * One line per item: OVERDRIVE_HIDDEN_ITEM <id> <how it is used>.
 * Then items whose name key is item.null (the name shows untranslated and search misses it):
 * OVERDRIVE_UNNAMED_ITEM <id> <key>.
 */
final class HiddenItemsProbe {
    private HiddenItemsProbe() {}

    static void report() throws Exception {
        Map<String, List<String>> found = new TreeMap<>();
        for (IRecipe recipe : ForgeRegistries.RECIPES.getValuesCollection()) {
            ItemStack out = recipe.func_77571_b();
            mark(found, out, "crafting " + recipe.getRegistryName());
        }
        for (Map.Entry<ItemStack, ItemStack> smelting
                : net.minecraft.item.crafting.FurnaceRecipes.func_77602_a().func_77599_b().entrySet()) {
            mark(found, smelting.getValue(), "smelting");
        }
        for (Item item : ForgeRegistries.ITEMS.getValuesCollection()) {
            if (item.func_77640_w() != null) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            NonNullList<ItemStack> single = NonNullList.func_191197_a(1, stack);
            for (IModifier modifier : TinkerRegistry.getAllModifiers()) {
                try {
                    if (modifier.matches(single).isPresent()) {
                        mark(found, stack, "modifier " + modifier.getIdentifier());
                    }
                } catch (RuntimeException ignored) {
                    // A broken matcher of another mod must not stop the scan.
                }
            }
        }
        for (Map.Entry<String, List<String>> entry : found.entrySet()) {
            System.out.println("OVERDRIVE_HIDDEN_ITEM " + entry.getKey() + " " + String.join("; ", entry.getValue()));
        }
        System.out.println("OVERDRIVE_HIDDEN_ITEMS_DONE " + found.size());
        int unnamed = 0;
        for (Item item : ForgeRegistries.ITEMS.getValuesCollection()) {
            String key;
            try {
                key = new ItemStack(item).func_77977_a();
            } catch (RuntimeException e) {
                continue;
            }
            if (key == null || key.endsWith(".null")) {
                System.out.println("OVERDRIVE_UNNAMED_ITEM " + item.getRegistryName() + " " + key);
                unnamed++;
            }
        }
        System.out.println("OVERDRIVE_UNNAMED_ITEMS_DONE " + unnamed);
    }

    private static void mark(Map<String, List<String>> found, ItemStack stack, String use) {
        if (stack == null || stack.func_190926_b()) {
            return;
        }
        Item item = stack.func_77973_b();
        if (item.func_77640_w() != null || item.getRegistryName() == null) {
            return;
        }
        String id = item.getRegistryName() + ":" + stack.func_77960_j();
        List<String> uses = found.computeIfAbsent(id, key -> new ArrayList<>());
        if (uses.size() < 3 && !uses.contains(use)) {
            uses.add(use);
        }
    }
}
