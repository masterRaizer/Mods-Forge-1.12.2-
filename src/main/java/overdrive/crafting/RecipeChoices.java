package overdrive.crafting;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerPlayer;
import net.minecraft.inventory.ContainerWorkbench;
import slimeknights.tconstruct.tools.common.inventory.ContainerCraftingStation;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.inventory.Slot;
import net.minecraft.inventory.SlotCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class RecipeChoices {
    private static final Logger LOG = LogManager.getLogger("TinkersOverdrive");
    private static final Field CRAFT_MATRIX = ReflectionHelper.findField(SlotCrafting.class, "craftMatrix", "field_75239_a");

    private RecipeChoices() {}

    public static boolean supports(Container container) {
        return container instanceof ContainerWorkbench || container instanceof ContainerPlayer
            || container instanceof ContainerCraftingStation;
    }

    public static Grid grid(Container container) {
        Grid found = null;
        for (Slot slot : CraftingRuntime.slots(container)) {
            if (!(slot instanceof SlotCrafting) || !(CraftingRuntime.inventory(slot) instanceof InventoryCraftResult)) {
                continue;
            }

            try {
                Object matrix = CRAFT_MATRIX.get(slot);
                if (matrix instanceof InventoryCrafting && matrix instanceof RecipeChoiceAccess) {
                    if (found != null) {
                        return null;
                    }
                    found = new Grid((InventoryCrafting) matrix, slot);
                }
            } catch (IllegalAccessException error) {
                LOG.debug("Cannot locate crafting matrix in {}", container.getClass().getName(), error);
                return null;
            }
        }
        return found;
    }

    public static List<Entry> choices(InventoryCrafting grid, World world) {
        if (world == null || allEmpty(grid)) {
            return Collections.emptyList();
        }

        List<Entry> entries = new ArrayList<>();
        for (IRecipe recipe : ForgeRegistries.RECIPES.getValuesCollection()) {
            ResourceLocation id = recipe.getRegistryName();
            if (id == null) {
                continue;
            }

            try {
                if (CraftingRuntime.matches(recipe, grid, world)) {
                    ItemStack output = CraftingRuntime.result(recipe, grid);
                    if (!CraftingRuntime.empty(output)) {
                        entries.add(new Entry(id, CraftingRuntime.copy(output)));
                    }
                }
            } catch (RuntimeException error) {
                LOG.debug("Recipe {} cannot inspect this crafting grid", id, error);
            }
        }
        return entries;
    }

    private static boolean allEmpty(InventoryCrafting grid) {
        for (int i = 0; i < CraftingRuntime.size(grid); i++) {
            if (!CraftingRuntime.empty(CraftingRuntime.ingredient(grid, i))) {
                return false;
            }
        }
        return true;
    }

    public static IRecipe matchingChoice(InventoryCrafting grid, World world) {
        if (!(grid instanceof RecipeChoiceAccess)) {
            return null;
        }
        RecipeChoiceAccess access = (RecipeChoiceAccess) grid;
        ResourceLocation id = access.overdriveRecipeChoice();
        if (id == null) {
            return null;
        }

        IRecipe recipe = ForgeRegistries.RECIPES.getValue(id);
        if (recipe != null && id.equals(recipe.getRegistryName()) && CraftingRuntime.matches(recipe, grid, world)) {
            return recipe;
        }
        access.overdriveChooseRecipe(null);
        return null;
    }

    public static boolean select(EntityPlayerMP player, int windowId, ResourceLocation id) {
        Container container = CraftingRuntime.openContainer(player);
        if (!supports(container) || CraftingRuntime.windowId(container) != windowId || !CraftingRuntime.canInteract(container, player)) {
            return false;
        }
        Grid grid = grid(container);
        if (grid == null) {
            return false;
        }
        IRecipe recipe = ForgeRegistries.RECIPES.getValue(id);
        World world = CraftingRuntime.world(player);
        if (recipe == null || !id.equals(recipe.getRegistryName()) || !CraftingRuntime.unlocked(player, recipe, world)
            || !CraftingRuntime.matches(recipe, grid.matrix, world)
            || CraftingRuntime.empty(CraftingRuntime.result(recipe, grid.matrix))) {
            return false;
        }

        if (container instanceof ContainerCraftingStation) {
            return SharedCraftingStation.select(player, (ContainerCraftingStation) container, recipe);
        }
        RecipeChoiceAccess access = (RecipeChoiceAccess) grid.matrix;
        ResourceLocation previous = access.overdriveRecipeChoice();
        access.overdriveChooseRecipe(id);
        boolean accepted = false;
        try {
            CraftingRuntime.update(container, grid.matrix);
            accepted = CraftingRuntime.used((InventoryCraftResult) CraftingRuntime.inventory(grid.result)) == recipe;
            return accepted;
        } finally {
            if (!accepted) {
                access.overdriveChooseRecipe(previous);
                CraftingRuntime.update(container, grid.matrix);
            }
        }
    }

    public static final class Grid {
        public final InventoryCrafting matrix;
        public final Slot result;

        Grid(InventoryCrafting matrix, Slot result) {
            this.matrix = matrix;
            this.result = result;
        }
    }

    public static final class Entry {
        public final ResourceLocation recipe;
        public final ItemStack output;

        Entry(ResourceLocation recipe, ItemStack output) {
            this.recipe = recipe;
            this.output = output;
        }
    }
}



