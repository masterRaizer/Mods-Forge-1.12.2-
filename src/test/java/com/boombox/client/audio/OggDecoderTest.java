package com.boombox.client.audio;

import com.boombox.TestMedia;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class OggDecoderTest {
    private static File twoTones;

    @BeforeClass
    public static void make() throws IOException {
        Assume.assumeTrue(TestMedia.haveFfmpeg());
        File dir = Files.createTempDirectory("boombox-dec").toFile();
        twoTones = new File(dir, "two.ogg");
        // 0-2 s: 440 Hz, 2-4 s: 1760 Hz
        assertEquals(0, TestMedia.run("ffmpeg", "-hide_banner", "-nostdin", "-y", "-v", "error",
                "-f", "lavfi", "-i", "sine=frequency=440:sample_rate=44100:duration=2",
                "-f", "lavfi", "-i", "sine=frequency=1760:sample_rate=44100:duration=2",
                "-filter_complex", "[0:a][1:a]concat=n=2:v=0:a=1,aformat=channel_layouts=stereo",
                "-c:a", "libvorbis", "-q:a", "5", twoTones.getPath()));
    }

    private static long decodeAll(OggDecoder d, StringBuilder freqLog, int analyzeFrames) throws IOException {
        byte[] buf = new byte[8192];
        long frames = 0;
        int crossings = 0;
        int analyzed = 0;
        short prev = 0;
        int n;
        while ((n = d.read(buf)) > 0) {
            int f = n / (d.channels() * 2);
            for (int i = 0; i < f && analyzed < analyzeFrames; i++, analyzed++) {
                short s = (short) ((buf[i * d.channels() * 2] & 0xff) | (buf[i * d.channels() * 2 + 1] << 8));
                if (prev < 0 && s >= 0) crossings++;
                prev = s;
            }
            frames += f;
        }
        if (freqLog != null) freqLog.append(crossings * 44100.0 / Math.max(1, analyzed));
        return frames;
    }

    @Test
    public void decodesWholeFile() throws IOException {
        try (OggDecoder d = new OggDecoder(twoTones)) {
            assertEquals(44100, d.rate());
            assertEquals(2, d.channels());
            StringBuilder f = new StringBuilder();
            long frames = decodeAll(d, f, 44100);
            assertEquals(4 * 44100, frames, 2048);
            assertEquals("first second is 440 Hz", 440, Double.parseDouble(f.toString()), 15);
        }
    }

    @Test
    public void seeksToExactPosition() throws IOException {
        try (OggDecoder d = new OggDecoder(twoTones)) {
            d.seek(3 * 44100);
            assertTrue(d.position() <= 3 * 44100);
            StringBuilder f = new StringBuilder();
            long frames = decodeAll(d, f, 22050);
            assertEquals("one second left after seeking to 3 s", 44100, frames, 2048);
            assertEquals("after 2 s the tone is 1760 Hz", 1760, Double.parseDouble(f.toString()), 40);
        }
    }

    @Test
    public void seekNearStartAndPastEnd() throws IOException {
        try (OggDecoder d = new OggDecoder(twoTones)) {
            d.seek(1000);
            long frames = decodeAll(d, null, 0);
            assertEquals(4 * 44100 - 1000, frames, 2048);
        }
        try (OggDecoder d = new OggDecoder(twoTones)) {
            d.seek(10 * 44100);
            assertEquals(-1, d.read(new byte[4096]));
        }
    }
}
