package com.boombox.library;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Thin wrapper over the ffmpeg / ffprobe command line tools. */
public final class Ffmpeg {
    public final String ffmpeg;
    /** May be null: metadata is then read from ffmpeg's own output. */
    public final String ffprobe;

    private Ffmpeg(String ffmpeg, String ffprobe) {
        this.ffmpeg = ffmpeg;
        this.ffprobe = ffprobe;
    }

    /** Finds ffmpeg: configured path, then {@code <base>/boombox/ffmpeg/}, then PATH. Null when none works. */
    public static Ffmpeg locate(String configured, File base) {
        boolean win = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String exe = win ? "ffmpeg.exe" : "ffmpeg";
        List<String> candidates = new ArrayList<>();
        if (configured != null && !configured.trim().isEmpty()) {
            File c = new File(configured.trim());
            if (!c.isAbsolute()) c = new File(base, configured.trim());
            candidates.add(c.isDirectory() ? new File(c, exe).getPath() : c.getPath());
        }
        candidates.add(new File(base, "boombox/ffmpeg/" + exe).getPath());
        candidates.add(new File(base, "boombox/ffmpeg/bin/" + exe).getPath());
        candidates.add("ffmpeg");
        for (String c : candidates) {
            if (!c.equals("ffmpeg") && !new File(c).isFile()) continue;
            if (works(c)) {
                String probe = probeFor(c, win);
                return new Ffmpeg(c, probe != null && works(probe) ? probe : null);
            }
        }
        return null;
    }

    private static String probeFor(String ffmpegPath, boolean win) {
        if (ffmpegPath.equals("ffmpeg")) return "ffprobe";
        File f = new File(ffmpegPath);
        File p = new File(f.getParentFile(), win ? "ffprobe.exe" : "ffprobe");
        return p.isFile() ? p.getPath() : null;
    }

    private static boolean works(String exe) {
        try {
            Result r = run(Arrays.asList(exe, "-version"), 20);
            return r.exit == 0 && r.out.toLowerCase(Locale.ROOT).contains("version");
        } catch (IOException e) {
            return false;
        }
    }

    /** Metadata of a media file. {@code hasAudio=false} when the file has no audio stream. */
    public static final class Meta {
        public boolean hasAudio;
        public boolean hasPicture;
        public String title = "";
        public String artist = "";
        public String album = "";
        public String track = "";
    }

    public Meta probe(File in) throws IOException {
        Meta m = new Meta();
        if (ffprobe != null) {
            Result r = run(Arrays.asList(ffprobe, "-v", "quiet", "-print_format", "json", "-show_format",
                    "-show_streams", in.getAbsolutePath()), 60);
            if (r.exit != 0) return m;
            JsonObject root;
            try {
                root = new JsonParser().parse(r.out).getAsJsonObject();
            } catch (RuntimeException e) {
                return m;
            }
            // container tags first; then audio stream tags (Ogg/Opus keep them there).
            // Picture streams are skipped: an embedded cover often has its own title such as "Album cover".
            if (root.has("format") && root.getAsJsonObject("format").has("tags")) {
                applyTags(m, root.getAsJsonObject("format").getAsJsonObject("tags"));
            }
            if (root.has("streams")) {
                for (JsonElement s : root.getAsJsonArray("streams")) {
                    JsonObject so = s.getAsJsonObject();
                    String type = str(so, "codec_type");
                    if ("audio".equals(type)) m.hasAudio = true;
                    if ("video".equals(type)) m.hasPicture = true;
                    if ("audio".equals(type) && so.has("tags")) applyTags(m, so.getAsJsonObject("tags"));
                }
            }
            return m;
        }
        // No ffprobe: read "Metadata:" lines and stream lines from ffmpeg's banner.
        Result r = run(Arrays.asList(ffmpeg, "-hide_banner", "-nostdin", "-i", in.getAbsolutePath()), 60);
        boolean skipSection = false;
        for (String line : r.out.split("\r?\n")) {
            String t = line.trim();
            if (t.startsWith("Stream #")) {
                // metadata under a picture stream belongs to the cover, not to the track
                skipSection = !t.contains("Audio:");
                if (t.contains("Audio:")) m.hasAudio = true;
                if (t.contains("Video:")) m.hasPicture = true;
                continue;
            }
            int c = t.indexOf(':');
            if (c <= 0 || skipSection) continue;
            String key = t.substring(0, c).trim().toLowerCase(Locale.ROOT);
            String val = t.substring(c + 1).trim();
            if (key.equals("title") && m.title.isEmpty()) m.title = val;
            else if (key.equals("artist") && m.artist.isEmpty()) m.artist = val;
            else if (key.equals("album_artist") && m.artist.isEmpty()) m.artist = val;
            else if (key.equals("album") && m.album.isEmpty()) m.album = val;
            else if (key.equals("track") && m.track.isEmpty()) m.track = val;
        }
        return m;
    }

