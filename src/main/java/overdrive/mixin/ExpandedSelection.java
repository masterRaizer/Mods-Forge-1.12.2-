package overdrive.mixin;

import com.google.common.collect.ImmutableList;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.AreaMining;
import slimeknights.tconstruct.library.utils.ToolHelper;

@Mixin(value = ToolHelper.class, remap = false)
public abstract class ExpandedSelection {
    @Inject(method = "calcAOEBlocks(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/math/BlockPos;IIII)Lcom/google/common/collect/ImmutableList;",
        at = @At("HEAD"), cancellable = true)
    private static void selectWithoutCollecting(ItemStack stack, World world, EntityPlayer player, BlockPos origin,
                                               int width, int height, int depth, int distance,
                                               CallbackInfoReturnable<ImmutableList<BlockPos>> result) {
        if (AreaMining.select(stack, world, player, origin, width, height, depth, distance)) {
            result.setReturnValue(ImmutableList.of());
        }
    }
}

