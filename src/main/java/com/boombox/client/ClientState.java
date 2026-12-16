package com.boombox.client;

import com.boombox.library.Track;
import com.boombox.state.BoomboxData;
import com.boombox.state.PlayerMusicData;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** What the client knows about the server's library, boomboxes and the player's own lists. */
public final class ClientState {
    public static List<Track> tracks = Collections.emptyList();
    public static Map<String, Track> byId = Collections.emptyMap();
    /** folder path -> tracks in that folder (only folders that hold tracks directly). */
    public static Map<String, List<Track>> folders = Collections.emptyMap();
    public static int libraryVersion = -1;
    private static final Map<Integer, List<Track>> pending = new HashMap<>();
    private static int pendingVersion = -1;

    public static final Map<UUID, BoomboxData> boxes = new LinkedHashMap<>();
    public static PlayerMusicData.Lists lists = new PlayerMusicData.Lists();

    public static int minRadius = 8;
    public static int maxRadius = 64;
    public static boolean op;
    private static long offset;

    public static boolean scanRunning;
    public static int scanDone;
    public static int scanTotal;
    public static String scanResult = "";
    public static int[] scanCounts;
    public static boolean serverHasFfmpeg = true;
    /** Bumped on any change, so screens know when to rebuild their lists. */
    public static int revision;

    private ClientState() {}

    public static long serverNow() {
        return System.currentTimeMillis() + offset;
    }

    public static void clear() {
        tracks = Collections.emptyList();
        byId = Collections.emptyMap();
        folders = Collections.emptyMap();
        libraryVersion = -1;
        pending.clear();
        boxes.clear();
        lists = new PlayerMusicData.Lists();
        op = false;
        scanRunning = false;
        revision++;
    }

    public static void onMessage(String type, NBTTagCompound t) {
        switch (type) {
            case "hello":
                minRadius = t.getInteger("minRadius");
                maxRadius = t.getInteger("maxRadius");
                op = t.getBoolean("op");
                offset = t.getLong("now") - System.currentTimeMillis();
                break;
            case "lib":
                onLibraryPage(t);
                break;
            case "box": {
                long now = t.getLong("now");
                offset = now - System.currentTimeMillis();
                BoomboxData d = BoomboxData.load(t, now);
                d.holder = t.hasUniqueId("holder") ? t.getUniqueId("holder") : null;
                boxes.put(d.id, d);
                break;
            }
            case "lists":
                lists = PlayerMusicData.Lists.fromNbt(t);
                break;
            case "scan":
                scanRunning = t.getBoolean("running");
                scanDone = t.getInteger("done");
                scanTotal = t.getInteger("total");
                scanResult = t.getString("result");
                scanCounts = t.hasKey("counts") ? t.getIntArray("counts") : null;
                serverHasFfmpeg = t.getBoolean("ffmpeg");
                break;
            default:
                return;
        }
        revision++;
    }

    private static void onLibraryPage(NBTTagCompound t) {
        int ver = t.getInteger("ver");
        if (ver != pendingVersion) {
            pending.clear();
            pendingVersion = ver;
        }
        NBTTagList l = t.getTagList("tracks", Constants.NBT.TAG_COMPOUND);
        List<Track> page = new ArrayList<>(l.tagCount());
        for (int i = 0; i < l.tagCount(); i++) page.add(Track.fromNbt(l.getCompoundTagAt(i)));
        pending.put(t.getInteger("page"), page);
        int pages = t.getInteger("pages");
        if (pending.size() < pages) return;
        List<Track> all = new ArrayList<>();
        for (int i = 0; i < pages; i++) {
            List<Track> p = pending.get(i);
            if (p != null) all.addAll(p);
        }
        pending.clear();
        Map<String, Track> ids = new HashMap<>();
        Map<String, List<Track>> fold = new TreeMap<>(com.boombox.library.NaturalOrder::compare);
        for (Track tr : all) {
            ids.put(tr.id, tr);
            if (!tr.folder.isEmpty()) fold.computeIfAbsent(tr.folder, k -> new ArrayList<>()).add(tr);
        }
        tracks = Collections.unmodifiableList(all);
        byId = ids;
        folders = fold;
        libraryVersion = ver;
    }

    public static Track track(String id) {
        return id == null ? null : byId.get(id);
    }

    public static List<Track> resolve(List<String> ids) {
        List<Track> out = new ArrayList<>(ids.size());
        for (String id : ids) {
            Track t = byId.get(id);
            if (t != null) out.add(t);
        }
        return out;
    }
}
