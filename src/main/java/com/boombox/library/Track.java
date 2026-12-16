package com.boombox.library;

import net.minecraft.nbt.NBTTagCompound;

/** One track of the server library, as both sides see it. */
public final class Track {
    /** Stable id, derived from the path inside the music folder. */
    public final String id;
    /** Changes when the source file changes; part of the client cache key. */
    public final String rev;
    /** Folder inside the music folder, "/"-separated, "" for the root. */
    public final String folder;
    public final String title;
    public final String artist;
    public final String album;
    public final long durationMs;
    /** Size of the converted .ogg in bytes. */
    public final long size;
    public final boolean hasCover;
    /** Position inside the folder, for natural ordering. */
    public final int order;

    public Track(String id, String rev, String folder, String title, String artist, String album,
                 long durationMs, long size, boolean hasCover, int order) {
        this.id = id;
        this.rev = rev;
        this.folder = folder;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.durationMs = durationMs;
        this.size = size;
        this.hasCover = hasCover;
        this.order = order;
    }

    public NBTTagCompound toNbt() {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("i", id);
        t.setString("r", rev);
        t.setString("f", folder);
        t.setString("t", title);
        t.setString("a", artist);
        t.setString("l", album);
        t.setLong("d", durationMs);
        t.setLong("s", size);
        t.setBoolean("c", hasCover);
        t.setInteger("o", order);
        return t;
    }

    public static Track fromNbt(NBTTagCompound t) {
        return new Track(t.getString("i"), t.getString("r"), t.getString("f"), t.getString("t"),
                t.getString("a"), t.getString("l"), t.getLong("d"), t.getLong("s"), t.getBoolean("c"),
                t.getInteger("o"));
    }

    /** Lower-case text the search box matches against. */
    public String searchText() {
        return (title + "\n" + artist + "\n" + album + "\n" + folder).toLowerCase(java.util.Locale.ROOT);
    }
}
