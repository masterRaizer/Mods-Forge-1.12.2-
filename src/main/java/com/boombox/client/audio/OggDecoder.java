package com.boombox.client.audio;

import com.jcraft.jogg.Packet;
import com.jcraft.jogg.Page;
import com.jcraft.jogg.StreamState;
import com.jcraft.jogg.SyncState;
import com.jcraft.jorbis.Block;
import com.jcraft.jorbis.Comment;
import com.jcraft.jorbis.DspState;
import com.jcraft.jorbis.Info;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Streaming Ogg Vorbis decoder (JOrbis) producing interleaved 16-bit PCM, at most 2 channels.
 * Seeking skips whole pages by granule position and then drops samples up to the exact target.
 */
public final class OggDecoder implements Closeable {
    private static final int READ = 8192;

    private final InputStream in;
    private final SyncState oy = new SyncState();
    private final StreamState os = new StreamState();
    private final Page og = new Page();
    private final Packet op = new Packet();
    private final Info vi = new Info();
    private final Comment vc = new Comment();
    private final DspState vd = new DspState();
    private final Block vb = new Block(vd);
    private final float[][][] pcmRef = new float[1][][];
    private int[] index;
    private boolean eos;
    private int serial;

    /** Sample frame of the next frame returned by {@link #read}. */
    private long position;
    /** Frames still to drop after a seek. */
    private long dropUntil;
    /** A page read while seeking that has not been fed yet. */
    private boolean pendingPage;
    /** The page with the end-of-stream flag was fed. */
    private boolean lastPage;

    public OggDecoder(File file) throws IOException {
        this.in = new BufferedInputStream(new FileInputStream(file), 1 << 16);
        oy.init();
        readHeaders();
    }

    public int rate() {
        return vi.rate;
    }

    public int inChannels() {
        return vi.channels;
    }

    /** Channels of the produced PCM (1 or 2). */
    public int channels() {
        return Math.min(2, vi.channels);
    }

    public long position() {
        return position;
    }

    private boolean nextPage() throws IOException {
        while (true) {
            int r = oy.pageout(og);
            if (r == 1) return true;
            if (r == -1) continue; // lost sync, keep going
            int idx = oy.buffer(READ);
            int n = in.read(oy.data, idx, READ);
            if (n <= 0) return false;
            oy.wrote(n);
        }
    }

    private void readHeaders() throws IOException {
        if (!nextPage()) throw new IOException("not an Ogg stream");
        serial = og.serialno();
        os.init(serial);
        os.reset();
        vi.init();
        vc.init();
        if (os.pagein(og) < 0) throw new IOException("bad first page");
        if (os.packetout(op) != 1) throw new IOException("no header packet");
        if (vi.synthesis_headerin(vc, op) < 0) throw new IOException("not Vorbis");
        int headers = 1;
        while (headers < 3) {
            int r = os.packetout(op);
            if (r == 1) {
                if (vi.synthesis_headerin(vc, op) < 0) throw new IOException("bad Vorbis header");
                headers++;
                continue;
            }
            if (r == -1) throw new IOException("corrupt header");
            if (!nextPage()) throw new IOException("truncated header");
            if (og.serialno() == serial) os.pagein(og);
        }
        vd.synthesis_init(vi);
        vb.init(vd);
        index = new int[vi.channels];
    }

    /** Skips forward to {@code frame}. Must be called before the first {@link #read}. */
    public void seek(long frame) throws IOException {
        if (frame <= 0) return;
        long lastBelow = 0;
        while (true) {
            if (!nextPage()) {
                eos = true;
                position = frame;
                return;
            }
            if (og.serialno() != serial) continue;
            long g = og.granulepos();
            if (g >= 0 && g < frame) {
                lastBelow = g;
                continue;
            }
            break;
        }
        pendingPage = true;
        position = lastBelow;
        dropUntil = frame;
    }

    /**
     * Fills {@code out} with interleaved little-endian 16-bit samples.
     *
     * @return number of bytes written, or -1 at the end of the stream
     */
    public int read(byte[] out) throws IOException {
        int frameBytes = channels() * 2;
        int max = out.length / frameBytes;
        int frames = 0;
        while (frames < max) {
            int got = drainPcm(out, frames, max - frames);
            if (got > 0) {
                frames += got;
                continue;
            }
            if (eos) break;
            int r = os.packetout(op);
            if (r == 1) {
                if (vb.synthesis(op) == 0) vd.synthesis_blockin(vb);
                continue;
            }
            if (r == -1) continue; // hole in the data (after a seek): skip the packet
            if (pendingPage) {
                pendingPage = false;
                os.pagein(og);
                if (og.eos() != 0) lastPage = true;
                continue;
            }
            if (lastPage || !nextPage()) {
                eos = true;
                continue;
            }
            if (og.serialno() != serial) {
                eos = true; // chained stream: stop at the first one
                continue;
            }
            os.pagein(og);
            if (og.eos() != 0) lastPage = true;
        }
        return frames == 0 && eos ? -1 : frames * frameBytes;
    }

    private int drainPcm(byte[] out, int frameOffset, int maxFrames) {
        int written = 0;
        int samples;
        int ch = channels();
        while (written < maxFrames && (samples = vd.synthesis_pcmout(pcmRef, index)) > 0) {
            float[][] pcm = pcmRef[0];
            int skip = 0;
            if (position < dropUntil) {
                skip = (int) Math.min(samples, dropUntil - position);
            }
            int take = Math.min(samples - skip, maxFrames - written);
            int base = (frameOffset + written) * ch * 2;
            for (int i = 0; i < take; i++) {
                for (int c = 0; c < ch; c++) {
                    int v = (int) (pcm[c][index[c] + skip + i] * 32767f);
                    if (v > 32767) v = 32767;
                    if (v < -32768) v = -32768;
                    int p = base + (i * ch + c) * 2;
                    out[p] = (byte) v;
                    out[p + 1] = (byte) (v >> 8);
                }
            }
            written += take;
            position += skip + take;
            vd.synthesis_read(skip + take);
            if (skip + take < samples) break;
        }
        return written;
    }

    @Override
    public void close() throws IOException {
        in.close();
        oy.clear();
    }
}
