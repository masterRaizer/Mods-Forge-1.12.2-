package com.boombox.client.audio;

import com.boombox.Boombox;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * One playing track: a decoder thread fills PCM chunks, the client thread feeds them to an OpenAL
 * streaming source. All OpenAL calls happen on the client thread.
 */
public final class Channel {
    private static final int BUFFERS = 6;
    private static final float CHUNK_SECONDS = 0.25f;

    private static final class Chunk {
        final byte[] data;
        final int frames;
        final float level;

        Chunk(byte[] data, int frames, float level) {
            this.data = data;
            this.frames = frames;
            this.level = level;
        }
    }

    public final String trackId;
    private final BlockingQueue<Chunk> ready = new ArrayBlockingQueue<>(8);
    private final Thread thread;
    private volatile boolean closed;
    private volatile boolean decodeDone;
    private volatile int rate = 44100;
    private volatile int channels = 2;
    private volatile long startFrame;
    private volatile boolean failed;

    private int source;
    private final Deque<Integer> free = new ArrayDeque<>();
    private final Deque<Chunk> queued = new ArrayDeque<>();
    private long playedFrames;
    private boolean paused;
    private boolean finished;
    private float level;
    private ByteBuffer direct;

    public Channel(String trackId, File file, long startMs) {
        this.trackId = trackId;
        thread = new Thread(() -> decode(file, startMs), "Boombox-Decode");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY + 1);
        thread.start();
    }

    private void decode(File file, long startMs) {
        try (OggDecoder dec = new OggDecoder(file)) {
            rate = dec.rate();
            channels = dec.channels();
            long target = startMs * dec.rate() / 1000L;
            dec.seek(target);
            startFrame = target;
            int frameBytes = dec.channels() * 2;
            int chunkFrames = (int) (dec.rate() * CHUNK_SECONDS);
            while (!closed) {
                byte[] buf = new byte[chunkFrames * frameBytes];
                int n = dec.read(buf);
                if (n < 0) break;
                if (n == 0) continue;
                if (n < buf.length) {
                    byte[] cut = new byte[n];
                    System.arraycopy(buf, 0, cut, 0, n);
                    buf = cut;
                }
                Chunk c = new Chunk(buf, n / frameBytes, rms(buf, n));
                while (!closed && !ready.offer(c, 100, TimeUnit.MILLISECONDS)) {
                    // wait for the player to take chunks
                }
            }
        } catch (Exception e) {
            if (!closed) {
                failed = true;
                Boombox.LOG.warn("Boombox: cannot decode {}: {}", file.getName(), e.toString());
            }
        } finally {
            decodeDone = true;
        }
    }

    private static float rms(byte[] b, int n) {
        double sum = 0;
        int count = 0;
        for (int i = 0; i + 1 < n; i += 8) {
            int v = (short) ((b[i] & 0xff) | (b[i + 1] << 8));
            sum += (double) v * v;
            count++;
        }
        return count == 0 ? 0 : (float) Math.min(1.0, Math.sqrt(sum / count) / 12000.0);
    }

    /** Pumps buffers; call every frame on the client thread. */
    public void update(float gain) {
        if (closed || finished) return;
        if (source == 0) {
            if (ready.isEmpty() && !decodeDone) return; // wait for the first chunk
            source = AL10.alGenSources();
            if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                source = 0;
                failed = true;
                return;
            }
            for (int i = 0; i < BUFFERS; i++) free.add(AL10.alGenBuffers());
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSource3f(source, AL10.AL_POSITION, 0, 0, 0);
            AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0);
            AL10.alSourcei(source, AL10.AL_LOOPING, AL10.AL_FALSE);
            playedFrames = startFrame;
        }
        AL10.alSourcef(source, AL10.AL_GAIN, Math.max(0, Math.min(1, gain)));
        int processed = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
        while (processed-- > 0) {
            int b = AL10.alSourceUnqueueBuffers(source);
            Chunk c = queued.pollFirst();
            if (c != null) playedFrames += c.frames;
            free.add(b);
        }
        Chunk c;
        while (!free.isEmpty() && (c = ready.poll()) != null) {
            int b = free.pollFirst();
            if (direct == null || direct.capacity() < c.data.length) direct = BufferUtils.createByteBuffer(c.data.length);
            direct.clear();
            direct.put(c.data).flip();
            AL10.alBufferData(b, channels == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16, direct, rate);
            AL10.alSourceQueueBuffers(source, b);
            queued.addLast(c);
        }
        Chunk head = queued.peekFirst();
        level = head == null ? 0 : head.level;
        int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
        if (!paused && state != AL10.AL_PLAYING && !queued.isEmpty()) AL10.alSourcePlay(source);
        if (queued.isEmpty() && decodeDone && ready.isEmpty()) finished = true;
    }

    public void setPaused(boolean p) {
        if (p == paused) return;
        paused = p;
        if (source != 0) {
            if (p) AL10.alSourcePause(source);
            else AL10.alSourcePlay(source);
        }
    }

    /** Current playback position in ms. */
    public long positionMs() {
        long frames = playedFrames;
        if (source != 0) frames += AL10.alGetSourcei(source, AL11.AL_SAMPLE_OFFSET);
        else frames = startFrame;
        return frames * 1000L / Math.max(1, rate);
    }

    /** True once the first audio is queued, so position is meaningful. */
    public boolean started() {
        return source != 0;
    }

    public boolean failed() {
        return failed;
    }

    public boolean finished() {
        return finished;
    }

    /** Loudness of what is playing now, 0..1, for the visual effects. */
    public float level() {
        return paused ? 0 : level;
    }

    /** Frees OpenAL objects; pass {@code alValid=false} when the sound system was reloaded. */
    public void close(boolean alValid) {
        closed = true;
        thread.interrupt();
        ready.clear();
        if (source != 0 && alValid) {
            AL10.alSourceStop(source);
            int q = AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED);
            while (q-- > 0) free.add(AL10.alSourceUnqueueBuffers(source));
            AL10.alDeleteSources(source);
            for (int b : free) AL10.alDeleteBuffers(b);
        }
        source = 0;
        free.clear();
        queued.clear();
    }
}
