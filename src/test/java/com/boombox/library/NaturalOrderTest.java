package com.boombox.library;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class NaturalOrderTest {
    @Test
    public void numbersSortByValue() {
        List<String> l = Arrays.asList("10 b", "2 a", "1 c", "track 02", "Track 1", "a");
        l.sort(NaturalOrder::compare);
        assertEquals(Arrays.asList("1 c", "2 a", "10 b", "a", "Track 1", "track 02"), l);
    }
}
