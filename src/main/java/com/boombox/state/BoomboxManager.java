package com.boombox.state;

import com.boombox.Boombox;
import com.boombox.common.BlockBoombox;
import com.boombox.common.ItemBoombox;
import com.boombox.common.TileBoombox;
import com.boombox.library.MusicLibrary;
import com.boombox.library.Track;
import com.boombox.net.Net;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** All boomboxes of the server; saved with the overworld. */
public final class BoomboxManager extends WorldSavedData {
    private static final String NAME = Boombox.MODID + "_boxes";
    private static final long FORGET_AFTER_MS = 90L * 24 * 3600 * 1000;

    private final Map<UUID, BoomboxData> boxes = new LinkedHashMap<>();
    private final Random random = new Random();
    private int tick;

    public BoomboxManager(String name) {
        super(name);
    }

    public BoomboxManager() {
        this(NAME);
    }

    public static BoomboxManager get(MinecraftServer server) {
        World w = server.getWorld(0);
        MapStorage ms = w.getMapStorage();
        BoomboxManager m = (BoomboxManager) ms.getOrLoadData(BoomboxManager.class, NAME);
        if (m == null) {
            m = new BoomboxManager();
            ms.setData(NAME, m);
        }
        return m;
    }

    public BoomboxData box(UUID id) {
        return boxes.get(id);
    }

    public Iterable<BoomboxData> all() {
        return boxes.values();
    }

    public BoomboxData getOrCreate(UUID id, EntityPlayerMP owner) {
        BoomboxData d = boxes.get(id);
        if (d == null) {
            d = new BoomboxData(id);
            if (owner != null) {
                d.owner = owner.getUniqueID();
                d.ownerName = owner.getName();
            }
            boxes.put(id, d);
            markDirty();
        }
        return d;
    }

    public void changed(BoomboxData d) {
        markDirty();
        Net.broadcastBox(d);
    }

    public Random random() {
        return random;
    }

    // ------------------------------------------------------------------ tick

