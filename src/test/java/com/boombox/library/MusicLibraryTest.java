package com.boombox.library;

import com.boombox.TestMedia;
import com.boombox.common.BoomboxConfig;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MusicLibraryTest {
    private static File base;

    @BeforeClass
    public static void makeLibrary() throws IOException {
        Assume.assumeTrue("ffmpeg is needed", TestMedia.haveFfmpeg());
        base = Files.createTempDirectory("boombox-lib").toFile();
        File music = new File(base, "boombox/music");
        music.mkdirs();
        File cover = new File(base, "cover-src.png");
        TestMedia.image(cover, "red");
        // mp3 with tags and an embedded picture
        File tmpMp3 = new File(base, "tmp.mp3");
        TestMedia.tone(tmpMp3, 3, 440, "-metadata", "title=Песня один", "-metadata", "artist=Тестовый артист",
                "-metadata", "album=Альбом", "-c:a", "libmp3lame", "-b:a", "128k");
        assertEquals(0, TestMedia.run("ffmpeg", "-hide_banner", "-nostdin", "-y", "-v", "error", "-i", tmpMp3.getPath(), "-i",
                cover.getPath(), "-map", "0:a", "-map", "1:v", "-c", "copy", "-id3v2_version", "3",
                "-disposition:v", "attached_pic",
                // real files (Spotify/iPhone exports) give the picture its own title; it must not become the track title
                "-metadata:s:v", "title=Album cover", "-metadata:s:v", "comment=Cover (front)",
                new File(music, "01 tagged.mp3").getPath()));
        tmpMp3.delete();
        TestMedia.tone(new File(music, "Artist Name - Untagged Song.flac"), 2, 330, "-c:a", "flac");
        TestMedia.tone(new File(music, "Rock/2 second.wav"), 2, 550);
        TestMedia.tone(new File(music, "Rock/10 tenth.m4a"), 2, 660, "-c:a", "aac");
        TestMedia.image(new File(music, "Rock/cover.jpg"), "blue");
        TestMedia.tone(new File(music, "Rock/Deep/opus song.opus"), 2, 770, "-c:a", "libopus");
        TestMedia.tone(new File(music, "vorbis direct.ogg"), 4, 880, "-c:a", "libvorbis", "-metadata", "title=Direct OGG");
        Files.write(new File(music, "broken.mp3").toPath(), "not audio at all".getBytes("UTF-8"));
        Files.write(new File(music, "notes.txt").toPath(), "hello".getBytes("UTF-8"));
        BoomboxConfig.server.ffmpegPath = "";
    }

    private static MusicLibrary scan() {
        MusicLibrary lib = new MusicLibrary(base, r -> { });
        lib.loadIndexOnly();
        lib.scanNow();
        return lib;
    }

    @Test
    public void scansAllFormatsReadsTagsAndCovers() {
        MusicLibrary lib = scan();
        assertTrue("ffmpeg must be found", lib.hasFfmpeg());
        Map<String, Track> byTitle = new HashMap<>();
        for (Track t : lib.tracks()) byTitle.put(t.title, t);
        assertEquals(byTitle.keySet().toString(), 6, lib.tracks().size());

        Track tagged = byTitle.get("Песня один");
        assertNotNull(tagged);
        assertEquals("Тестовый артист", tagged.artist);
        assertEquals("Альбом", tagged.album);
        assertTrue("embedded cover", tagged.hasCover);
        assertNotNull(lib.coverFile(tagged.id));
        assertEquals(3000, tagged.durationMs, 150);

        Track untagged = byTitle.get("Untagged Song");
        assertNotNull("artist/title guessed from the file name", untagged);
        assertEquals("Artist Name", untagged.artist);
        assertFalse(untagged.hasCover);

        Track wav = byTitle.get("2 second");
        assertNotNull(wav);
        assertEquals("Rock", wav.folder);
        assertTrue("folder cover.jpg is used", wav.hasCover);
        assertEquals(2000, wav.durationMs, 150);

        Track opus = byTitle.get("opus song");
        assertNotNull(opus);
        assertEquals("Rock/Deep", opus.folder);

        Track direct = byTitle.get("Direct OGG");
        assertNotNull(direct);
        assertEquals("ogg Vorbis files are streamed as they are", new File(base, "boombox/music/vorbis direct.ogg"),
                lib.audioFile(direct.id));

        // natural order inside the folder: "2 second" before "10 tenth"
        List<Track> all = lib.tracks();
        int i2 = all.indexOf(wav), i10 = all.indexOf(byTitle.get("10 tenth"));
        assertTrue(i2 >= 0 && i10 >= 0 && i2 < i10);

        for (Track t : all) {
            File f = lib.audioFile(t.id);
            assertTrue(f.isFile());
            assertEquals(f.length(), t.size);
        }
        assertTrue(new File(base, "boombox/music/README.txt").isFile());
    }

    @Test
    public void rescanReusesIndexAndSeesNewAndDeletedFiles() throws IOException {
        MusicLibrary first = scan();
        int before = first.tracks().size();
        File added = new File(base, "boombox/music/New/new track.mp3");
        TestMedia.tone(added, 1.5, 500, "-c:a", "libmp3lame");
        MusicLibrary second = scan();
        assertEquals(before + 1, second.tracks().size());
        assertTrue(second.lastResult(), second.lastResult().contains("1 new"));
        Track t = null;
        for (Track x : second.tracks()) if (x.title.equals("new track")) t = x;
        assertNotNull(t);
        assertTrue(added.delete());
        MusicLibrary third = scan();
        assertEquals(before, third.tracks().size());
        assertNull(third.track(t.id));
        assertFalse("converted copy removed", new File(base, "boombox/cache/" + t.id + ".ogg").exists());
    }

    @Test
    public void oldIndexTitlesAreReReadWithoutReconverting() throws IOException {
        MusicLibrary first = scan();
        assertFalse(titles(first).contains("Album cover"));
        assertTrue(titles(first).contains("Песня один"));
        File index = new File(base, "boombox/cache/index.json");
        File ogg = null;
        for (Track t : first.tracks()) if (t.title.equals("Песня один")) ogg = first.audioFile(t.id);
        assertNotNull(ogg);
        long converted = ogg.lastModified();
        // simulate an index written by 0.1.0: wrong title, no metaVersion
        String json = new String(Files.readAllBytes(index.toPath()), StandardCharsets.UTF_8)
                .replace("Песня один", "Album cover").replaceAll(",\\s*\"metaVersion\": \\d+", "");
        Files.write(index.toPath(), json.getBytes(StandardCharsets.UTF_8));
        MusicLibrary second = scan();
        assertTrue(titles(second).contains("Песня один"));
        assertFalse(titles(second).contains("Album cover"));
        assertEquals("not converted again", converted, ogg.lastModified());
    }

    private static java.util.Set<String> titles(MusicLibrary lib) {
        java.util.Set<String> s = new java.util.HashSet<>();
        for (Track t : lib.tracks()) s.add(t.title);
        return s;
    }

    @Test
    public void guessesFromName() {
        assertEquals("Artist", MusicLibrary.guessFromName("03 - Artist - Song")[0]);
        assertEquals("Song", MusicLibrary.guessFromName("03 - Artist - Song")[1]);
        assertEquals("", MusicLibrary.guessFromName("Just a title")[0]);
        assertEquals("Song", MusicLibrary.guessFromName("01 Song")[1]);
        assertEquals("99 Problems", MusicLibrary.guessFromName("99 Problems")[1]);
        assertEquals("Just a title", MusicLibrary.guessFromName("Just a title")[1]);
    }
}
