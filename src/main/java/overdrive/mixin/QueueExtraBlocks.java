package overdrive.mixin;

import com.google.common.collect.ImmutableList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import overdrive.AreaMining;
import slimeknights.tconstruct.library.tools.IAoeTool;
import slimeknights.tconstruct.library.tools.ToolCore;

@Mixin(value = ToolCore.class, remap = false)
public abstract class QueueExtraBlocks {
    @Redirect(method = "onBlockStartBreak", at = @At(value = "INVOKE",
        target = "Lslimeknights/tconstruct/library/tools/IAoeTool;getAOEBlocks(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/math/BlockPos;)Lcom/google/common/collect/ImmutableList;"))
    private ImmutableList<BlockPos> queueExpandedSelection(IAoeTool tool, ItemStack stack, World world,
                                                           EntityPlayer player, BlockPos origin) {
        if (AreaMining.harvestingExtra()) {
            return ImmutableList.of();
        }
        AreaMining.beginSelection(stack, player);
        try {
            return tool.getAOEBlocks(stack, world, player, origin);
        } finally {
            AreaMining.endSelection();
        }
    }
}

