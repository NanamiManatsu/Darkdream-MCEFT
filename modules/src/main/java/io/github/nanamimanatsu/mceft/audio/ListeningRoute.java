package io.github.nanamimanatsu.mceft.audio;

import io.github.nanamimanatsu.mceft.audio.mix.HeadphoneMixer;
import io.github.nanamimanatsu.mceft.audio.room.RoomScene;

import java.util.Random;

/** Repeatable, synthetic, mono comparison. No game state, external samples or device access. */
public final class ListeningRoute {
    public enum Mode {
        NORMAL, CLEAR, WARM, SWITCH, WEATHER, OUTDOOR;

        public boolean ambient() { return this == WEATHER || this == OUTDOOR; }
        public int seconds() { return ambient() ? WeatherRoute.SECONDS : SECONDS; }
    }
    public static final int RATE = HeadphoneMixer.SAMPLE_RATE;
    public static final int SECONDS = 8;
    private static final int BLOCK = RATE / 100;

    // These inputs are test fixtures, not a live character's movement or resource costs.
    public static short[] render(Mode mode) {
        if (mode.ambient()) return WeatherRoute.render(mode == Mode.OUTDOOR);
        var room = RoomScene.demo().open();
        var mixer = new HeadphoneMixer();
        var sounds = new Effects();
        short[] pcm = new short[SECONDS * RATE];
        for (int start = 0; start < pcm.length; start += BLOCK) {
            double time = (double) start / RATE;
            var state = room.update(time - 2, 1, 0, start == 0 ? 0 : 0.01);
            if (start % RATE == 0) selectEquipment(mixer, mode, start / RATE);
            boolean breath = Breathing.audible(time >= 4 && time < 7 ? 14 : 20, 20, false, true);
            for (int i = start; i < start + BLOCK; i++) {
                float rain = sounds.rain(state.indoorMix());
                float self = sounds.step(i, state.roomId().equals("cabin")) + sounds.breath(i, breath);
                float value = mixer.process(0, rain, self, 0, 0);
                pcm[i] = encode(value, i, pcm.length);
            }
        }
        return pcm;
    }

    static short encode(float value, int frame, int length) {
        if (!Float.isFinite(value)) throw new IllegalStateException("Non-finite mix");
        float fade = Math.min(1f, Math.min(frame, length - 1 - frame) / (0.08f * RATE));
        return (short) Math.round(Short.MAX_VALUE * fade * Math.clamp(value, -0.9f, 0.9f));
    }

    // At t=2 both slots are present, t=4 removes the standalone set, t=6 removes both.
    private static void selectEquipment(HeadphoneMixer mixer, Mode mode, int second) {
        boolean standalone = mode == Mode.CLEAR || (mode == Mode.SWITCH && second >= 2 && second < 4);
        boolean attached = mode == Mode.WARM || (mode == Mode.SWITCH && second >= 2 && second < 6);
        mixer.select(standalone ? HeadphoneMixer.CLEAR : null, attached ? HeadphoneMixer.WARM : null,
                HeadphoneMixer.Mute.NONE, HeadphoneMixer.Mute.NONE);
    }

    /** Independent noise streams keep the dry take identical between equipment selections. */
    private static final class Effects {
        private final Random weather = new Random(3103), contact = new Random(3101), air = new Random(3102);
        private float roof, drop, thud, scuff, hiss, airflow;
        private float heel, toe, scrape;

        float rain(float inside) {
            float noise = weather.nextFloat() * 2 - 1;
            if (weather.nextFloat() < 0.002f) drop += 0.065f;
            drop *= 0.976f;
            roof += 0.045f * (noise - roof);
            return (0.032f + drop) * ((1 - inside) * noise + (0.9f + inside) * roof);
        }

        float step(int frame, boolean wood) {
            int phase = frame % (RATE / 2);
            if (phase == RATE / 4) heel = 1;
            if (phase == RATE / 4 + RATE / 12) toe = 1;
            if (phase == RATE / 4 + RATE / 9) scrape = 1;
            float noise = contact.nextFloat() * 2 - 1;
            thud += (wood ? 0.037f : 0.017f) * (noise - thud);
            scuff += (wood ? 0.15f : 0.45f) * (noise - scuff);
            heel *= 0.99925f;
            toe *= 0.9986f;
            scrape *= 0.99948f;
            return (heel + 0.45f * toe) * (1.18f * thud + (wood ? 0.1f : 0.21f) * scuff)
                    + scrape * 0.065f * scuff;
        }

        float breath(int frame, boolean active) {
            float noise = air.nextFloat() * 2 - 1;
            hiss += 0.24f * (noise - hiss);
            airflow += 0.055f * (noise - airflow);
            if (!active) return 0;
            double phase = (frame - 4 * RATE) / (1.5 * RATE) % 1;
            boolean inhale = phase < 0.4;
            double envelope = Math.sin(Math.PI * (inhale ? phase / 0.4 : (phase - 0.4) / 0.6));
            return (float) (envelope * envelope * (inhale ? 0.13 : 0.18) * (hiss - airflow));
        }
    }

    private ListeningRoute() {}
}
