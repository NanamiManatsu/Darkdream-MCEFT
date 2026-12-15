package io.github.nanamimanatsu.mceft.audio;

import io.github.nanamimanatsu.mceft.audio.ListeningRoute.Mode;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static io.github.nanamimanatsu.mceft.audio.ListeningRoute.RATE;
import static org.junit.jupiter.api.Assertions.*;

class ListeningRouteTest {
    @Test void weatherComparisonOnlyDiffersDuringRoomVisitAndFade() {
        short[] walk = ListeningRoute.render(Mode.WEATHER);
        short[] outdoors = ListeningRoute.render(Mode.OUTDOOR);
        assertArrayEquals(walk, ListeningRoute.render(Mode.WEATHER));
        assertEquals(16 * RATE, walk.length);
        assertEquals(walk.length, outdoors.length);
        assertEquals(0, walk[0]);
        assertEquals(0, walk[walk.length - 1]);
        assertTrue(Arrays.equals(walk, 0, 4 * RATE, outdoors, 0, 4 * RATE));
        assertTrue(Arrays.equals(walk, 13 * RATE, walk.length, outdoors, 13 * RATE, outdoors.length));
        long cabin = 0, yard = 0;
        for (int i = 7 * RATE; i < 10 * RATE; i++) {
            cabin += (long) walk[i] * walk[i];
            yard += (long) outdoors[i] * outdoors[i];
        }
        assertTrue(cabin > 0 && cabin < yard);
    }

    @Test void breathingCanStartBeforeZeroWithoutWaitingForFatigue() {
        assertFalse(Breathing.audible(15, 15, false, true));
        assertFalse(Breathing.audible(15.01f, 100, false, true));
        assertTrue(Breathing.audible(14.99f, 100, false, true));
        assertFalse(Breathing.audible(0, 100, false, false));
        assertTrue(Breathing.audible(100, 14.99f, false, false));
        assertFalse(Breathing.audible(0, 0, true, true));
    }

    @Test void routeIsRepeatableBoundedAndReturnsToNormalAfterRemovingHeadphones() {
        short[] normal = ListeningRoute.render(Mode.NORMAL);
        assertArrayEquals(normal, ListeningRoute.render(Mode.NORMAL));
        short[] clear = ListeningRoute.render(Mode.CLEAR);
        short[] warm = ListeningRoute.render(Mode.WARM);
        short[] switching = ListeningRoute.render(Mode.SWITCH);
        for (short[] take : new short[][] { normal, clear, warm, switching }) {
            assertEquals(8 * RATE, take.length);
            assertEquals(0, take[0]);
            assertEquals(0, take[take.length - 1]);
            int peak = 0;
            for (short sample : take) peak = Math.max(peak, Math.abs((int) sample));
            assertTrue(peak > 1000 && peak < Short.MAX_VALUE, "peak " + peak);
        }
        assertTrue(Arrays.equals(normal, 0, 2 * RATE, switching, 0, 2 * RATE));
        assertFalse(Arrays.equals(clear, RATE, 4 * RATE, warm, RATE, 4 * RATE));
        assertFalse(Arrays.equals(normal, 3 * RATE, 6 * RATE, switching, 3 * RATE, 6 * RATE));
        assertTrue(Arrays.equals(normal, 7 * RATE, 8 * RATE, switching, 7 * RATE, 8 * RATE));
    }
}
