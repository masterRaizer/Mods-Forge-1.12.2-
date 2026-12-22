package com.boombox.client.audio;

import com.boombox.client.ClientState;
import com.boombox.client.Downloads;
import com.boombox.library.Track;
import com.boombox.state.BoomboxData;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALCcontext;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Decides which boomboxes are heard, keeps each in sync with the server and sets its loudness. */
public final class AudioEngine {
    private static final int MAX_CHANNELS = 8;
    private static final long DRIFT_MS = 700;
    private static final long GRACE_MS = 2500;

    private static final class Slot {
        Channel channel;
        String trackId;
        long createdAt;
        float gain;
    }

    private static final Map<UUID, Slot> slots = new HashMap<>();
    private static ALCcontext context;
    /** Loudness per boombox for effects: 0..1. */
    private static final Map<UUID, Float> levels = new HashMap<>();

    private AudioEngine() {}

    /** Where a boombox is in the client world, or null when it is not there. */
    public static Vec3d where(BoomboxData d) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || d.dim != mc.world.provider.getDimension()) return null;
        if (d.locType == BoomboxData.LOC_BLOCK) {
            return new Vec3d(d.pos.getX() + 0.5, d.pos.getY() + 0.4, d.pos.getZ() + 0.5);
        }
        if (d.locType == BoomboxData.LOC_PLAYER) {
            Entity e = d.holder != null && mc.player != null && d.holder.equals(mc.player.getUniqueID())
                    ? mc.player : mc.world.getEntityByID(d.holderEntity);
            if (e == null) return null;
            return new Vec3d(e.posX, e.posY + e.height * 0.5, e.posZ);
        }
        return null;
    }

    /** Distance from the listener to the boombox, or -1 when it is not in this world. */
    public static double distance(BoomboxData d) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity view = mc.getRenderViewEntity();
        Vec3d p = where(d);
        if (p == null || view == null) return -1;
        Vec3d eye = view.getPositionEyes(1f);
        if (d.locType == BoomboxData.LOC_PLAYER && mc.player != null && d.holder != null
                && d.holder.equals(mc.player.getUniqueID()) && view == mc.player) return 0;
        return eye.distanceTo(p);
    }

    /** Dev autotest only: behave as a non-owner listener. */
    public static boolean devListenAsGuest;

    /** The owner hears their boombox anywhere (any distance or dimension); everyone else only within the radius. */
    public static boolean hearsEverywhere(BoomboxData d) {
        if (devListenAsGuest) return false;
        Minecraft mc = Minecraft.getMinecraft();
        return mc.player != null && d.owner != null && d.owner.equals(mc.player.getUniqueID());
    }

    public static float attenuation(double dist, int radius) {
        if (dist < 0) return 0;
        if (dist <= 2) return 1;
        double x = (dist - 2) / Math.max(1, radius - 2);
        if (x >= 1) return 0;
        return (float) Math.pow(1 - x, 1.6);
    }

    public static float level(UUID box) {
        Float f = levels.get(box);
        return f == null ? 0 : f;
    }

    /** Called every frame on the client thread. */
    public static void update() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!AL.isCreated()) {
            dropAll(false);
            context = null;
            return;
        }
        ALCcontext ctx = AL.getContext();
        if (ctx != context) {
            // sound system was (re)started: old sources are gone
            dropAll(false);
            context = ctx;
        }
        if (mc.world == null || mc.player == null) {
            dropAll(true);
            return;
        }
        float records = mc.gameSettings.getSoundLevel(SoundCategory.RECORDS);
        long now = ClientState.serverNow();

        List<BoomboxData> audible = new ArrayList<>();
        Map<UUID, Double> dist = new HashMap<>();
        for (BoomboxData d : ClientState.boxes.values()) {
            if (!d.playing || d.currentTrack() == null) continue;
            double dd = distance(d);
            if (hearsEverywhere(d)) dd = 0; // the owner hears their own boombox at any distance
            else if (dd < 0 || dd > d.radius + 2) continue;
            dist.put(d.id, dd);
            audible.add(d);
        }
        audible.sort(Comparator.comparingDouble(d -> dist.get(d.id)));
        if (audible.size() > MAX_CHANNELS) audible = audible.subList(0, MAX_CHANNELS);

        java.util.Set<UUID> keep = new java.util.HashSet<>();
        for (BoomboxData d : audible) {
            keep.add(d.id);
            Track t = ClientState.track(d.currentTrack());
            Slot s = slots.computeIfAbsent(d.id, k -> new Slot());
            long want = d.position(now);
            if (t == null || want >= t.durationMs) {
                closeSlot(s, true);
                continue;
            }
            if (s.channel != null && (!s.channel.trackId.equals(t.id) || s.channel.failed() || s.channel.finished())) {
                closeSlot(s, true);
            }
            if (s.channel == null) {
                File f = Downloads.track(t);
                if (f == null) continue; // downloading
                Downloads.touch(f);
                s.channel = new Channel(t.id, f, want);
                s.trackId = t.id;
                s.createdAt = System.currentTimeMillis();
            } else if (s.channel.started() && System.currentTimeMillis() - s.createdAt > GRACE_MS) {
                long drift = s.channel.positionMs() - want;
                if (Math.abs(drift) > DRIFT_MS) {
                    closeSlot(s, true);
                    File f = Downloads.track(t);
                    if (f != null) {
                        s.channel = new Channel(t.id, f, want);
                        s.trackId = t.id;
                        s.createdAt = System.currentTimeMillis();
                    }
                }
            }
            float target = records * d.volume / 100f * attenuation(dist.get(d.id), d.radius);
            s.gain += (target - s.gain) * 0.25f; // smooth volume changes while walking
            if (s.channel != null) {
                s.channel.update(s.gain);
                levels.put(d.id, s.channel.level() * Math.min(1f, d.volume / 60f));
            }
            prefetchNext(d);
        }
        for (Iterator<Map.Entry<UUID, Slot>> it = slots.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Slot> e = it.next();
            if (!keep.contains(e.getKey())) {
                closeSlot(e.getValue(), true);
                levels.remove(e.getKey());
                it.remove();
            }
        }
    }

    private static void prefetchNext(BoomboxData d) {
        if (d.queue.isEmpty()) return;
        int n = d.index + 1;
        if (n >= d.queue.size()) n = d.repeat == BoomboxData.REPEAT_ALL ? 0 : -1;
        if (n < 0) return;
        Track t = ClientState.track(d.queue.get(n));
        if (t != null && !Downloads.has(t)) Downloads.want(t);
    }

    /** Current smoothed gain for a box (0 when not playing here). */
    public static float gain(UUID box) {
        Slot s = slots.get(box);
        return s == null || s.channel == null ? 0 : s.gain;
    }

    /** Position the client actually plays for a box, or -1 when it is not playing here. */
    public static long playedMs(UUID box) {
        Slot s = slots.get(box);
        return s == null || s.channel == null || !s.channel.started() ? -1 : s.channel.positionMs();
    }

    private static void closeSlot(Slot s, boolean alValid) {
        if (s.channel != null) s.channel.close(alValid && AL.isCreated());
        s.channel = null;
        s.trackId = null;
    }

    public static void dropAll(boolean alValid) {
        for (Slot s : slots.values()) closeSlot(s, alValid);
        slots.clear();
        levels.clear();
    }
}
