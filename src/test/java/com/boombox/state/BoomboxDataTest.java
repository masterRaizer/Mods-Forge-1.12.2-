package com.boombox.state;

import org.junit.Test;

import java.util.Arrays;
import java.util.Random;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BoomboxDataTest {
    private static BoomboxData box(String... ids) {
        BoomboxData d = new BoomboxData(UUID.randomUUID());
        d.queue.addAll(Arrays.asList(ids));
        return d;
    }

    @Test
    public void pauseResumeKeepsPosition() {
        BoomboxData d = box("a", "b");
        d.playAt(0, 1000);
        assertEquals(5000, d.position(6000));
        d.pause(6000);
        assertFalse(d.playing);
        assertEquals(5000, d.position(60000));
        d.resume(100000);
        assertTrue(d.playing);
        assertEquals(5500, d.position(100500));
        d.stop();
        assertEquals(0, d.position(200000));
        assertEquals("a", d.currentTrack());
    }

    @Test
    public void autoNextRespectsRepeat() {
        BoomboxData d = box("a", "b");
        d.playAt(1, 0);
        assertFalse("queue ends without repeat", d.next(10, true));
        assertFalse(d.playing);
        d.repeat = BoomboxData.REPEAT_ALL;
        d.playAt(1, 0);
        assertTrue(d.next(10, true));
        assertEquals("a", d.currentTrack());
        d.repeat = BoomboxData.REPEAT_ONE;
        assertTrue(d.next(20, true));
        assertEquals("a", d.currentTrack());
        assertEquals(0, d.position(20));
        d.next(30, false);
        assertEquals("manual next leaves repeat-one", "b", d.currentTrack());
    }

    @Test
    public void prevRestartsOrGoesBack() {
        BoomboxData d = box("a", "b", "c");
        d.playAt(1, 0);
        d.prev(5000);
        assertEquals("more than 3 s in: restart", "b", d.currentTrack());
        assertEquals(0, d.position(5000));
        d.prev(6000);
        assertEquals("a", d.currentTrack());
    }

    @Test
    public void shuffleKeepsCurrentAndAllTracks() {
        BoomboxData d = box("a", "b", "c", "d", "e", "f");
        d.playAt(2, 0);
        d.shuffleRest(new Random(1));
        assertEquals("c", d.currentTrack());
        assertEquals(Arrays.asList("a", "b", "c"), d.queue.subList(0, 3));
        assertEquals(6, d.queue.size());
        assertTrue(d.queue.containsAll(Arrays.asList("d", "e", "f")));
    }

    @Test
    public void nbtRoundTrip() {
        BoomboxData d = box("a", "b");
        d.owner = UUID.randomUUID();
        d.ownerName = "Owner";
        d.allowed.put(UUID.randomUUID(), "Friend");
        d.volume = 55;
        d.radius = 40;
        d.shuffle = true;
        d.repeat = 2;
        d.playAt(1, 1000);
        BoomboxData e = BoomboxData.load(d.save(4000, false), 9000);
        assertEquals(d.queue, e.queue);
        assertEquals(1, e.index);
        assertTrue(e.playing);
        assertEquals("position survives a save", 3000, e.position(9000));
        assertEquals(d.allowed, e.allowed);
        assertEquals(55, e.volume);
        assertEquals(40, e.radius);
        assertTrue(e.canControl(d.allowed.keySet().iterator().next(), false));
        assertFalse(e.canControl(UUID.randomUUID(), false));
        assertTrue(e.canControl(UUID.randomUUID(), true));
        assertFalse(e.isOwner(d.allowed.keySet().iterator().next(), false));
    }
}
