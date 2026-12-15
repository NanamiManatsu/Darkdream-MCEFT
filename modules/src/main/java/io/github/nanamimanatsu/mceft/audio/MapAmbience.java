package io.github.nanamimanatsu.mceft.audio;

import io.github.nanamimanatsu.mceft.audio.room.RoomScene;
import io.github.nanamimanatsu.mceft.environment.RaidEnvironment;

import java.util.Objects;

/** One map playback. The client thread publishes eye positions, the audio worker renders them. */
public final class MapAmbience {
    private record Position(long elapsedMs, double x, double y, double z, double exposure) {}

    private final RaidEnvironment timeline;
    private final WeatherRoute.Renderer renderer;
    private final short[] pcm = new short[2 * WeatherRoute.BLOCK];
    private volatile Position latest;
    private double nextSecond;

    public MapAmbience(RaidEnvironment timeline) {
        this(timeline, RoomScene.demo());
    }

    public MapAmbience(RaidEnvironment timeline, RoomScene scene) {
        this.timeline = Objects.requireNonNull(timeline);
        renderer = new WeatherRoute.Renderer(timeline.at(0).raidId(), Integer.MAX_VALUE, scene);
    }

    public void update(long elapsedMs, double x, double y, double z) {
        update(elapsedMs, x, y, z, 0);
    }

    /** Publish the strongest outdoor route and the eye position used to find it as a single snapshot. */
    public void update(long elapsedMs, double x, double y, double z, double exposure) {
        if (elapsedMs < 0 || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !(exposure >= 0 && exposure <= 1)) {
            throw new IllegalArgumentException("Invalid map listener");
        }
        var previous = latest;
        if (previous == null || elapsedMs >= previous.elapsedMs) latest = new Position(elapsedMs, x, y, z, exposure);
    }

    /** Reuse the same 20 ms array. The caller copies it into an output buffer before asking for more. */
    short[] nextChunk() {
        var p = latest;
        if (p == null) return pcm;
        double now = p.elapsedMs / 1000.0;
        // Bridge client ticks. If updates stall, stop advancing weather after 100 ms.
        for (int offset = 0; offset < pcm.length; offset += WeatherRoute.BLOCK) {
            double second = Math.clamp(nextSecond, now, now + .10);
            renderer.block(pcm, offset, timeline.at(second), p.x, p.y, p.z, p.exposure);
            nextSecond = second + .01;
        }
        return pcm;
    }
}
