package com.boombox;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Creates test audio files with the system ffmpeg. */
public final class TestMedia {
    private TestMedia() {}

    public static boolean haveFfmpeg() {
        try {
            return run("ffmpeg", "-version") == 0;
        } catch (IOException e) {
            return false;
        }
    }

    public static int run(String... cmd) throws IOException {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(
                new File(System.getProperty("java.io.tmpdir"), "boombox-test-ffmpeg.log"))).start();
        try {
            if (!p.waitFor(120, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return -1;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return -1;
        }
        return p.exitValue();
    }

    /** A sine tone of {@code seconds}, frequency {@code hz}, written with the given extra ffmpeg args. */
    public static void tone(File out, double seconds, int hz, String... extra) throws IOException {
        out.getParentFile().mkdirs();
        List<String> cmd = new ArrayList<>(Arrays.asList("ffmpeg", "-hide_banner", "-nostdin", "-y", "-v", "error", "-f", "lavfi",
                "-i", "sine=frequency=" + hz + ":sample_rate=44100:duration=" + seconds));
        cmd.addAll(Arrays.asList(extra));
        cmd.add(out.getAbsolutePath());
        if (run(cmd.toArray(new String[0])) != 0) throw new IOException("ffmpeg failed for " + out);
    }

    public static void image(File out, String color) throws IOException {
        out.getParentFile().mkdirs();
        if (run("ffmpeg", "-hide_banner", "-nostdin", "-y", "-v", "error", "-f", "lavfi", "-i",
                "color=c=" + color + ":s=300x200", "-frames:v", "1", out.getAbsolutePath()) != 0) {
            throw new IOException("ffmpeg image failed");
        }
    }
}
