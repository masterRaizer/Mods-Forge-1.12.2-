package com.boombox.common;

import com.boombox.Boombox;
import com.boombox.net.Net;
import com.boombox.state.BoomboxData;
import com.boombox.state.BoomboxManager;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.UUID;

public class BlockBoombox extends Block {
    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    public static final PropertyBool PLAYING = PropertyBool.create("playing");

    private static final AxisAlignedBB AABB_NS = new AxisAlignedBB(1 / 16.0, 0, 4.5 / 16.0, 15 / 16.0, 12 / 16.0, 11.5 / 16.0);
    private static final AxisAlignedBB AABB_EW = new AxisAlignedBB(4.5 / 16.0, 0, 1 / 16.0, 11.5 / 16.0, 12 / 16.0, 15 / 16.0);

    public BlockBoombox() {
        super(Material.IRON);
        setRegistryName(Boombox.MODID, "boombox");
        setTranslationKey(Boombox.MODID + ".boombox");
        setCreativeTab(CreativeTabs.DECORATIONS);
        setHardness(1.0F);
        setResistance(2000000F);
        setSoundType(SoundType.METAL);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(PLAYING, false));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, PLAYING);
    }

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3))
                .withProperty(PLAYING, (meta & 4) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() | (state.getValue(PLAYING) ? 4 : 0);
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY,
                                            float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return state.getValue(FACING).getAxis() == EnumFacing.Axis.Z ? AABB_NS : AABB_EW;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
        return BlockFaceShape.UNDEFINED;
    }

    @Override
    @SuppressWarnings("deprecation")
    public EnumPushReaction getPushReaction(IBlockState state) {
        return EnumPushReaction.BLOCK;
    }

    @Override
    public boolean canEntityDestroy(IBlockState state, IBlockAccess world, BlockPos pos, Entity entity) {
        return false;
    }

    @Override
    public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state.getBlock() == this && state.getValue(PLAYING) ? 9 : 0;
    }

    @Override
    public boolean hasTileEntity(IBlockState state) {
        return true;
    }

    @Nullable
    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        return new TileBoombox();
    }

    @Override
    @SuppressWarnings("deprecation")
    public float getPlayerRelativeBlockHardness(IBlockState state, EntityPlayer player, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileBoombox) {
            UUID owner = ((TileBoombox) te).getOwner();
            if (owner != null && !owner.equals(player.getUniqueID())) return 0;
        }
        return super.getPlayerRelativeBlockHardness(state, player, world, pos);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (hand != EnumHand.MAIN_HAND) return true;
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileBoombox)) return false;
        TileBoombox tb = (TileBoombox) te;
        if (world.isRemote) {
            if (!player.isSneaking() && tb.getId() != null) Boombox.proxy.openPlayer(tb.getId());
            return true;
        }
        if (!(player instanceof EntityPlayerMP) || tb.getId() == null) return true;
        EntityPlayerMP mp = (EntityPlayerMP) player;
        BoomboxManager m = BoomboxManager.get(world.getMinecraftServer());
        BoomboxData d = m.getOrCreate(tb.getId(), null);
        if (player.isSneaking()) {
            if (!d.isOwner(mp.getUniqueID(), Net.isOp(mp))) {
                mp.sendStatusMessage(new TextComponentTranslation("boombox.msg.notOwner", d.ownerName), true);
                return true;
            }
            ItemStack stack = makeStack(d);
            tb.pickedUp = true;
            world.setBlockToAir(pos);
            if (!mp.inventory.addItemStackToInventory(stack)) mp.dropItem(stack, false);
            m.changed(d);
        } else {
            Net.sendBoxTo(d, mp);
        }
        return true;
    }

    public static ItemStack makeStack(BoomboxData d) {
        ItemStack stack = new ItemStack(Registration.ITEM);
        ItemBoombox.setId(stack, d.id);
        if (stack.getTagCompound() != null) stack.getTagCompound().setString("ownerName", d.ownerName);
        return stack;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (!world.isRemote && te instanceof TileBoombox && ((TileBoombox) te).getId() != null) {
            TileBoombox tb = (TileBoombox) te;
            BoomboxManager m = BoomboxManager.get(world.getMinecraftServer());
            BoomboxData d = m.getOrCreate(tb.getId(), null);
            if (!tb.pickedUp) {
                EntityItem ei = new EntityItem(world, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, makeStack(d));
                ei.setDefaultPickupDelay();
                world.spawnEntity(ei);
            }
            d.locType = BoomboxData.LOC_NONE;
            if (!tb.pickedUp) d.pause(System.currentTimeMillis());
            m.changed(d);
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        // the item (with its id) is dropped in breakBlock
    }
}
