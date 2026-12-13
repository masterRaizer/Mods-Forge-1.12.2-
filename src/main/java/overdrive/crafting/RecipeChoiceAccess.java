package overdrive.crafting;

import net.minecraft.util.ResourceLocation;

public interface RecipeChoiceAccess {
    ResourceLocation overdriveRecipeChoice();
    void overdriveChooseRecipe(ResourceLocation recipe);
}

