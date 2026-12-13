package overdrive.crafting;

import net.minecraft.inventory.Container;
import net.minecraft.util.ResourceLocation;

final class ClientRecipeAcknowledgment {
    private ClientRecipeAcknowledgment() {}

    static void schedule(RecipeChoiceNetwork.Confirm result) {
        ClientCraftingRuntime.schedule(() -> {
            Container container = ClientCraftingRuntime.openContainer();
            if (container == null || CraftingRuntime.windowId(container) != result.windowId) {
                return;
            }

            RecipeChoices.Grid grid = RecipeChoices.grid(container);
            ResourceLocation accepted = result.recipe();
            if (grid != null && result.updateChoice) {
                ((RecipeChoiceAccess) grid.matrix).overdriveChooseRecipe(accepted);
            }
            RecipePickerOverlay.selectionFinished(container);
        });
    }
}


