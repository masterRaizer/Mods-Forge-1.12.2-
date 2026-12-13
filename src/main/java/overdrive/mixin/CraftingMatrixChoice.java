package overdrive.mixin;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import overdrive.crafting.RecipeChoiceAccess;

@Mixin(value = InventoryCrafting.class, remap = false)
public abstract class CraftingMatrixChoice implements RecipeChoiceAccess {
    @Unique private ResourceLocation overdriveSelectedRecipe;

    @Override public ResourceLocation overdriveRecipeChoice() { return overdriveSelectedRecipe; }
    @Override public void overdriveChooseRecipe(ResourceLocation recipe) { overdriveSelectedRecipe = recipe; }
}

