package io.github.nanamimanatsu.mceft.audio;

import io.github.nanamimanatsu.mceft.audio.ListeningRoute.Mode;
import io.github.nanamimanatsu.mceft.audio.output.AudioOutput;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class PreviewPlayerTest {
    private static final class Sink implements AudioOutput {
        volatile int plays, closes;
        volatile boolean paused, playing;
        volatile float gain;
        volatile Thread owner;

        @Override public void play(short[] data, int rate) {
            owner = Thread.currentThread();
            playing = true;
            plays++;
        }
        @Override public boolean playing() { return playing; }
        @Override public void gain(float value) { gain = value; }
        @Override public void pause(boolean value) { paused = value; }
        @Override public void close() { playing = false; closes++; }
    }

    private static void await(BooleanSupplier ready) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!ready.getAsBoolean() && System.nanoTime() < end) Thread.sleep(5);
        assertTrue(ready.getAsBoolean(), "timed out");
    }

    @Test void pauseMuteReplacementAndExitReleaseEveryOutput() throws Exception {
        Sink a = new Sink(), b = new Sink();
        var p = new PreviewPlayer(device -> device.equals("a") ? a : b, mode -> new short[1]);
        try {
            p.start(Mode.NORMAL, "a", 0.25f, false);
            await(() -> a.plays == 1);
            assertNotSame(Thread.currentThread(), a.owner);
            assertEquals(.25f, a.gain);
            p.update(0, true);
            await(() -> a.paused && a.gain == 0);
            p.update(2, false);
            await(() -> !a.paused && a.gain == 1);
            p.start(Mode.CLEAR, "b", .4f, true);
            await(() -> b.plays == 1);
            assertEquals(1, a.closes);
            assertTrue(b.paused);
            assertEquals(.4f, b.gain);
        } finally {
            p.stop();
        }
        await(() -> !p.active());
        assertEquals(1, b.closes);
        assertNull(p.takeFailure());
    }

    @Test void exitDuringRenderDiscardsBothCurrentAndQueuedClip() throws Exception {
        CountDownLatch started = new CountDownLatch(1), finish = new CountDownLatch(1);
        AtomicInteger opens = new AtomicInteger();
        var p = new PreviewPlayer(device -> { opens.incrementAndGet(); return new Sink(); }, mode -> {
            started.countDown();
            try {
                if (!finish.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
            } catch (InterruptedException ex) { throw new IllegalStateException(ex); }
            return new short[1];
        });
        p.start(Mode.NORMAL, "", 1, false);
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS));
            p.start(Mode.CLEAR, "", 1, false);
            p.start(Mode.WARM, "", 1, false);
            p.stop();
        } finally {
            finish.countDown();
        }
        await(() -> !p.active());
        assertEquals(0, opens.get());
        assertNull(p.takeFailure());
    }

    @Test void unavailableBackendDoesNotFallBackOrPoisonRetry() throws Exception {
        Sink sink = new Sink();
        var p = new PreviewPlayer(device -> {
            if (device.isEmpty()) throw new UnsatisfiedLinkError("mock failure");
            return sink;
        }, mode -> new short[1]);
        p.start(Mode.WARM, "", 1, false);
        await(() -> !p.active());
        assertInstanceOf(UnsatisfiedLinkError.class, p.takeFailure());
        assertNull(p.takeFailure());
        p.start(Mode.CLEAR, "other", Float.NaN, false);
        try {
            await(() -> sink.plays == 1);
            assertEquals(0, sink.gain);
            sink.playing = false;
            await(() -> !p.active());
            assertEquals(1, sink.closes);
            assertNull(p.takeFailure());
        } finally {
            p.stop();
        }
    }
}