    private static void applyTags(Meta m, JsonObject tags) {
        for (Map.Entry<String, JsonElement> e : tags.entrySet()) {
            String k = e.getKey().toLowerCase(Locale.ROOT);
            String v = e.getValue().isJsonPrimitive() ? e.getValue().getAsString().trim() : "";
            if (v.isEmpty()) continue;
            if (k.equals("title") && m.title.isEmpty()) m.title = v;
            else if (k.equals("artist") && m.artist.isEmpty()) m.artist = v;
            else if ((k.equals("album_artist") || k.equals("albumartist")) && m.artist.isEmpty()) m.artist = v;
            else if (k.equals("album") && m.album.isEmpty()) m.album = v;
            else if ((k.equals("track") || k.equals("tracknumber")) && m.track.isEmpty()) m.track = v;
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
    }

    /** Converts the first audio stream to Ogg Vorbis stereo 44.1 kHz. */
    public boolean toOgg(File in, File out, int quality) throws IOException {
        File tmp = new File(out.getPath() + ".part");
        Result r = run(Arrays.asList(ffmpeg, "-hide_banner", "-nostdin", "-y", "-v", "error", "-i", in.getAbsolutePath(),
                "-map", "0:a:0", "-vn", "-sn", "-dn", "-map_metadata", "-1", "-c:a", "libvorbis",
                "-q:a", Integer.toString(quality), "-ar", "44100", "-ac", "2", "-f", "ogg", tmp.getAbsolutePath()), 1800);
        if (r.exit != 0 || !tmp.isFile() || tmp.length() == 0) {
            tmp.delete();
            return false;
        }
        if (out.exists() && !out.delete()) return false;
        return tmp.renameTo(out);
    }

    /** Extracts the embedded cover picture as a 128x128 JPEG. */
    public boolean cover(File in, File out) throws IOException {
        File tmp = new File(out.getPath() + ".part.jpg");
        Result r = run(Arrays.asList(ffmpeg, "-hide_banner", "-nostdin", "-y", "-v", "error", "-i", in.getAbsolutePath(),
                "-an", "-map", "0:v:0", "-frames:v", "1",
                "-vf", "scale=128:128:force_original_aspect_ratio=increase,crop=128:128",
                "-q:v", "3", tmp.getAbsolutePath()), 120);
        if (r.exit != 0 || !tmp.isFile() || tmp.length() == 0) {
            tmp.delete();
            return false;
        }
        if (out.exists() && !out.delete()) return false;
        return tmp.renameTo(out);
    }

    static final class Result {
        final int exit;
        final String out;

        Result(int exit, String out) {
            this.exit = exit;
            this.out = out;
        }
    }

    static Result run(List<String> cmd, int timeoutSec) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        Thread reader = new Thread(() -> {
            try (InputStream is = p.getInputStream()) {
                byte[] b = new byte[8192];
                int n;
                while ((n = is.read(b)) > 0) {
                    synchronized (bo) {
                        if (bo.size() < 4 << 20) bo.write(b, 0, n);
                    }
                }
            } catch (IOException ignored) {
                // process ended
            }
        }, "Boombox-ffmpeg-out");
        reader.setDaemon(true);
        reader.start();
        try {
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return new Result(-1, "timeout");
            }
            reader.join(5000);
        } catch (InterruptedException e) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            return new Result(-1, "interrupted");
        }
        synchronized (bo) {
            return new Result(p.exitValue(), new String(bo.toByteArray(), StandardCharsets.UTF_8));
        }
    }
}
