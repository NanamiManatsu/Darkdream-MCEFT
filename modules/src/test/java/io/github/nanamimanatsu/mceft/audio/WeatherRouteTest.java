package io.github.nanamimanatsu.mceft.audio;

import io.github.nanamimanatsu.mceft.environment.RaidEnvironment;
import io.github.nanamimanatsu.mceft.environment.RaidEnvironment.Keyframe;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static io.github.nanamimanatsu.mceft.audio.ListeningRoute.RATE;
import static org.junit.jupiter.api.Assertions.*;

class WeatherRouteTest {
    private static final UUID RAID = new UUID(1, 73);
    private static final Keyframe CALM = new Keyframe(0, 0, 0, .13);
    private static final RaidEnvironment DAY = new RaidEnvironment(RAID, 12 * 3600, 0, List.of(CALM));

    @Test void lateJoinUsesCurrentWeatherAndFollowsSubsequentChanges() {
        var forecast = new RaidEnvironment(RAID, 12 * 3600, 0, List.of(CALM,
                new Keyframe(5, 0, 0, .13), new Keyframe(5.25, 1, 0, .13),
                new Keyframe(5.75, 1, 0, .13), new Keyframe(6, 0, 0, .13)));
        var downpour = new RaidEnvironment(RAID, 12 * 3600, 0, List.of(new Keyframe(0, 1, 0, .13)));
        short[] joined = WeatherRoute.render(forecast, 5250, 2000, true);
        short[] wet = WeatherRoute.render(downpour, 0, 2000, true);
        short[] dry = WeatherRoute.render(forecast, 0, 2000, true);
        assertFalse(Arrays.equals(joined, dry));
        assertTrue(Arrays.equals(joined, 0, RATE / 2, wet, 0, RATE / 2));
        int tail = RATE * 18 / 10;
        assertTrue(Arrays.equals(joined, tail, joined.length, dry, tail, dry.length));
    }

    @Test void dayClockAdvancesFromRaidStartWhileTheWalkAlwaysStartsOutside() {
        var running = new RaidEnvironment(RAID, 0, 7, List.of(CALM));
        short[] night = WeatherRoute.render(running, 0, 1000, true);
        short[] day = WeatherRoute.render(running, 6_000_000, 1000, false);
        assertArrayEquals(WeatherRoute.render(DAY, 0, 1000, true), day);
        assertFalse(Arrays.equals(day, night));
    }

    @Test void roomVisitIsRelativeToTheWindowAndCannotChangeTheOfflineTake() {
        short[] local = ListeningRoute.render(ListeningRoute.Mode.WEATHER);
        short[] walk = WeatherRoute.render(DAY, 45_000, Long.MAX_VALUE, false);
        short[] outside = WeatherRoute.render(DAY, 45_000, 16_000, true);
        assertEquals(16 * RATE, walk.length);
        assertTrue(Arrays.equals(walk, 0, 4 * RATE, outside, 0, 4 * RATE));
        assertFalse(Arrays.equals(walk, 5 * RATE, 12 * RATE, outside, 5 * RATE, 12 * RATE));
        assertTrue(Arrays.equals(walk, 13 * RATE, walk.length, outside, 13 * RATE, outside.length));
        assertArrayEquals(local, ListeningRoute.render(ListeningRoute.Mode.WEATHER));
    }

    @Test void fullExposureMatchesTheOutdoorTakeEvenWhenOpenedPartwayThroughRainAndWindChanges() {
        var forecast = new RaidEnvironment(RAID, 43200, 0, List.of(CALM,
                new Keyframe(.413, 1, 0, .7), new Keyframe(.947, 0, 0, .3)));
        var reference = WeatherRoute.render(forecast, 0, 2000, true);
        var inside = new MapAmbience(forecast);
        var yard = new MapAmbience(forecast);
        for (int ms = 0; ms < 1600; ms += 20) {
            inside.update(ms, 1, 1, 0, ms < 160 ? 0 : 1);
            yard.update(ms, -1, 1, 0, .8);
            var actual = inside.nextChunk();
            var outside = yard.nextChunk();
            int first = ms * RATE / 1000;
            assertTrue(Arrays.equals(outside, 0, outside.length, reference, first, first + outside.length));
            if (ms < 160) assertFalse(Arrays.equals(outside, actual));
            if (ms >= 660) assertArrayEquals(outside, actual);
        }
    }

    @Test void deadlineCutsEvenAPartialBlockAndFadesTheFinalSample() {
        short[] last = WeatherRoute.render(DAY, 98_997, 1003, false);
        assertEquals(RATE * 1003 / 1000, last.length);
        assertEquals(0, last[0]);
        assertEquals(0, last[last.length - 1]);
        assertEquals(RATE / 1000, WeatherRoute.render(DAY, 99_999, 1, false).length);
        assertEquals(0, WeatherRoute.render(DAY, 100_000, 0, true).length);
        assertThrows(IllegalArgumentException.class, () -> WeatherRoute.render(DAY, -1, 1, true));
        assertThrows(IllegalArgumentException.class, () -> WeatherRoute.render(DAY, 0, -1, false));
    }
}
