package com.boombox.state;

import com.boombox.Boombox;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-player favourites and own playlists, shared by all boomboxes of that player. */
public final class PlayerMusicData extends WorldSavedData {
    private static final String NAME = Boombox.MODID + "_players";

    public static final class Playlist {
        public String name;
        public final List<String> tracks = new ArrayList<>();

        public Playlist(String name) {
            this.name = name;
        }
    }

    public static final class Lists {
        public final Set<String> favorites = new LinkedHashSet<>();
        /** playlist id -> playlist */
        public final Map<String, Playlist> playlists = new LinkedHashMap<>();

        public NBTTagCompound toNbt() {
            NBTTagCompound t = new NBTTagCompound();
            NBTTagList f = new NBTTagList();
            for (String s : favorites) f.appendTag(new NBTTagString(s));
            t.setTag("fav", f);
            NBTTagList pl = new NBTTagList();
            for (Map.Entry<String, Playlist> e : playlists.entrySet()) {
                NBTTagCompound p = new NBTTagCompound();
                p.setString("id", e.getKey());
                p.setString("name", e.getValue().name);
                NBTTagList tr = new NBTTagList();
                for (String s : e.getValue().tracks) tr.appendTag(new NBTTagString(s));
                p.setTag("tracks", tr);
                pl.appendTag(p);
            }
            t.setTag("playlists", pl);
            return t;
        }

        public static Lists fromNbt(NBTTagCompound t) {
            Lists l = new Lists();
            NBTTagList f = t.getTagList("fav", Constants.NBT.TAG_STRING);
            for (int i = 0; i < f.tagCount(); i++) l.favorites.add(f.getStringTagAt(i));
            NBTTagList pl = t.getTagList("playlists", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < pl.tagCount(); i++) {
                NBTTagCompound p = pl.getCompoundTagAt(i);
                Playlist x = new Playlist(p.getString("name"));
                NBTTagList tr = p.getTagList("tracks", Constants.NBT.TAG_STRING);
                for (int k = 0; k < tr.tagCount(); k++) x.tracks.add(tr.getStringTagAt(k));
                l.playlists.put(p.getString("id"), x);
            }
            return l;
        }
    }

    private final Map<UUID, Lists> players = new HashMap<>();

    public PlayerMusicData(String name) {
        super(name);
    }

    public PlayerMusicData() {
        this(NAME);
    }

    public static PlayerMusicData get(World overworld) {
        MapStorage ms = overworld.getMapStorage();
        PlayerMusicData d = (PlayerMusicData) ms.getOrLoadData(PlayerMusicData.class, NAME);
        if (d == null) {
            d = new PlayerMusicData();
            ms.setData(NAME, d);
        }
        return d;
    }

    public Lists of(UUID player) {
        return players.computeIfAbsent(player, k -> new Lists());
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        players.clear();
        NBTTagList l = nbt.getTagList("players", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < l.tagCount(); i++) {
            NBTTagCompound p = l.getCompoundTagAt(i);
            players.put(p.getUniqueId("u"), Lists.fromNbt(p.getCompoundTag("d")));
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList l = new NBTTagList();
        for (Map.Entry<UUID, Lists> e : players.entrySet()) {
            NBTTagCompound p = new NBTTagCompound();
            p.setUniqueId("u", e.getKey());
            p.setTag("d", e.getValue().toNbt());
            l.appendTag(p);
        }
        nbt.setTag("players", l);
        return nbt;
    }
}
