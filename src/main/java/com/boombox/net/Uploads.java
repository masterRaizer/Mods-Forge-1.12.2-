package com.boombox.net;

import com.boombox.Boombox;
import com.boombox.common.BoomboxConfig;
import com.boombox.library.MusicLibrary;
import com.boombox.library.Track;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Streams library files to players in chunks, a fixed budget per player per tick. */
public final class Uploads {
    private static final int CHUNK = 30000;
    private static final int MAX_QUEUED = 64;
    private static final Map<UUID, Deque<Upload>> QUEUES = new HashMap<>();

    private Uploads() {}

    private static final class Upload {
        final byte kind;
        final String id;
        final String rev;
        final File file;
        RandomAccessFile raf;
        int offset;
        int total;

        Upload(byte kind, String id, String rev, File file) {
            this.kind = kind;
            this.id = id;
            this.rev = rev;
            this.file = file;
        }

        void close() {
            if (raf != null) {
                try {
                    raf.close();
                } catch (IOException ignored) {
                    // closing
                }
                raf = null;
            }
        }
    }

    public static void request(EntityPlayerMP p, byte kind, String id, int from) {
        MusicLibrary lib = MusicLibrary.get();
        Track t = lib == null ? null : lib.track(id);
        File f = t == null ? null : kind == MsgData.COVER ? lib.coverFile(id) : lib.audioFile(id);
        if (t == null || f == null || !f.isFile() || f.length() > Integer.MAX_VALUE) {
            Net.CHANNEL.sendTo(new MsgData(MsgData.MISSING, id, kind == MsgData.COVER ? "c" : "t", 0, 0, new byte[0]), p);
            return;
        }
        Deque<Upload> q = QUEUES.computeIfAbsent(p.getUniqueID(), k -> new ArrayDeque<>());
        for (Upload u : q) if (u.kind == kind && u.id.equals(id)) return;
        if (q.size() >= MAX_QUEUED) return;
        Upload u = new Upload(kind, id, t.rev, f);
        u.offset = Math.max(0, from);
        // covers jump the line: they are small and the menu waits for them
        if (kind == MsgData.COVER) q.addFirst(u);
        else q.addLast(u);
    }

    /** Drops queued uploads of a track the player no longer needs. */
    public static void cancel(EntityPlayerMP p, String id) {
        Deque<Upload> q = QUEUES.get(p.getUniqueID());
        if (q == null) return;
        for (Iterator<Upload> it = q.iterator(); it.hasNext(); ) {
            Upload u = it.next();
            if (u.kind == MsgData.TRACK && u.id.equals(id)) {
                u.close();
                it.remove();
            }
        }
    }

    public static void forget(UUID player) {
        Deque<Upload> q = QUEUES.remove(player);
        if (q != null) for (Upload u : q) u.close();
    }

    public static void tick(MinecraftServer server) {
        if (QUEUES.isEmpty()) return;
        int budgetPerPlayer = BoomboxConfig.server.uploadKbPerTick * 1024;
        for (Iterator<Map.Entry<UUID, Deque<Upload>>> it = QUEUES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Deque<Upload>> e = it.next();
            EntityPlayerMP p = server.getPlayerList().getPlayerByUUID(e.getKey());
            Deque<Upload> q = e.getValue();
            if (p == null) {
                for (Upload u : q) u.close();
                it.remove();
                continue;
            }
            int budget = budgetPerPlayer;
            while (budget > 0 && !q.isEmpty()) {
                Upload u = q.peekFirst();
                try {
                    if (u.raf == null) {
                        u.raf = new RandomAccessFile(u.file, "r");
                        u.total = (int) u.raf.length();
                        if (u.offset > u.total) u.offset = 0;
                    }
                    int n = Math.min(CHUNK, u.total - u.offset);
                    byte[] b = new byte[Math.max(0, n)];
                    u.raf.seek(u.offset);
                    u.raf.readFully(b);
                    Net.CHANNEL.sendTo(new MsgData(u.kind, u.id, u.rev, u.offset, u.total, b), p);
                    u.offset += n;
                    budget -= Math.max(n, 1024);
                    if (u.offset >= u.total) {
                        u.close();
                        q.pollFirst();
                    }
                } catch (IOException ex) {
                    Boombox.LOG.warn("Boombox: upload of {} failed: {}", u.file, ex.toString());
                    u.close();
                    q.pollFirst();
                    Net.CHANNEL.sendTo(new MsgData(MsgData.MISSING, u.id, u.kind == MsgData.COVER ? "c" : "t", 0, 0,
                            new byte[0]), p);
                }
            }
            if (q.isEmpty()) it.remove();
        }
    }
}