    public void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        MusicLibrary lib = MusicLibrary.get();
        for (BoomboxData d : boxes.values()) {
            if (!d.playing) continue;
            String id = d.currentTrack();
            Track t = id == null || lib == null ? null : lib.track(id);
            if (t == null) {
                // track removed from the library: skip it (but don't spin on an all-missing queue)
                if (lib != null && !lib.scanning() && !lib.tracks().isEmpty() && hasAnyKnown(d, lib)) {
                    d.next(now, true);
                } else {
                    d.pause(now);
                }
                changed(d);
                updateBlockLight(server, d);
                continue;
            }
            if (d.position(now) >= t.durationMs) {
                d.next(now, true);
                changed(d);
                updateBlockLight(server, d);
            }
        }
        if (++tick % 10 == 0) trackLocations(server, now);
    }

    private static boolean hasAnyKnown(BoomboxData d, MusicLibrary lib) {
        for (String s : d.queue) if (lib.track(s) != null) return true;
        return false;
    }

    private void trackLocations(MinecraftServer server, long now) {
        Map<UUID, EntityPlayerMP> carried = new HashMap<>();
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) {
            int n = p.inventory.getSizeInventory();
            for (int i = 0; i < n; i++) {
                ItemStack s = p.inventory.getStackInSlot(i);
                if (s.getItem() instanceof ItemBoombox) {
                    UUID id = ItemBoombox.getId(s);
                    if (id != null) carried.put(id, p);
                }
            }
        }
        Set<UUID> seen = new HashSet<>();
        for (Map.Entry<UUID, EntityPlayerMP> e : carried.entrySet()) {
            BoomboxData d = boxes.get(e.getKey());
            if (d == null) continue;
            // a placed block wins over a copy left in a creative inventory
            if (d.locType == BoomboxData.LOC_BLOCK && placedTileAlive(server, d)) continue;
            seen.add(d.id);
            EntityPlayerMP p = e.getValue();
            if (d.locType != BoomboxData.LOC_PLAYER || !p.getUniqueID().equals(d.holder)
                    || d.holderEntity != p.getEntityId() || d.dim != p.dimension) {
                d.locType = BoomboxData.LOC_PLAYER;
                d.holder = p.getUniqueID();
                d.holderEntity = p.getEntityId();
                d.dim = p.dimension;
                d.lastSeen = now;
                changed(d);
            }
        }
        List<BoomboxData> lost = new ArrayList<>();
        for (BoomboxData d : boxes.values()) {
            if (seen.contains(d.id)) {
                d.lastSeen = now;
                continue;
            }
            if (d.locType == BoomboxData.LOC_PLAYER) {
                lost.add(d);
            } else if (d.locType == BoomboxData.LOC_BLOCK) {
                WorldServer w = server.getWorld(d.dim);
                if (w != null && w.isBlockLoaded(d.pos)) {
                    TileEntity te = w.getTileEntity(d.pos);
                    if (!(te instanceof TileBoombox) || !d.id.equals(((TileBoombox) te).getId())) lost.add(d);
                    else d.lastSeen = now;
                }
            }
        }
        for (BoomboxData d : lost) {
            d.locType = BoomboxData.LOC_NONE;
            d.holder = null;
            d.holderEntity = -1;
            d.pause(now);
            changed(d);
        }
    }

    private static boolean placedTileAlive(MinecraftServer server, BoomboxData d) {
        WorldServer w = server.getWorld(d.dim);
        if (w == null || d.pos == null || !w.isBlockLoaded(d.pos)) return false;
        TileEntity te = w.getTileEntity(d.pos);
        return te instanceof TileBoombox && d.id.equals(((TileBoombox) te).getId());
    }

    /** Called by the tile entity when it is placed or loaded. */
    public void placedAt(BoomboxData d, World w, net.minecraft.util.math.BlockPos pos) {
        if (d.locType == BoomboxData.LOC_BLOCK && d.dim == w.provider.getDimension() && d.pos.equals(pos)) return;
        d.locType = BoomboxData.LOC_BLOCK;
        d.dim = w.provider.getDimension();
        d.pos = pos;
        d.holder = null;
        d.holderEntity = -1;
        d.lastSeen = System.currentTimeMillis();
        changed(d);
    }

    public static void updateBlockLight(MinecraftServer server, BoomboxData d) {
        if (d.locType != BoomboxData.LOC_BLOCK) return;
        WorldServer w = server.getWorld(d.dim);
        if (w == null || !w.isBlockLoaded(d.pos)) return;
        IBlockState s = w.getBlockState(d.pos);
        if (s.getBlock() instanceof BlockBoombox && s.getValue(BlockBoombox.PLAYING) != d.playing) {
            w.setBlockState(d.pos, s.withProperty(BlockBoombox.PLAYING, d.playing), 3);
        }
    }

    // ------------------------------------------------------------------ save

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        boxes.clear();
        long now = System.currentTimeMillis();
        NBTTagList l = nbt.getTagList("boxes", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < l.tagCount(); i++) {
            BoomboxData d = BoomboxData.load(l.getCompoundTagAt(i), now);
            if (now - d.lastSeen > FORGET_AFTER_MS) continue;
            // carried boomboxes are found again when the holder logs in
            if (d.locType == BoomboxData.LOC_PLAYER) {
                d.locType = BoomboxData.LOC_NONE;
                d.pause(now);
            }
            boxes.put(d.id, d);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        long now = System.currentTimeMillis();
        NBTTagList l = new NBTTagList();
        for (BoomboxData d : boxes.values()) l.appendTag(d.save(now, false));
        nbt.setTag("boxes", l);
        return nbt;
    }

    @Override
    public boolean isDirty() {
        // playback position moves all the time; always write so a restart resumes where it was
        return super.isDirty() || !boxes.isEmpty();
    }
}
