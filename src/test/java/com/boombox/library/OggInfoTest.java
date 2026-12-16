package com.boombox.library;

import com.boombox.TestMedia;
import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;

public class OggInfoTest {
    @Test
    public void readsDurationWithoutDecoding() throws IOException {
        Assume.assumeTrue(TestMedia.haveFfmpeg());
        File dir = Files.createTempDirectory("boombox-ogg").toFile();
        File ogg = new File(dir, "a.ogg");
        TestMedia.tone(ogg, 7.5, 440, "-c:a", "libvorbis");
        assertEquals(7500, OggInfo.durationMs(ogg), 30);
        File opus = new File(dir, "b.ogg");
        TestMedia.tone(opus, 1, 440, "-c:a", "libopus");
        assertEquals("opus in ogg is not vorbis", -1, OggInfo.durationMs(opus));
        File txt = new File(dir, "c.ogg");
        Files.write(txt.toPath(), new byte[100]);
        assertEquals(-1, OggInfo.durationMs(txt));
    }
}
