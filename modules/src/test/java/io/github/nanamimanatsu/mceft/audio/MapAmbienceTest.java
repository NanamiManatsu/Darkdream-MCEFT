package io.github.nanamimanatsu.mceft.audio;

import io.github.nanamimanatsu.mceft.audio.room.RoomScene;
import io.github.nanamimanatsu.mceft.environment.RaidEnvironment;
import io.github.nanamimanatsu.mceft.environment.RaidEnvironment.Keyframe;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static io.github.nanamimanatsu.mceft.audio.ListeningRoute.RATE;
import static org.junit.jupiter.api.Assertions.*;

class MapAmbienceTest {
    private static final UUID RAID = new UUID(1, 75);
    private static final RaidEnvironment RAIN = new RaidEnvironment(RAID, 43200, 0,
            List.of(new Keyframe(0, .95, 0, .3)));

    @Test void chunksMatchTheUninterruptedOutdoorTakeAcrossEveryBufferBoundary() {
        var stream = new MapAmbience(RAIN);
        var reference = WeatherRoute.render(RAIN, 0, 2000, true);
        // One second, including gust changes and the full initial fade.
        for (int ms = 0; ms < 1000; ms += 20) {
            stream.update(ms, -1, 1.6, 0);
            var next = stream.nextChunk();
            int first = ms * RATE / 1000;
            assertEquals(RATE / 50, next.length);
            assertTrue(Arrays.equals(next, 0, next.length, reference, first, first + next.length), "ms " + ms);
        }
    }

    @Test void crossingRoomsChangesOnlyTheVisitorAndLeavingRestoresTheOutdoorMix() {
        var yard = new MapAmbience(RAIN);
        var walker = new MapAmbience(RAIN);
        long indoors = 0, outdoors = 0;
        for (int ms = 0; ms < 4000; ms += 20) {
            boolean visiting = ms >= 500 && ms < 2500;
            walker.update(ms, visiting ? 2 : -1, 1.6, 0);
            yard.update(ms, -1, 1.6, 0);
            var walk = walker.nextChunk();
            var outside = yard.nextChunk();
            if (ms < 500 || ms > 3520) assertArrayEquals(outside, walk);
            if (ms >= 1600 && ms < 2500) {
                indoors += energy(walk);
                outdoors += energy(outside);
            }
        }
        assertTrue(indoors > 0 && outdoors > indoors);
    }

    @Test void aCustomRoomAtWorldHeightUsesTheSameRelativeRainProfile() {
        var room = new RoomScene.Room("hall", true, List.of(new RoomScene.Box(38, 70, 60, 43, 74, 63)));
        var map = new MapAmbience(RAIN, new RoomScene(List.of(room), List.of()));
        var demo = new MapAmbience(RAIN);
        for (int ms = 0; ms < 1000; ms += 20) {
            map.update(ms, 39, 71, 61);
            demo.update(ms, 1, 1, 0);
            assertArrayEquals(demo.nextChunk(), map.nextChunk());
        }
    }

    @Test void upstairsHeightUsesItsOwnFloorAndTheSameRoomProfile() {
        var low = new MapAmbience(RAIN);
        var high = new MapAmbience(RAIN);
        var upperFloor = new MapAmbience(RAIN);
        long lowEnergy = 0, highEnergy = 0;
        for (int ms = 0; ms < 500; ms += 20) {
            low.update(ms, 1, 1, 0);
            high.update(ms, 1, 3, 0);
            upperFloor.update(ms, 1, 5, 0);
            var first = low.nextChunk();
            assertArrayEquals(first, upperFloor.nextChunk());
            lowEnergy += energy(first);
            highEnergy += energy(high.nextChunk());
        }
        assertTrue(highEnergy > lowEnergy && lowEnergy > 0);
    }

    @Test void firstUpdateUsesCurrentTimeAndLateOrInvalidPositionsCannotRewindIt() {
        var timeline = new RaidEnvironment(RAID, 43200, 0, List.of(
                new Keyframe(0, 0, 0, .3), new Keyframe(30, .95, 0, .3)));
        var live = new MapAmbience(timeline);
        assertEquals(0, energy(live.nextChunk()));
        live.update(30_000, -1, 1.6, 0);
        live.update(1000, 2, 1.6, 0);
        assertThrows(IllegalArgumentException.class, () -> live.update(30_001, Double.NaN, 1.6, 0));
        assertThrows(IllegalArgumentException.class, () -> live.update(-1, 0, 1.6, 0));
        var current = new MapAmbience(RAIN);
        current.update(30_000, -1, 1.6, 0);
        assertArrayEquals(current.nextChunk(), live.nextChunk());
    }

    private static long energy(short[] samples) {
        long sum = 0;
        for (short sample : samples) sum += (long) sample * sample;
        return sum;
    }
}
