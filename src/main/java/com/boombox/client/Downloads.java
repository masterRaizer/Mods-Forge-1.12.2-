package com.boombox.client;

import com.boombox.Boombox;
import com.boombox.common.BoomboxConfig;
import com.boombox.library.Track;
import com.boombox.net.MsgData;
import com.boombox.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.nbt.NBTTagCompound;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Client-side cache of tracks and covers downloaded from the server. */
public final class Downloads {
    private static final int MAX_TRACK_DOWNLOADS = 2;
    private static final long RETRY_MS = 30000;

    private static final class Active {
        final byte kind;
        final Track track;
        final File tmp;
        RandomAccessFile raf;
        int received;
        int total = -1;
        long lastData = System.currentTimeMillis();

        Active(byte kind, Track track, File tmp) {
            this.kind = kind;
            this.track = track;
            this.tmp = tmp;
        }
    }

    private static final Map<String, Active> active = new HashMap<>();
    private static final Set<String> wantedTracks = new LinkedHashSet<>();
    private static final Map<String, Long> failed = new HashMap<>();
    private static File dir;
    private static boolean trimmed;

    private Downloads() {}

    private static String key(byte kind, String id) {
        return kind + ":" + id;
    }

    public static File dir() {
        if (dir == null) {
            Minecraft mc = Minecraft.getMinecraft();
            ServerData sd = mc.getCurrentServerData();
            String server = sd == null ? "local" : sd.serverIP;
            String safe = server.replaceAll("[^A-Za-z0-9._-]", "_");
            dir = new File(mc.gameDir, "boombox-cache/" + safe);
            if (!dir.isDirectory() && !dir.mkdirs()) Boombox.LOG.warn("Boombox: cannot create {}", dir);
        }
        return dir;
    }

    public static void reset() {
        for (Active a : active.values()) close(a);
        active.clear();
        wantedTracks.clear();
        failed.clear();
        dir = null;
        trimmed = false;
    }

    public static File file(Track t, byte kind) {
        return new File(dir(), t.id + "_" + t.rev + (kind == MsgData.COVER ? ".jpg" : ".ogg"));
    }

    /** The cached audio file, or null (then it is queued for download). */
    public static File track(Track t) {
        File f = file(t, MsgData.TRACK);
        if (f.isFile() && f.length() == t.size) return f;
        want(t);
        return null;
    }

    public static boolean has(Track t) {
        File f = file(t, MsgData.TRACK);
        return f.isFile() && f.length() == t.size;
    }

    public static void want(Track t) {
        wantedTracks.add(t.id);
    }

    /** 0..1 while downloading, -1 when not downloading. */
    public static float progress(Track t) {
        Active a = active.get(key(MsgData.TRACK, t.id));
        if (a == null || a.total <= 0) return a == null ? -1 : 0;
        return a.received / (float) a.total;
    }

    public static void requestCover(Track t) {
        String k = key(MsgData.COVER, t.id);
        if (active.containsKey(k) || recentlyFailed(k)) return;
        start(MsgData.COVER, t);
    }

    private static boolean recentlyFailed(String k) {
        Long when = failed.get(k);
        return when != null && System.currentTimeMillis() - when < RETRY_MS;
    }

    private static void start(byte kind, Track t) {
        File tmp = new File(dir(), t.id + "_" + t.rev + (kind == MsgData.COVER ? ".jpg" : ".ogg") + ".part");
        Active a = new Active(kind, t, tmp);
        int from = 0;
        if (kind == MsgData.TRACK && tmp.isFile() && tmp.length() < t.size) from = (int) tmp.length();
        else tmp.delete();
        a.received = from;
        active.put(key(kind, t.id), a);
        NBTTagCompound r = new NBTTagCompound();
        r.setByte("kind", kind);
        r.setString("id", t.id);
        r.setInteger("from", from);
        Net.toServer("req", r);
    }

    /** Called every client tick: starts wanted downloads, drops stalled ones. */
    public static void tick() {
        long now = System.currentTimeMillis();
        for (Active a : new ArrayList<>(active.values())) {
            if (now - a.lastData > 20000) {
                close(a);
                active.remove(key(a.kind, a.track.id));
                failed.put(key(a.kind, a.track.id), now);
            }
        }
        int running = 0;
        for (Active a : active.values()) if (a.kind == MsgData.TRACK) running++;
        for (String id : new ArrayList<>(wantedTracks)) {
            if (running >= MAX_TRACK_DOWNLOADS) break;
            Track t = ClientState.track(id);
            String k = key(MsgData.TRACK, id);
            if (t == null || has(t)) {
                wantedTracks.remove(id);
                continue;
            }
            if (active.containsKey(k) || recentlyFailed(k)) continue;
            wantedTracks.remove(id);
            start(MsgData.TRACK, t);
            running++;
        }
        if (!trimmed) {
            trimmed = true;
            trimCache();
        }
    }

    public static void onData(byte kind, String id, String rev, int offset, int total, byte[] data) {
        if (kind == MsgData.MISSING) {
            byte k = "c".equals(rev) ? MsgData.COVER : MsgData.TRACK;
            Active a = active.remove(key(k, id));
            if (a != null) close(a);
            failed.put(key(k, id), System.currentTimeMillis());
            return;
        }
        Active a = active.get(key(kind, id));
        if (a == null || !a.track.rev.equals(rev)) return;
        try {
            if (a.raf == null) a.raf = new RandomAccessFile(a.tmp, "rw");
            a.raf.seek(offset);
            a.raf.write(data);
            a.received = Math.max(a.received, offset + data.length);
            a.total = total;
            a.lastData = System.currentTimeMillis();
            if (a.received >= total) {
                close(a);
                active.remove(key(kind, id));
                File dst = file(a.track, kind);
                if (dst.exists()) dst.delete();
                if (!a.tmp.renameTo(dst)) Boombox.LOG.warn("Boombox: cannot finish {}", dst);
                if (kind == MsgData.COVER) Covers.loaded(a.track);
                trimmed = false;
            }
        } catch (IOException e) {
            Boombox.LOG.warn("Boombox: cannot write {}: {}", a.tmp, e.toString());
            close(a);
            active.remove(key(kind, id));
            failed.put(key(kind, id), System.currentTimeMillis());
        }
    }

    private static void close(Active a) {
        if (a.raf != null) {
            try {
                a.raf.close();
            } catch (IOException ignored) {
                // closing
            }
            a.raf = null;
        }
    }

    /** Keeps the cache under the configured size, oldest files first. */
    private static void trimCache() {
        final File root = new File(Minecraft.getMinecraft().gameDir, "boombox-cache");
        final long limit = BoomboxConfig.client.cacheSizeMb * 1024L * 1024L;
        Thread t = new Thread(() -> {
            List<File> all = new ArrayList<>();
            File[] servers = root.listFiles();
            if (servers == null) return;
            for (File s : servers) {
                File[] fs = s.listFiles();
                if (fs != null) all.addAll(Arrays.asList(fs));
            }
            long size = 0;
            for (File f : all) size += f.length();
            if (size <= limit) return;
            all.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            long cutoff = System.currentTimeMillis() - 60000;
            for (File f : all) {
                if (size <= limit) break;
                if (f.lastModified() > cutoff) continue;
                long len = f.length();
                if (f.delete()) size -= len;
            }
        }, "Boombox-CacheTrim");
        t.setDaemon(true);
        t.start();
    }

    /** Marks a cached file as recently used. */
    public static void touch(File f) {
        if (!f.setLastModified(System.currentTimeMillis())) Boombox.LOG.debug("Boombox: cannot touch {}", f);
    }
}
