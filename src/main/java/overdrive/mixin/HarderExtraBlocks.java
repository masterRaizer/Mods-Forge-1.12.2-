package overdrive.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import overdrive.AreaMining;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * Tinkers skips an extra block of a hammer or excavator strike when it is more than ten times harder than the clicked
 * block. In a netherrack tunnel that leaves every ore and obsidian block behind as a plug the player runs into.
 * With areaMineHarderBlocks the limit is lifted; the tool still has to be effective on and able to harvest the block,
 * and unbreakable blocks (strength zero, an infinite ratio) stay where they are.
 */
@Mixin(value = ToolHelper.class, remap = false)
public abstract class HarderExtraBlocks {
    @ModifyConstant(method = "canBreakExtraBlock", constant = @Constant(floatValue = 10.0f))
    private static float hardnessRatioLimit(float limit) {
        return AreaMining.mineHarderBlocks() ? Float.MAX_VALUE : limit;
    }
}
