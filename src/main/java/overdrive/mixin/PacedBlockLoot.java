package overdrive.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import overdrive.ExperienceBudget;
import overdrive.LootBudget;

@Mixin(value = Block.class, remap = false)
public abstract class PacedBlockLoot {
    @WrapMethod(method = {"func_180657_a", "harvestBlock"})
    private void scopeLoot(World world, EntityPlayer player, BlockPos pos, IBlockState state, TileEntity tile,
                           ItemStack tool, Operation<Void> original) {
        LootBudget.HarvestScope previous = LootBudget.begin(world, tool);
        try {
            original.call(world, player, pos, state, tile, tool);
        } finally {
            LootBudget.end(previous);
        }
    }

    @WrapOperation(method = {"func_180653_a", "dropBlockAsItemWithChance"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraftforge/event/ForgeEventFactory;fireBlockHarvesting(Ljava/util/List;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;IFZLnet/minecraft/entity/player/EntityPlayer;)F"))
    private float preserveSeparateRolls(List<ItemStack> drops, World world, BlockPos pos, IBlockState state,
                                        int fortune, float chance, boolean silk, EntityPlayer player, Operation<Float> original) {
        float effective = original.call(drops, world, pos, state, fortune, chance, silk, player);
        LootBudget.restoreIndependentDropRolls(drops, effective);
        return effective;
    }

    @Inject(method = {"func_180635_a", "spawnAsEntity"}, at = @At("HEAD"), cancellable = true)
    private static void sendThroughDropBudget(World world, BlockPos pos, ItemStack stack, CallbackInfo callback) {
        if (LootBudget.defer(world, pos, stack)) {
            callback.cancel();
        }
    }

    @Inject(method = "getDrops(Lnet/minecraft/util/NonNullList;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;I)V",
        at = @At("HEAD"), cancellable = true)
    private void avoidOneStackPerOreDrop(NonNullList<ItemStack> drops, IBlockAccess access, BlockPos pos,
                                          IBlockState state, int fortune, CallbackInfo callback) {
        if (LootBudget.groupVanillaDrops((Block) (Object) this, drops, access, state, fortune)) {
            callback.cancel();
        }
    }

    @Inject(method = {"func_180637_b", "dropXpOnBlockBreak"}, at = @At("HEAD"), cancellable = true)
    private void sendThroughExperienceBudget(World world, BlockPos pos, int experience, CallbackInfo callback) {
        if (ExperienceBudget.deferBlockExperience(world, pos, experience)) {
            callback.cancel();
        }
    }
}

