package io.github.nanamimanatsu.mceft.audio.output;

import java.nio.IntBuffer;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;
import org.lwjgl.openal.ALCapabilities;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.ALC10.*;
import static org.lwjgl.openal.EXTThreadLocalContext.*;
import static org.lwjgl.openal.EnumerateAllExt.ALC_ALL_DEVICES_SPECIFIER;

/** A single reusable mono source in a context private to the calling audio worker. */
public final class OpenAlOutput implements AudioOutput {
    private final Thread owner = Thread.currentThread();
    private final ALCCapabilities previous = ALC.getCapabilities();
    private long device;
    private long context;
    private ALCapabilities capabilities;
    private int source;
    private int buffer;
    private boolean paused;
    private boolean pending;

    public OpenAlOutput() {
        this("");
    }

    public OpenAlOutput(String deviceName) {
        device = alcOpenDevice(deviceName.isEmpty() ? null : deviceName);
        require(device != 0, "OpenAL output unavailable");
        try {
            var alc = ALC.createCapabilities(device);
            require(alc.ALC_EXT_thread_local_context, "OpenAL thread-local contexts unavailable");
            require(alcGetThreadContext() == 0, "Audio worker already has a context");
            if (!deviceName.isEmpty()) {
                require(alc.ALC_ENUMERATE_ALL_EXT
                        && deviceName.equals(alcGetString(device, ALC_ALL_DEVICES_SPECIFIER)),
                        "OpenAL output does not match the selected device");
            }
            context = alcCreateContext(device, (IntBuffer) null);
            require(context != 0, "Cannot create OpenAL context");
            // LWJGL chooses process-wide AL capabilities if the thread has no native binding.
            require(alcSetThreadContext(context) && alcGetThreadContext() == context,
                    "Cannot bind thread-local OpenAL context");
            capabilities = AL.createCapabilities(alc);
            buffer = alGenBuffers();
            source = alGenSources();
            alSourcef(source, AL_GAIN, 0f);
            checkError();
        } catch (RuntimeException | Error failure) {
            try {
                close();
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    @Override public void play(short[] monoPcm, int rate) {
        checkContext();
        if (monoPcm.length == 0 || rate <= 0) throw new IllegalArgumentException("Invalid mono PCM");
        alSourceStop(source);
        alSourcei(source, AL_BUFFER, 0);
        alBufferData(buffer, AL_FORMAT_MONO16, monoPcm, rate);
        alSourcei(source, AL_BUFFER, buffer);
        checkError();
        pending = paused;
        if (!pending) {
            alSourcePlay(source);
            checkError();
        }
    }

    @Override public boolean playing() {
        checkContext();
        int state = alGetSourcei(source, AL_SOURCE_STATE);
        checkError();
        return pending || state == AL_PLAYING || state == AL_PAUSED;
    }

    @Override public void gain(float value) {
        checkContext();
        if (!(value >= 0f && value <= 1f)) throw new IllegalArgumentException("Invalid output gain");
        alSourcef(source, AL_GAIN, value);
        checkError();
    }

    @Override public void pause(boolean paused) {
        checkContext();
        if (this.paused == paused) return;
        if (paused) {
            alSourcePause(source);
        } else if (playing()) {
            alSourcePlay(source);
            pending = false;
        }
        checkError();
        this.paused = paused;
    }

    private void checkContext() {
        require(Thread.currentThread() == owner && device != 0 && alcGetThreadContext() == context
                && AL.getCapabilities() == capabilities, "OpenAL context unavailable on this thread");
    }

    private static void checkError() {
        int error = alGetError();
        if (error != AL_NO_ERROR) throw new IllegalStateException("OpenAL error " + error);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    @Override public void close() {
        if (device == 0) return;
        require(Thread.currentThread() == owner, "OpenAL output closed by a different thread");
        try {
            if (context != 0 && alcGetThreadContext() == context) {
                try {
                    if (source != 0) {
                        alSourceStop(source);
                        alDeleteSources(source);
                    }
                    if (buffer != 0) alDeleteBuffers(buffer);
                    if (capabilities != null) checkError();
                } finally {
                    AL.setCurrentThread(null);
                    require(alcSetThreadContext(0), "OpenAL thread detach failed");
                }
            }
        } finally {
            try {
                if (context != 0) alcDestroyContext(context);
                require(alcCloseDevice(device), "OpenAL output close failed");
            } finally {
                ALC.setCapabilities(previous);
                device = 0;
            }
        }
    }
}
