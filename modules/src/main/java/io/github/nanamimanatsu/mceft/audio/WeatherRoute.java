package io.github.nanamimanatsu.mceft.audio;

import io.github.nanamimanatsu.mceft.audio.ambient.AmbientListener;
import io.github.nanamimanatsu.mceft.audio.ambient.DaylightMix;
import io.github.nanamimanatsu.mceft.audio.ambient.PrecipitationLayer.Profile;
import io.github.nanamimanatsu.mceft.audio.ambient.WindLayer.Season;
import io.github.nanamimanatsu.mceft.audio.mix.HeadphoneMixer;
import io.github.nanamimanatsu.mceft.audio.room.RoomScene;
import io.github.nanamimanatsu.mceft.environment.RaidEnvironment;
import io.github.nanamimanatsu.mceft.environment.RaidEnvironment.Keyframe;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SplittableRandom;
import java.util.UUID;

/** Two listeners, one forecast. Only the walker's position differs between renders. */
public final class WeatherRoute {
    static final int SECONDS = 16;
    private static final int RATE = ListeningRoute.RATE;
    static final int BLOCK = RATE / 100;
    private static final UUID RAID = new UUID(0, 72);
    private static final RoomScene ROOMS = RoomScene.demo();
    private static final Profile OUTSIDE = new Profile(0, 0, 1, 1);

    // Accelerated only for this demonstration: 20:45 to 22:45 in sixteen seconds.
    private static final RaidEnvironment FORECAST = new RaidEnvironment(RAID, 20 * 3600 + 45 * 60, 450,
            List.of(new Keyframe(0, 0, 0, .13), new Keyframe(1, 0, 0, .16),
                    new Keyframe(3, .13, 0, .32), new Keyframe(5, .45, 0, .42),
                    new Keyframe(7, .94, 0, .85), new Keyframe(9, .94, 0, .85),
                    new Keyframe(12, .45, 0, .38), new Keyframe(14, 0, 0, .17)));

    static short[] render(boolean stayOutside) {
        return render(FORECAST, 0, SECONDS * 1000L, stayOutside);
    }

    /** Start the walk now, with weather sampled at the server's elapsed time. An expired window is silent. */
    public static short[] render(RaidEnvironment timeline, long elapsedMs, long remainingMs, boolean stayOutside) {
        Objects.requireNonNull(timeline);
        if (elapsedMs < 0 || remainingMs < 0) throw new IllegalArgumentException("Negative raid time");
        if (remainingMs == 0) return new short[0];
        int frames = (int) (Math.min(remainingMs, SECONDS * 1000L) * RATE / 1000);
        var first = timeline.at(elapsedMs / 1000.0);
        var renderer = new Renderer(first.raidId(), frames);
        short[] samples = new short[frames];
        for (int start = 0; start < samples.length; start += BLOCK) {
            double t = (double) start / RATE;
            double x = stayOutside ? -1 : t - 4;
            var weather = start == 0 ? first : timeline.at(first.elapsedSeconds() + t);
            renderer.block(samples, start, weather, x, 1.6, 0, 0);
        }
        return samples;
    }

    /** A continuous listener. The sample cursor and all filter memories span buffer boundaries. */
    static final class Renderer {
        private static final int FADE_FRAMES = RATE / 2;
        private final RoomScene.Session rooms;
        private final Map<String, Profile> profiles = new HashMap<>();
        private final AmbientListener listener;
        private final AmbientListener outside;
        private final HeadphoneMixer mixer = new HeadphoneMixer();
        private final Ambience sound = new Ambience();
        private final int length;
        private int frame;
        private double exposure, target, step;
        private int remaining;

        Renderer(UUID raid, int length) {
            this(raid, length, ROOMS);
        }

        Renderer(UUID raid, int length, RoomScene scene) {
            rooms = scene.open();
            for (var room : scene.rooms()) {
                if (!room.indoor()) continue;
                var bounds = room.areas().stream().reduce(RoomScene.Box::unionBounds).orElseThrow();
                profiles.put(room.id(), new Profile(bounds.y0(), bounds.y1(), .20, .80));
            }
            listener = new AmbientListener(raid, DaylightMix.DEFAULT);
            outside = new AmbientListener(raid, DaylightMix.DEFAULT);
            this.length = length;
        }

