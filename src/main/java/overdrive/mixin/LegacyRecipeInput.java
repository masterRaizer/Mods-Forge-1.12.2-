package overdrive.mixin;

import net.minecraftforge.client.event.GuiScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overdrive.crafting.RecipePickerOverlay;

@Mixin(targets = "assets.recipehandler.ClientEventHandler", remap = false)
public abstract class LegacyRecipeInput {
    @Inject(method = "mouseDown", at = @At("HEAD"), cancellable = true)
    private void leaveSupportedShiftCraftingToTheContainer(GuiScreenEvent.MouseInputEvent.Post event, CallbackInfo callback) {
        if (RecipePickerOverlay.handles(event.getGui())) {
            callback.cancel();
        }
    }

    @Inject(method = "keyDown", at = @At("HEAD"), cancellable = true)
    private void leaveSupportedRecipeChoiceToThePicker(GuiScreenEvent.KeyboardInputEvent.Post event, CallbackInfo callback) {
        if (RecipePickerOverlay.handles(event.getGui())) {
            callback.cancel();
        }
    }
}

