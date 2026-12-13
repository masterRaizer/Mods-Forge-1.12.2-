package overdrive.mixin;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.crafting.CraftingRuntime;
import overdrive.crafting.RecipeChoices;

@Mixin(value = CraftingManager.class, remap = false)
public abstract class CraftingManagerChoice {
    @Inject(method = {"func_192413_b", "findMatchingRecipe"}, at = @At("HEAD"), cancellable = true)
    private static void selectResult(InventoryCrafting grid, World world, CallbackInfoReturnable<IRecipe> result) {
        IRecipe selected = RecipeChoices.matchingChoice(grid, world);
        if (selected != null) {
            result.setReturnValue(selected);
        }
    }

    @Inject(method = {"func_180303_b", "getRemainingItems"}, at = @At("HEAD"), cancellable = true)
    private static void selectRemainder(InventoryCrafting grid, World world,
                                        CallbackInfoReturnable<NonNullList<ItemStack>> result) {
        IRecipe selected = RecipeChoices.matchingChoice(grid, world);
        if (selected != null) {
            result.setReturnValue(CraftingRuntime.remainder(selected, grid));
        }
    }
}

