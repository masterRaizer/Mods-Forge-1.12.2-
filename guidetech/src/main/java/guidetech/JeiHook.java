package guidetech;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.api.recipe.wrapper.IShapedCraftingRecipeWrapper;
import mezz.jei.ingredients.Ingredients;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Keeps the JEI runtime; writes every JEI recipe category as text (development dump, /gtdump). */
@JEIPlugin
public class JeiHook implements IModPlugin {

    static IJeiRuntime runtime;

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
    }

    /** One file per category: "outputs <= slot | slot | ..."; crafting also as w x h grid. Returns categories written. */
    static int dump(File dir) throws Exception {
        if (runtime == null) {
            return -1;
        }
        File jei = new File(dir, "jei");
        jei.mkdirs();
        int n = 0;
        try (PrintWriter index = new PrintWriter(new File(dir, "jei-categories.txt"), StandardCharsets.UTF_8.name())) {
            for (IRecipeCategory<?> cat : runtime.getRecipeRegistry().getRecipeCategories()) {
                n++;
                @SuppressWarnings({"unchecked", "rawtypes"})
                List<IRecipeWrapper> list = runtime.getRecipeRegistry().getRecipeWrappers((IRecipeCategory) cat);
                String file = cat.getUid().replaceAll("[^A-Za-z0-9_.-]", "_") + ".txt";
                index.println(cat.getUid() + "\t" + cat.getModName() + "\t" + cat.getTitle() + "\t" + list.size() + "\t" + file);
                try (PrintWriter w = new PrintWriter(new File(jei, file), StandardCharsets.UTF_8.name())) {
                    w.println("# " + cat.getUid() + " | " + cat.getModName() + " | " + cat.getTitle());
                    for (IRecipeWrapper r : list) {
                        try {
                            Ingredients ing = new Ingredients();
                            r.getIngredients(ing);
                            StringBuilder sb = new StringBuilder();
                            sb.append(slots(ing.getOutputs(ItemStack.class), ing.getOutputs(FluidStack.class)));
                            sb.append(" <= ");
                            if (r instanceof IShapedCraftingRecipeWrapper) {
                                IShapedCraftingRecipeWrapper s = (IShapedCraftingRecipeWrapper) r;
                                sb.append("[").append(s.getWidth()).append("x").append(s.getHeight()).append("] ");
                            }
                            sb.append(slots(ing.getInputs(ItemStack.class), ing.getInputs(FluidStack.class)));
                            w.println(sb);
                        } catch (Throwable t) {
                            w.println("! " + r.getClass().getName() + " " + t);
                        }
                    }
                }
            }
        }
        return n;
    }

    private static String slots(List<List<ItemStack>> items, List<List<FluidStack>> fluids) {
        StringBuilder sb = new StringBuilder();
        if (items != null) {
            for (List<ItemStack> slot : items) {
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                if (slot == null || slot.isEmpty()) {
                    sb.append("-");
                    continue;
                }
                // alternatives (ore dictionary) joined with " / ", at most 6, the rest as (+N)
                int n = Math.min(6, slot.size());
                for (int i = 0; i < n; i++) {
                    sb.append(i == 0 ? "" : " / ").append(Dump.stack(slot.get(i)));
                }
                if (slot.size() > n) {
                    sb.append(" (+").append(slot.size() - n).append(")");
                }
            }
        }
        if (fluids != null) {
            for (List<FluidStack> slot : fluids) {
                if (slot == null || slot.isEmpty() || slot.get(0) == null) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                sb.append("fluid:").append(slot.get(0).getFluid().getName()).append(" ").append(slot.get(0).amount).append("mB");
            }
        }
        return sb.toString();
    }
}
