package com.boombox.library;

import com.boombox.Boombox;
import com.boombox.common.BoomboxConfig;
import com.boombox.net.Net;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.server.MinecraftServer;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Server-side music library: scans the music folder, converts files to Ogg Vorbis with ffmpeg,
 * reads tags and covers, and keeps the result in an index so a rescan only touches changed files.
 */
public final class MusicLibrary {
    private static final Set<String> NOT_AUDIO = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "gif", "bmp", "webp", "txt", "nfo", "cue", "log", "m3u", "m3u8", "pls", "db",
            "ini", "lrc", "pdf", "json", "xml", "md", "url", "sfv", "md5", "zip", "rar", "7z", "exe", "dll", "part"));
    private static final String[] COVER_NAMES = {"cover", "folder", "front", "album", "albumart"};
    private static final String[] COVER_EXT = {"jpg", "jpeg", "png"};

    private static volatile MusicLibrary instance;

    private final File base;
    /** Runs a task on the server thread. */
    private final java.util.function.Consumer<Runnable> mainThread;
    private volatile List<Track> tracks = Collections.emptyList();
    private volatile Map<String, Track> byId = Collections.emptyMap();
    /** id -> file that is streamed to clients. */
    private volatile Map<String, File> audioFiles = Collections.emptyMap();
    private volatile int version;
    private volatile boolean scanning;
    private final AtomicInteger done = new AtomicInteger();
    private volatile int total;
    private volatile String lastResult = "";
    /** good, skipped, new, seconds of the last finished scan; null before the first one. */
    private volatile int[] lastCounts;
    private volatile boolean hasFfmpeg;
    private Thread scanThread;

    MusicLibrary(File base, java.util.function.Consumer<Runnable> mainThread) {
        this.base = base;
        this.mainThread = mainThread;
    }

    public static void start(MinecraftServer server) {
        File d = server.getDataDirectory();
        instance = new MusicLibrary(d == null ? new File(".") : d, task -> server.addScheduledTask(task));
        instance.loadIndexOnly();
        instance.rescan();
    }

    public static void stop() {
        MusicLibrary l = instance;
        if (l != null && l.scanThread != null) l.scanThread.interrupt();
        instance = null;
    }

    public static MusicLibrary get() {
        return instance;
    }

    public List<Track> tracks() {
        return tracks;
    }

    public Track track(String id) {
        return byId.get(id);
    }

    public int version() {
        return version;
    }

    public boolean scanning() {
        return scanning;
    }

    public int progressDone() {
        return done.get();
    }

    public int progressTotal() {
        return total;
    }

    public int[] lastCounts() {
        return lastCounts;
    }

    public String lastResult() {
        return lastResult;
    }

    public boolean hasFfmpeg() {
        return hasFfmpeg;
    }

    public File audioFile(String id) {
        return audioFiles.get(id);
    }

    public File coverFile(String id) {
        File f = new File(cacheDir(), id + ".jpg");
        return f.isFile() ? f : null;
    }

    public File musicDir() {
        return resolve(BoomboxConfig.server.musicFolder);
    }

    private File cacheDir() {
        return resolve(BoomboxConfig.server.cacheFolder);
    }

    private File resolve(String p) {
        File f = new File(p);
        return f.isAbsolute() ? f : new File(base, p);
    }

    // ------------------------------------------------------------------ index

    static final class Entry {
        String id;
        String rev;
        String folder;
        String title;
        String artist;
        String album;
        String trackNo;
        long durationMs;
        long size;
        boolean cover;
        boolean bad;
        /** True when the original .ogg is streamed directly (no converted copy). */
        boolean direct;
        /** Tag reader version that produced title/artist/album; older entries are re-read without reconverting. */
        int metaVersion;
    }

    /** 2: tags of embedded cover pictures are no longer taken as the track title. */
    static final int META_VERSION = 2;

    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private Map<String, Entry> readIndex() {
        File f = new File(cacheDir(), "index.json");
        if (!f.isFile()) return new HashMap<>();
        try (Reader r = Files.newBufferedReader(f.toPath(), StandardCharsets.UTF_8)) {
            Map<String, Entry> m = gson.fromJson(r, new TypeToken<LinkedHashMap<String, Entry>>() {}.getType());
            return m == null ? new HashMap<>() : m;
        } catch (IOException | RuntimeException e) {
            Boombox.LOG.warn("Boombox: cannot read library index, rebuilding: {}", e.toString());
            return new HashMap<>();
        }
    }

    private void writeIndex(Map<String, Entry> m) {
        File f = new File(cacheDir(), "index.json");
        File tmp = new File(cacheDir(), "index.json.tmp");
        try (Writer w = Files.newBufferedWriter(tmp.toPath(), StandardCharsets.UTF_8)) {
            gson.toJson(m, w);
        } catch (IOException e) {
            Boombox.LOG.warn("Boombox: cannot write library index: {}", e.toString());
            return;
        }
        if (f.exists()) f.delete();
        if (!tmp.renameTo(f)) Boombox.LOG.warn("Boombox: cannot replace library index");
    }

    /** Publishes what the previous run indexed, so players have a list while the scan runs. */
    void loadIndexOnly() {
        File music = musicDir();
        Map<String, Entry> idx = readIndex();
        Map<String, Entry> ok = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> e : idx.entrySet()) {
            Entry en = e.getValue();
            if (en.bad) continue;
            File src = new File(music, e.getKey());
            File audio = en.direct ? src : new File(cacheDir(), en.id + ".ogg");
            if (src.isFile() && audio.isFile()) ok.put(e.getKey(), en);
        }
        publish(ok);
    }

    // ------------------------------------------------------------------ scan

    /** Starts a rescan in the background. Returns false when one is already running. */
    public synchronized boolean rescan() {
        if (scanning) return false;
        scanning = true;
        done.set(0);
        total = 0;
        scanThread = new Thread(this::scan, "Boombox-Scan");
        scanThread.setDaemon(true);
        scanThread.setPriority(Thread.MIN_PRIORITY);
        scanThread.start();
        return true;
    }

    /** Runs a full scan on the calling thread (tests). */
    void scanNow() {
        scanning = true;
        scan();
    }

    private void scan() {
        long t0 = System.currentTimeMillis();
        ExecutorService pool = null;
        try {
            File music = musicDir();
            File cache = cacheDir();
            if (!music.isDirectory() && !music.mkdirs()) {
                lastResult = "cannot create " + music;
                return;
            }
            writeReadme(music);
            if (!cache.isDirectory() && !cache.mkdirs()) {
                lastResult = "cannot create " + cache;
                return;
            }
            Ffmpeg ff = Ffmpeg.locate(BoomboxConfig.server.ffmpegPath, base);
            hasFfmpeg = ff != null;
            if (ff == null) Boombox.LOG.warn("Boombox: ffmpeg not found, only .ogg (Vorbis) files will be used");
            else Boombox.LOG.info("Boombox: using {} (ffprobe: {})", ff.ffmpeg, ff.ffprobe);

            List<String> files = new ArrayList<>();
            walk(music, "", files);
            total = files.size();
            Map<String, Entry> old = readIndex();
            Map<String, Entry> result = Collections.synchronizedMap(new LinkedHashMap<>());
            int threads = Math.max(1, BoomboxConfig.server.convertThreads);
            pool = Executors.newFixedThreadPool(threads, r -> {
                Thread t = new Thread(r, "Boombox-Convert");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });
            List<Future<?>> jobs = new ArrayList<>();
            final Ffmpeg ffF = ff;
            for (String rel : files) {
                jobs.add(pool.submit(() -> {
                    try {
                        Entry e = process(ffF, music, cache, rel, old.get(rel));
                        if (e != null) result.put(rel, e);
                    } catch (IOException | RuntimeException ex) {
                        Boombox.LOG.warn("Boombox: failed to process {}: {}", rel, ex.toString());
                    }
                    done.incrementAndGet();
                }));
            }
            for (Future<?> f : jobs) {
                try {
                    f.get();
                } catch (java.util.concurrent.ExecutionException ex) {
                    Boombox.LOG.warn("Boombox: convert job failed: {}", ex.toString());
                }
            }
            Map<String, Entry> ordered = new LinkedHashMap<>();
            for (String rel : files) {
                Entry e = result.get(rel);
                if (e != null) ordered.put(rel, e);
            }
            writeIndex(ordered);
            cleanCache(cache, ordered);
            int added = publish(ordered);
            int good = 0;
            for (Entry e : ordered.values()) if (!e.bad) good++;
            lastCounts = new int[]{good, files.size() - good, added, (int) ((System.currentTimeMillis() - t0) / 1000)};
            lastResult = good + " tracks, " + (files.size() - good) + " skipped, " + added + " new, "
                    + (System.currentTimeMillis() - t0) / 1000 + " s";
            Boombox.LOG.info("Boombox: library scan done: {}", lastResult);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            lastResult = "interrupted";
        } catch (RuntimeException e) {
            lastResult = "error: " + e;
            Boombox.LOG.error("Boombox: library scan failed", e);
        } finally {
            if (pool != null) pool.shutdownNow();
            scanning = false;
            mainThread.accept(Net::broadcastLibraryAndProgress);
        }
    }

    private Entry process(Ffmpeg ff, File music, File cache, String rel, Entry old) throws IOException {
        File src = new File(music, rel);
        String id = hash(rel).substring(0, 16);
        String rev = hash(src.length() + ":" + src.lastModified() + ":" + BoomboxConfig.server.oggQuality + ":"
                + (ff != null)).substring(0, 8);
        File ogg = new File(cache, id + ".ogg");
        File jpg = new File(cache, id + ".jpg");
        if (old != null && rev.equals(old.rev)) {
            if (old.bad) return old;
            File audio = old.direct ? src : ogg;
            if (audio.isFile()) {
                // a cover image may have been added to the folder later
                if (!old.cover && folderCover(src.getParentFile(), jpg)) old.cover = true;
                if (old.metaVersion < META_VERSION) {
                    applyMeta(old, ff == null ? null : ff.probe(src), rel);
                    old.metaVersion = META_VERSION;
                }
                return old;
            }
        }
        Entry e = new Entry();
        e.id = id;
        e.rev = rev;
        int slash = rel.lastIndexOf('/');
        e.folder = slash < 0 ? "" : rel.substring(0, slash);
        String fileName = slash < 0 ? rel : rel.substring(slash + 1);
        String ext = ext(fileName);

        boolean vorbis = (ext.equals("ogg") || ext.equals("oga")) && OggInfo.durationMs(src) > 0;
        Ffmpeg.Meta meta = null;
        if (ff != null) {
            meta = ff.probe(src);
            if (!meta.hasAudio && !vorbis) {
                e.bad = true;
                return e;
            }
        } else if (!vorbis) {
            e.bad = true;
            return e;
        }
        if (vorbis) {
            e.direct = true;
            ogg.delete();
        } else {
            e.direct = false;
            if (!ff.toOgg(src, ogg, BoomboxConfig.server.oggQuality)) {
                e.bad = true;
                return e;
            }
        }
        File audio = e.direct ? src : ogg;
        e.durationMs = Math.max(0, OggInfo.durationMs(audio));
        e.size = audio.length();
        if (e.durationMs <= 0) {
            e.bad = true;
            return e;
        }
        applyMeta(e, meta, rel);
        e.metaVersion = META_VERSION;
        jpg.delete();
        e.cover = ff != null && meta != null && meta.hasPicture && ff.cover(src, jpg);
        if (!e.cover) e.cover = folderCover(src.getParentFile(), jpg);
        return e;
    }

    private static void applyMeta(Entry e, Ffmpeg.Meta meta, String rel) {
        String fileName = rel.substring(rel.lastIndexOf('/') + 1);
        String baseName = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
        String[] guess = guessFromName(baseName);
        e.title = meta != null && !meta.title.isEmpty() ? meta.title : guess[1];
        e.artist = meta != null && !meta.artist.isEmpty() ? meta.artist : guess[0];
        e.album = meta != null ? meta.album : "";
        e.trackNo = meta != null ? meta.track : "";
    }

    /** "Artist - Title" file names give an artist when the file has no tags. */
    static String[] guessFromName(String baseName) {
        String n = baseName.replace('_', ' ').trim();
        // "01 Song", "1. Song", "03 - Song": a leading track number is not part of the title
        n = n.replaceFirst("^(\\d{1,3}\\s*[.\\-)]\\s*|0\\d\\s+)", "");
        int d = n.indexOf(" - ");
        if (d > 0) return new String[]{n.substring(0, d).trim(), n.substring(d + 3).trim()};
        return new String[]{"", n.isEmpty() ? baseName : n};
    }

    private static boolean folderCover(File dir, File out) {
        if (dir == null) return false;
        File[] list = dir.listFiles();
        if (list == null) return false;
        for (String name : COVER_NAMES) {
            for (File f : list) {
                String fn = f.getName().toLowerCase(Locale.ROOT);
                for (String x : COVER_EXT) {
                    if (fn.equals(name + "." + x) && scaleImage(f, out)) return true;
                }
            }
        }
        return false;
    }

    static boolean scaleImage(File in, File out) {
        try {
            BufferedImage src = ImageIO.read(in);
            if (src == null) return false;
            int side = Math.min(src.getWidth(), src.getHeight());
            BufferedImage crop = src.getSubimage((src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);
            BufferedImage dst = new BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = dst.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(crop, 0, 0, 128, 128, null);
            g.dispose();
            File tmp = new File(out.getPath() + ".part.jpg");
            if (!ImageIO.write(dst, "jpg", tmp)) return false;
            if (out.exists()) out.delete();
            return tmp.renameTo(out);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static void walk(File dir, String prefix, List<String> out) throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
        File[] list = dir.listFiles();
        if (list == null) return;
        List<File> files = new ArrayList<>(Arrays.asList(list));
        files.sort((a, b) -> NaturalOrder.compare(a.getName(), b.getName()));
        for (File f : files) {
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (f.isFile() && !NOT_AUDIO.contains(ext(name)) && !name.equalsIgnoreCase("README.txt")) {
                out.add(prefix + name);
            }
        }
        for (File f : files) {
            if (f.isDirectory() && !f.getName().startsWith(".")) walk(f, prefix + f.getName() + "/", out);
        }
    }

    private static String ext(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static void cleanCache(File cache, Map<String, Entry> keep) {
        Set<String> ids = new HashSet<>();
        for (Entry e : keep.values()) ids.add(e.id);
        File[] list = cache.listFiles();
        if (list == null) return;
        for (File f : list) {
            String n = f.getName();
            if (n.equals("index.json")) continue;
            int dot = n.indexOf('.');
            String id = dot < 0 ? n : n.substring(0, dot);
            if (!ids.contains(id) || n.endsWith(".part") || n.endsWith(".part.jpg")) f.delete();
        }
    }

    /** @return number of tracks not present in the previous list. */
    private int publish(Map<String, Entry> idx) {
        File music = musicDir();
        Set<String> before = byId.keySet();
        List<Track> list = new ArrayList<>();
        Map<String, Track> ids = new HashMap<>();
        Map<String, File> files = new HashMap<>();
        Map<String, Integer> orderInFolder = new HashMap<>();
        int added = 0;
        for (Map.Entry<String, Entry> me : idx.entrySet()) {
            Entry e = me.getValue();
            if (e.bad) continue;
            int order = orderInFolder.merge(e.folder, 1, Integer::sum);
            Track t = new Track(e.id, e.rev, e.folder, nz(e.title), nz(e.artist), nz(e.album), e.durationMs, e.size,
                    e.cover, order);
            list.add(t);
            ids.put(t.id, t);
            files.put(t.id, e.direct ? new File(music, me.getKey()) : new File(cacheDir(), e.id + ".ogg"));
            if (!before.contains(t.id)) added++;
        }
        audioFiles = files;
        byId = ids;
        tracks = Collections.unmodifiableList(list);
        version++;
        return added;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static void writeReadme(File music) {
        File f = new File(music, "README.txt");
        if (f.exists()) return;
        String text = "Put music files here. Subfolders become playlists.\r\n"
                + "Any format ffmpeg can read works (mp3, flac, wav, m4a, opus, ...).\r\n"
                + "Without ffmpeg only .ogg (Vorbis) files are used.\r\n"
                + "After adding files press 'Refresh library' in the boombox menu or run /boombox reload.\r\n\r\n"
                + "Кладите сюда музыку. Подпапки становятся плейлистами.\r\n"
                + "Подходит любой формат, который читает ffmpeg (mp3, flac, wav, m4a, opus и др.).\r\n"
                + "Без ffmpeg работают только файлы .ogg (Vorbis).\r\n"
                + "После добавления нажмите «Обновить библиотеку» в меню магнитолы или /boombox reload.\r\n";
        try {
            Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // optional
        }
    }

    static String hash(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
