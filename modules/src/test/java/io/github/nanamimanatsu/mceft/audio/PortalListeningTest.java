package io.github.nanamimanatsu.mceft.audio;

import io.github.nanamimanatsu.mceft.audio.room.OutdoorPaths;
import io.github.nanamimanatsu.mceft.audio.room.RoomScene.Box;
import io.github.nanamimanatsu.mceft.environment.MapLayout;
import io.github.nanamimanatsu.mceft.environment.MapLayout.Zone;
import io.github.nanamimanatsu.mceft.environment.RaidEnvironment;
import io.github.nanamimanatsu.mceft.environment.RouteLayout;
import org.junit.jupiter.api.Test;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.github.nanamimanatsu.mceft.audio.ListeningRoute.RATE;
import static io.github.nanamimanatsu.mceft.environment.MapLayout.Kind.*;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A fixed listener and steady storm isolate the path changes from movement and weather. */
class PortalListeningTest {
    private static final Box WEST = new Box(-4, 0, -1, -1, 3, 2);
    private static final Box EAST = new Box(9, 0, -1, 12, 3, 2);
    private static final MapLayout HOUSE = new MapLayout(1, "minecraft:overworld", List.of(
            new Zone(SPAWN, "west", WEST, null, null, false, 0),
            new Zone(SPAWN, "east", EAST, null, null, false, 0),
            new Zone(EXIT, "west", WEST, null, null, false, 4000),
            new Zone(EXIT, "east", EAST, null, null, false, 10000),
            new Zone(OUTDOOR, "court", new Box(-8, 0, -8, 21, 9, 10), null, null, false, 0),
            new Zone(INDOOR, "hall", new Box(0, 0, -2, 8, 4, 2), null, null, false, 0),
            new Zone(DOOR, "front", new Box(0, 0, -1, 1, 3, 1), "court", "hall", false, 0),
            new Zone(WINDOW, "light", new Box(4, 1, -3, 6, 3, -2), "hall", "court", false, 0)));

    @Test void fixedRainTracksDoorAndWindowThenReturnsToBaseline() throws IOException {
        var paths = new OutdoorPaths(HOUSE);
        var weather = new RaidEnvironment(new UUID(0, 79), 43200, 0,
                List.of(new RaidEnvironment.Keyframe(0, .95, 0, .3)));
        var scene = RouteLayout.compile(HOUSE).scene();
        var live = new MapAmbience(weather, scene);
        var closed = new MapAmbience(weather, scene);
        double baseline = paths.exposure("hall", 2.46, 1.62, .5, Map.of());
        int[] windows = {0, 0, 0, 50, 100, 0};
        long[] energy = new long[windows.length];
        var pcm = ByteBuffer.allocate(windows.length * 2 * RATE * Short.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (int section = 0; section < windows.length; section++) {
            var state = Map.of("front", section == 1 ? 100 : 0, "light", windows[section]);
            double weight = paths.exposure("hall", 2.46, 1.62, .5, state);
            for (int ms = 0; ms < 2000; ms += 20) {
                int now = section * 2000 + ms;
                live.update(now, 2.46, 1.62, .5, weight);
                closed.update(now, 2.46, 1.62, .5, baseline);
                var output = live.nextChunk();
                var reference = closed.nextChunk();
                if (ms >= 500 && weight == baseline) org.junit.jupiter.api.Assertions.assertArrayEquals(reference, output);
                for (short sample : output) {
                    pcm.putShort(sample);
                    if (ms >= 500) energy[section] += (long) sample * sample;
                }
            }
        }
        assertTrue(energy[1] > energy[0] && energy[1] > energy[2]);
        assertTrue(energy[2] < energy[3] && energy[3] < energy[4] && energy[4] > energy[5]);
        if (Boolean.parseBoolean(System.getenv("MCEFT_EXPORT_PORTALS"))) export(pcm);
    }

    private static void export(ByteBuffer pcm) throws IOException {
        int frames = pcm.position() / Short.BYTES;
        int tail = RATE / 20;
        for (int i = 0; i < tail; i++) {
            int index = (frames - 1 - i) * Short.BYTES;
            pcm.putShort(index, (short) (pcm.getShort(index) * i / tail));
        }
        var file = Files.createDirectories(Path.of("build/reports/audio-preview")).resolve("portals.wav");
        var format = new AudioFormat(RATE, 16, 1, true, false);
        try (var input = new AudioInputStream(new ByteArrayInputStream(pcm.array()), format, frames)) {
            AudioSystem.write(input, AudioFileFormat.Type.WAVE, file.toFile());
        }
    }
}
