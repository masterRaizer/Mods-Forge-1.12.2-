package overdrive.mixin;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overdrive.crafting.CraftingRuntime;
import overdrive.crafting.RecipeChoices;
import slimeknights.tconstruct.tools.common.inventory.ContainerCraftingStation;

@Mixin(value = ContainerCraftingStation.class, remap = false)
public abstract class TinkersStationRecipeChoice {
    @Shadow private IRecipe lastRecipe;
    @Unique private boolean overdriveManualRecipe;

    @Inject(method = "func_192389_a", at = @At("HEAD"))
    private void updateCachedSelectedRecipe(World world, EntityPlayer player, InventoryCrafting matrix,
                                            InventoryCraftResult result, CallbackInfo callback) {
        IRecipe chosen = RecipeChoices.matchingChoice(matrix, world);
        if (chosen != null || overdriveManualRecipe) {
            lastRecipe = chosen;
            CraftingRuntime.record(result, chosen);
        }
        overdriveManualRecipe = chosen != null;
    }
}

