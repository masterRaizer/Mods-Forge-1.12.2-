package com.boombox.common;

import com.boombox.state.BoomboxData;
import com.boombox.state.BoomboxManager;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.UUID;

public class TileBoombox extends TileEntity {
    private UUID id;
    /** Owner, mirrored to the client so it can refuse the break animation for others. */
    private UUID owner;
    /** Set when the block is picked up, so breakBlock does not drop a second item. */
    public boolean pickedUp;

    public UUID getId() {
        return id;
    }

    public UUID getOwner() {
        return owner;
    }

    public void setIdentity(UUID id, UUID owner) {
        this.id = id;
        this.owner = owner;
        markDirty();
        if (world != null && !world.isRemote) {
            register();
            IBlockState s = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, s, s, 3);
        }
    }

    @Override
    public void onLoad() {
        if (world != null && !world.isRemote && id != null) register();
    }

    private void register() {
        if (world.getMinecraftServer() == null || id == null) return;
        BoomboxManager m = BoomboxManager.get(world.getMinecraftServer());
        BoomboxData d = m.getOrCreate(id, null);
        if (owner == null) owner = d.owner;
        m.placedAt(d, world, pos);
    }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    @Override
    public void readFromNBT(NBTTagCompound c) {
        super.readFromNBT(c);
        id = c.hasUniqueId("box") ? c.getUniqueId("box") : null;
        owner = c.hasUniqueId("owner") ? c.getUniqueId("owner") : null;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) {
        super.writeToNBT(c);
        if (id != null) c.setUniqueId("box", id);
        if (owner != null) c.setUniqueId("owner", owner);
        return c;
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        readFromNBT(pkt.getNbtCompound());
    }
}
