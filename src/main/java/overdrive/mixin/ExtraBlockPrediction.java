package overdrive.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import overdrive.ExtraHarvest;
import overdrive.MinecraftRuntime;
import overdrive.TinkersOverdrive;
import slimeknights.tconstruct.library.utils.ToolHelper;

@Mixin(value = ToolHelper.class, remap = false)
public abstract class ExtraBlockPrediction {
    @Inject(method = {"breakExtraBlock", "shearExtraBlock"}, at = @At("HEAD"), cancellable = true)
    private static void waitForServer(ItemStack tool, World world, EntityPlayer player, BlockPos extra,
                                      BlockPos origin, CallbackInfo callback) {
        // Forge's server harvest path requires EntityPlayerMP. Client replicas wait for the block update.
        if (TinkersOverdrive.fixExtraBlockPrediction() && !(player instanceof EntityPlayerMP)) {
            callback.cancel();
        }
    }

    @Redirect(method = "breakExtraBlock", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/item/ItemStack;func_179548_a(Lnet/minecraft/world/World;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/entity/player/EntityPlayer;)V"))
    private static void holdDurabilityUntilAccepted(ItemStack stack, World world, IBlockState state, BlockPos pos,
                                                     EntityPlayer player) {
        if (!TinkersOverdrive.fixExtraBlockPrediction()) {
            MinecraftRuntime.onBlockDestroyed(stack, world, state, pos, player);
        }
    }

    @Redirect(method = "breakExtraBlock", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/block/Block;removedByPlayer(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/entity/player/EntityPlayer;Z)Z"))
    private static boolean commitDurability(Block block, IBlockState state, World world, BlockPos pos, EntityPlayer player,
                                             boolean canHarvest, ItemStack stack, World ignoredWorld, EntityPlayer ignoredPlayer,
                                             BlockPos extra, BlockPos origin) {
        boolean removed = block.removedByPlayer(state, world, pos, player, canHarvest);
        if (removed && TinkersOverdrive.fixExtraBlockPrediction()) {
            MinecraftRuntime.onBlockDestroyed(stack, world, state, pos, player);
        }
        return removed;
    }

    @Inject(method = "canBreakExtraBlock", at = @At("HEAD"), cancellable = true)
    private static void checkExtraPosition(ItemStack stack, World world, EntityPlayer player, BlockPos pos,
                                            BlockPos origin, CallbackInfoReturnable<Boolean> result) {
        if (TinkersOverdrive.fixExtraBlockPrediction() && world instanceof WorldServer
            && (!MinecraftRuntime.inLoadedChunk((WorldServer) world, pos) || !MinecraftRuntime.mayMine(world, player, pos))) {
            result.setReturnValue(false);
        }
    }

    @Inject(method = "canBreakExtraBlock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/block/Block;func_176208_a(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/entity/player/EntityPlayer;)V"),
        cancellable = true)
    private static void protectCreativeExtraBlocks(ItemStack stack, World world, EntityPlayer player, BlockPos pos,
                                                     BlockPos origin, CallbackInfoReturnable<Boolean> result) {
        if (TinkersOverdrive.fixExtraBlockPrediction() && player instanceof EntityPlayerMP
            && !ExtraHarvest.canBreak(world, (EntityPlayerMP) player, pos)) {
            result.setReturnValue(false);
        }
    }

    @Redirect(method = "shearExtraBlock", at = @At(value = "INVOKE",
        target = "Lslimeknights/tconstruct/library/utils/ToolHelper;shearBlock(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/math/BlockPos;)Z"))
    private static boolean protectShearedExtraBlocks(ItemStack stack, World world, EntityPlayer player, BlockPos pos) {
        if (TinkersOverdrive.fixExtraBlockPrediction() && player instanceof EntityPlayerMP) {
            return ExtraHarvest.tryShear(stack, world, (EntityPlayerMP) player, pos);
        }
        return ToolHelper.shearBlock(stack, world, player, pos);
    }
}

