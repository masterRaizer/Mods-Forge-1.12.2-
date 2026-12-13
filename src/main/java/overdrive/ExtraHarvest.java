package overdrive;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.IShearable;
import slimeknights.tconstruct.library.utils.ToolHelper;

public final class ExtraHarvest {
    private ExtraHarvest() {}

    public static boolean canBreak(World world, EntityPlayerMP player, BlockPos pos) {
        return ForgeHooks.onBlockBreakEvent(world, MinecraftRuntime.gameType(player), player, pos) != -1;
    }

    public static boolean tryShear(ItemStack stack, World world, EntityPlayerMP player, BlockPos pos) {
        IBlockState state = MinecraftRuntime.state(world, pos);
        Block block = MinecraftRuntime.block(state);
        if (!(block instanceof IShearable) || !((IShearable) block).isShearable(stack, world, pos)) {
            return false;
        }
        // A canceled event consumes the attempt. The caller must not fall through to ordinary harvesting.
        if (canBreak(world, player, pos)) {
            ToolHelper.shearBlock(stack, world, player, pos);
        }
        return true;
    }
}