        void block(short[] samples, int start, RaidEnvironment.State weather, double x, double y, double z,
                   double requested) {
            var room = rooms.update(x, y, z, frame == 0 ? 0 : (double) BLOCK / RATE);
            var profile = profiles.getOrDefault(room.roomId(), OUTSIDE);
            var levels = listener.update(weather, Season.TEMPERATE, room, profile, y);
            // Keep the outdoor rain bands in phase even if the route opens mid-storm.
            var exterior = outside.update(weather, Season.TEMPERATE, room, OUTSIDE, y);
            if (frame == 0) {
                exposure = target = requested;
            } else if (requested != target) {
                target = requested;
                remaining = FADE_FRAMES;
                step = (target - exposure) / remaining;
            }
            int end = Math.min(start + BLOCK, samples.length);
            for (int i = start; i < end; i++, frame++) {
                if (remaining > 0) exposure = --remaining == 0 ? target : exposure + step;
                float through = (float) exposure * levels.indoors();
                float world = sound.environment(levels, frame, through);
                float rain = sound.precipitation(levels, exterior, through);
                samples[i] = ListeningRoute.encode(mixer.process(world, rain, 0, 0, 0), frame, length);
            }
        }
    }

    // Non-musical test textures. Keep every noise stream running even while inaudible
    // so that a room transition never restarts a layer or changes the outdoor take.
    private static final class Ambience {
        private final SplittableRandom air = new SplittableRandom(631), water = new SplittableRandom(632);
        private float leaves, insects, insectTail, low, mid, high, gust, rustle;
        private float patter, roof, trickle, drops;

        float environment(AmbientListener.Levels mix, int frame, float through) {
            float noise = air.nextFloat(-1, 1);
            low += .007f * (noise - low);
            mid += .033f * (noise - mid);
            high += .135f * (noise - high);
            if (frame % (RATE / 4) == 0) gust = air.nextFloat(.55f, 1.25f);
            rustle += .00045f * (gust - rustle);
            float wind = (low * 2.0f * mix.breeze() + mid * 1.25f * mix.wind()
                    + (.72f * high + low) * mix.gust()) * rustle;

            float grain = air.nextFloat(-1, 1);
            leaves += .25f * (grain - leaves);
            insects += .63f * (grain - insects);
            insectTail += .30f * (insects - insectTail);
            float daylight = .062f * leaves * rustle;
            float night = (.028f + .015f * (float) Math.sin(frame * 0.0041)) * (insects - insectTail);
            return (daylight * mix.day() + night * mix.night() + wind) * (1 - .83f * (mix.indoors() - through));
        }

        float precipitation(AmbientListener.Levels mix, AmbientListener.Levels exterior, float through) {
            float noise = water.nextFloat(-1, 1);
            float strike = water.nextFloat();
            if (strike < .00065f) drops = water.nextFloat(.12f, .32f);
            if (strike < .005f) trickle = water.nextFloat(.055f, .17f);
            drops *= .991f;
            trickle *= .979f;
            patter += .48f * (noise - patter);
            roof += .075f * (noise - roof);
            float outdoor = .68f * noise + .55f * patter;
            float indoor = 2.1f * roof + .28f * patter;
            float local = hiss(mix) * (outdoor + (indoor - outdoor) * mix.indoors());
            if (through == 0) return local;
            // Blend two gains on the same drops. The local side retains the room's height profile.
            return local * (1 - through) + hiss(exterior) * outdoor * through;
        }

        private float hiss(AmbientListener.Levels mix) {
            return (.014f + drops) * mix.lightRain() + (.042f + trickle) * mix.rain()
                    + (.078f + trickle + .4f * drops) * mix.downpour();
        }
    }

    private WeatherRoute() {}
}
