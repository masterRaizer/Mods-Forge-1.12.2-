package com.boombox.common;

import com.boombox.Boombox;
import com.boombox.state.BoomboxData;
import com.boombox.state.BoomboxManager;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

public class ItemBoombox extends ItemBlock {
    public ItemBoombox(Block block) {
        super(block);
        setMaxStackSize(1);
        setRegistryName(block.getRegistryName());
    }

    @Nullable
    public static UUID getId(ItemStack s) {
        NBTTagCompound t = s.getTagCompound();
        return t != null && t.hasUniqueId("box") ? t.getUniqueId("box") : null;
    }

    public static void setId(ItemStack s, UUID id) {
        NBTTagCompound t = s.getTagCompound();
        if (t == null) {
            t = new NBTTagCompound();
            s.setTagCompound(t);
        }
        t.setUniqueId("box", id);
    }

    /** Gives the stack an id (server only) and makes sure the server knows the boombox. */
    public static UUID ensureId(ItemStack s, EntityPlayerMP holder) {
        UUID id = getId(s);
        if (id == null) {
            id = UUID.randomUUID();
            setId(s, id);
        }
        BoomboxManager m = BoomboxManager.get(holder.getServer());
        BoomboxData d = m.box(id);
        if (d == null) {
            d = m.getOrCreate(id, holder);
            NBTTagCompound t = s.getTagCompound();
            if (t != null) t.setString("ownerName", d.ownerName);
            m.changed(d);
        }
        return id;
    }

    @Override
    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (!world.isRemote && entity instanceof EntityPlayerMP && getId(stack) == null) {
            ensureId(stack, (EntityPlayerMP) entity);
        }
    }

    @Override
    public void onCreated(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote && player instanceof EntityPlayerMP) ensureId(stack, (EntityPlayerMP) player);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack s = player.getHeldItem(hand);
        if (world.isRemote) {
            UUID id = getId(s);
            if (id != null) Boombox.proxy.openPlayer(id);
        } else if (player instanceof EntityPlayerMP) {
            UUID id = ensureId(s, (EntityPlayerMP) player);
            com.boombox.net.Net.sendBoxTo(BoomboxManager.get(world.getMinecraftServer()).box(id), (EntityPlayerMP) player);
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, s);
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side,
                                float hitX, float hitY, float hitZ, IBlockState newState) {
        UUID id = getId(stack);
        if (!world.isRemote && id == null && player instanceof EntityPlayerMP) id = ensureId(stack, (EntityPlayerMP) player);
        if (!super.placeBlockAt(stack, player, world, pos, side, hitX, hitY, hitZ, newState)) return false;
        if (!world.isRemote && id != null) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileBoombox) {
                BoomboxData d = BoomboxManager.get(world.getMinecraftServer()).box(id);
                ((TileBoombox) te).setIdentity(id, d == null ? player.getUniqueID() : d.owner);
                if (d != null) BoomboxManager.updateBlockLight(world.getMinecraftServer(), d);
            }
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        NBTTagCompound t = stack.getTagCompound();
        if (t != null && !t.getString("ownerName").isEmpty()) {
            tooltip.add(TextFormatting.GRAY + net.minecraft.client.resources.I18n.format("boombox.tooltip.owner", t.getString("ownerName")));
        }
        tooltip.add(TextFormatting.DARK_GRAY + net.minecraft.client.resources.I18n.format("boombox.tooltip.use"));
    }
}
