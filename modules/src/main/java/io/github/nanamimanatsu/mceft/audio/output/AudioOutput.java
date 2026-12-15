package io.github.nanamimanatsu.mceft.audio.output;

/** Owned by one audio thread. Paused playback is still active. */
public interface AudioOutput extends AutoCloseable {
    void play(short[] monoPcm, int rate);
    boolean playing();
    void gain(float value);
    void pause(boolean paused);
    @Override void close();
}
