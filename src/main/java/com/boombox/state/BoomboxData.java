package com.boombox.state;

import com.boombox.common.BoomboxConfig;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything one boombox remembers: queue, playback, settings, access list and where it is. */
public final class BoomboxData {
    public static final int LOC_NONE = 0;
    public static final int LOC_BLOCK = 1;
    public static final int LOC_PLAYER = 2;

    public static final int REPEAT_OFF = 0;
    public static final int REPEAT_ALL = 1;
    public static final int REPEAT_ONE = 2;

    public final UUID id;
    public UUID owner;
    public String ownerName = "";
    /** Players the owner allowed to control it: uuid -> last known name. */
    public final Map<UUID, String> allowed = new LinkedHashMap<>();

    public final List<String> queue = new ArrayList<>();
    public int index = -1;
    public boolean playing;
    /** Position while paused, in ms. */
    public long pausedPos;
    /** Server wall-clock time at which position 0 would have been, while playing. */
    public long startedAt;
    public int volume = 80;
    public int radius = BoomboxConfig.server.defaultRadius;
    public boolean shuffle;
    public int repeat = REPEAT_OFF;
    /** Name of the list the queue was started from, shown in the menu. */
    public String context = "";

    // location (not all of it is saved)
    public int locType = LOC_NONE;
    public int dim;
    public BlockPos pos = BlockPos.ORIGIN;
    public UUID holder;
    public int holderEntity = -1;
    public long lastSeen = System.currentTimeMillis();

    public BoomboxData(UUID id) {
        this.id = id;
    }

    public long position(long now) {
        return playing ? Math.max(0, now - startedAt) : pausedPos;
    }

    public String currentTrack() {
        return index >= 0 && index < queue.size() ? queue.get(index) : null;
    }

    public boolean canControl(UUID player, boolean op) {
        return op || owner == null || owner.equals(player) || allowed.containsKey(player);
    }

    public boolean isOwner(UUID player, boolean op) {
        return op || owner == null || owner.equals(player);
    }

    public NBTTagCompound save(long now, boolean forClient) {
        NBTTagCompound t = new NBTTagCompound();
        t.setUniqueId("id", id);
        if (owner != null) t.setUniqueId("owner", owner);
        t.setString("ownerName", ownerName);
        NBTTagList al = new NBTTagList();
        for (Map.Entry<UUID, String> e : allowed.entrySet()) {
            NBTTagCompound a = new NBTTagCompound();
            a.setUniqueId("u", e.getKey());
            a.setString("n", e.getValue());
            al.appendTag(a);
        }
        t.setTag("allowed", al);
        NBTTagList q = new NBTTagList();
        for (String s : queue) q.appendTag(new NBTTagString(s));
        t.setTag("queue", q);
        t.setInteger("index", index);
        t.setBoolean("playing", playing);
        t.setLong("pos", position(now));
        t.setInteger("volume", volume);
        t.setInteger("radius", radius);
        t.setBoolean("shuffle", shuffle);
        t.setInteger("repeat", repeat);
        t.setString("context", context);
        t.setInteger("locType", locType);
        t.setInteger("dim", dim);
        t.setLong("blockPos", pos.toLong());
        t.setLong("lastSeen", lastSeen);
        if (forClient) {
            t.setInteger("holderEntity", holderEntity);
            t.setLong("now", now);
        }
        return t;
    }

    public static BoomboxData load(NBTTagCompound t, long now) {
        BoomboxData d = new BoomboxData(t.getUniqueId("id"));
        d.readCommon(t, now);
        return d;
    }

    public void readCommon(NBTTagCompound t, long now) {
        owner = t.hasUniqueId("owner") ? t.getUniqueId("owner") : null;
        ownerName = t.getString("ownerName");
        allowed.clear();
        NBTTagList al = t.getTagList("allowed", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < al.tagCount(); i++) {
            NBTTagCompound a = al.getCompoundTagAt(i);
            allowed.put(a.getUniqueId("u"), a.getString("n"));
        }
        queue.clear();
        NBTTagList q = t.getTagList("queue", Constants.NBT.TAG_STRING);
        for (int i = 0; i < q.tagCount(); i++) queue.add(q.getStringTagAt(i));
        index = t.getInteger("index");
        playing = t.getBoolean("playing");
        long p = t.getLong("pos");
        pausedPos = p;
        startedAt = now - p;
        volume = t.getInteger("volume");
        radius = t.getInteger("radius");
        shuffle = t.getBoolean("shuffle");
        repeat = t.getInteger("repeat");
        context = t.getString("context");
        locType = t.getInteger("locType");
        dim = t.getInteger("dim");
        pos = BlockPos.fromLong(t.getLong("blockPos"));
        lastSeen = t.hasKey("lastSeen") ? t.getLong("lastSeen") : System.currentTimeMillis();
        holderEntity = t.hasKey("holderEntity") ? t.getInteger("holderEntity") : -1;
    }

    // ------------------------------------------------------------- playback

    public void playAt(int i, long now) {
        index = i;
        pausedPos = 0;
        startedAt = now;
        playing = index >= 0 && index < queue.size();
    }

    public void pause(long now) {
        if (!playing) return;
        pausedPos = position(now);
        playing = false;
    }

    public void resume(long now) {
        if (playing || currentTrack() == null) return;
        startedAt = now - pausedPos;
        playing = true;
    }

    public void stop() {
        playing = false;
        pausedPos = 0;
    }

    public void seek(long ms, long now) {
        if (ms < 0) ms = 0;
        pausedPos = ms;
        startedAt = now - ms;
    }

    /** Moves to the next track; returns false when the queue ended. */
    public boolean next(long now, boolean auto) {
        if (queue.isEmpty()) {
            stop();
            return false;
        }
        if (auto && repeat == REPEAT_ONE) {
            boolean was = playing || auto;
            playAt(index, now);
            playing = was;
            return true;
        }
        int n = index + 1;
        if (n >= queue.size()) {
            if (repeat == REPEAT_ALL || !auto) {
                n = 0;
            } else {
                index = 0;
                stop();
                return false;
            }
        }
        boolean was = playing || auto;
        playAt(n, now);
        playing = was;
        return true;
    }

    public void prev(long now) {
        if (queue.isEmpty()) return;
        boolean was = playing;
        if (position(now) > 3000 || index <= 0) {
            playAt(Math.max(0, index), now);
        } else {
            playAt(index - 1, now);
        }
        playing = was;
        if (!playing) pausedPos = 0;
    }

    /** Shuffles everything after the current track. */
    public void shuffleRest(java.util.Random r) {
        if (index < 0 || index >= queue.size() - 1) {
            if (index < 0) java.util.Collections.shuffle(queue, r);
            return;
        }
        List<String> rest = new ArrayList<>(queue.subList(index + 1, queue.size()));
        java.util.Collections.shuffle(rest, r);
        for (int i = 0; i < rest.size(); i++) queue.set(index + 1 + i, rest.get(i));
    }
}
