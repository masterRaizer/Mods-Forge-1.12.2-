package com.boombox.library;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Reads the length of an Ogg Vorbis file without decoding it (used on the server, which has no Vorbis codec). */
public final class OggInfo {
    private OggInfo() {}

    /** @return duration in milliseconds, or -1 if the file is not Ogg Vorbis. */
    public static long durationMs(File f) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            long len = raf.length();
            if (len < 58) return -1;
            byte[] head = new byte[64];
            raf.readFully(head, 0, 64);
            if (head[0] != 'O' || head[1] != 'g' || head[2] != 'g' || head[3] != 'S') return -1;
            int segs = head[26] & 0xff;
            int p = 27 + segs; // first packet starts after the segment table
            if (p + 16 > head.length) {
                head = new byte[p + 16];
                raf.seek(0);
                raf.readFully(head);
            }
            if (head[p] != 1 || head[p + 1] != 'v' || head[p + 2] != 'o') return -1;
            long rate = (head[p + 12] & 0xffL) | (head[p + 13] & 0xffL) << 8 | (head[p + 14] & 0xffL) << 16
                    | (head[p + 15] & 0xffL) << 24;
            if (rate <= 0) return -1;
            // Last page: scan backwards for "OggS" in the tail.
            int tail = (int) Math.min(len, 65536 + 27);
            byte[] buf = new byte[tail];
            raf.seek(len - tail);
            raf.readFully(buf);
            for (int i = tail - 27; i >= 0; i--) {
                if (buf[i] == 'O' && buf[i + 1] == 'g' && buf[i + 2] == 'g' && buf[i + 3] == 'S') {
                    long g = 0;
                    for (int k = 7; k >= 0; k--) g = (g << 8) | (buf[i + 6 + k] & 0xffL);
                    if (g > 0) return g * 1000L / rate;
                }
            }
            return -1;
        }
    }
}
