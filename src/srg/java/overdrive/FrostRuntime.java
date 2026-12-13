package overdrive;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentFrostWalker;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

public final class FrostRuntime {
    private FrostRuntime() {}

    public static void vanilla(EntityLivingBase wearer, World world, BlockPos pos, int level) {
        EnchantmentFrostWalker.func_185266_a(wearer, world, pos, level);
    }

    public static boolean grounded(EntityLivingBase wearer) {
        return wearer.field_70122_E;
    }

    public static ItemStack boots(EntityPlayerMP wearer) {
        return wearer.func_184582_a(EntityEquipmentSlot.FEET);
    }

    public static boolean stillWorn(EntityPlayerMP wearer, WorldServer world, ItemStack boots) {
        return wearer.field_70170_p == world && wearer.func_70089_S() && boots(wearer) == boots;
    }

    public static IBlockState waterToFreeze(WorldServer world, EntityPlayerMP wearer, ItemStack boots, BlockPos pos) {
        IBlockState state = world.func_180495_p(pos);
        if (!(state.func_177230_c() instanceof BlockLiquid) || state.func_185904_a() != Material.field_151586_h
            || state.func_177229_b(BlockLiquid.field_176367_b) != 0
            || !world.func_175623_d(pos.func_177984_a()) || !world.func_175660_a(wearer, pos)
            || !wearer.func_175151_a(pos, EnumFacing.UP, boots)
            || !world.func_190527_a(Blocks.field_185778_de, pos, false, EnumFacing.DOWN, null)) {
            return null;
        }
        return state;
    }

    public static IBlockState ice() {
        return Blocks.field_185778_de.func_176223_P();
    }

    public static void placeIce(WorldServer world, EntityPlayerMP wearer, BlockPos pos, IBlockState previous) {
        if (world.func_180495_p(pos) == previous && world.func_175656_a(pos, ice())) {
            world.func_175684_a(pos, Blocks.field_185778_de,
                MathHelper.func_76136_a(wearer.func_70681_au(), 60, 120));
        }
    }

    public static IBlockState below(WorldServer world, BlockPos pos) {
        return world.func_180495_p(pos.func_177977_b());
    }

    public static EnumHand placementHand() {
        return EnumHand.MAIN_HAND;
    }
}