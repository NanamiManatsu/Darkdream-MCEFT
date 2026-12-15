package io.github.nanamimanatsu.mceft;

import io.github.nanamimanatsu.mceft.MapChannel.Anchor;
import io.github.nanamimanatsu.mceft.MapChannel.Start;
import io.github.nanamimanatsu.mceft.MapChannel.State;
import io.github.nanamimanatsu.mceft.environment.EnvironmentRounds;
import io.github.nanamimanatsu.mceft.environment.MapCourse.Progress;
import io.github.nanamimanatsu.mceft.environment.RaidEnvironment;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static io.github.nanamimanatsu.mceft.environment.MapCourse.Gate.*;
import static io.github.nanamimanatsu.mceft.environment.MapCourse.Phase.*;
import static org.junit.jupiter.api.Assertions.*;

class MapInboxTest {
    private final UUID session = UUID.randomUUID();
    private final UUID subscription = UUID.randomUUID();
    private final UUID raid = UUID.randomUUID();
    private final Anchor anchor = new Anchor(ResourceLocation.fromNamespaceAndPath("mceft", "test"), -3, 80, 5);
    private final MapInbox inbox = new MapInbox();
    private final RaidEnvironment timeline = RaidEnvironment.fromUnix(raid, 10, false,
            List.of(new RaidEnvironment.Keyframe(0, .8, 0, .1)));
    private final EnvironmentInbox.Reading sample = new EnvironmentInbox.Reading(subscription, timeline, 1234);

    private State snapshot(long elapsed, Progress progress) {
        return new State(session, subscription, raid, elapsed, progress == null ? null : anchor, progress);
    }

    @Test void onlySessionAndSubscriptionGoUpstream() {
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var start = new Start(session, subscription);
            Start.CODEC.encode(bytes, start);
            assertEquals(32, bytes.readableBytes());
            assertEquals(start, Start.CODEC.decode(bytes));
            for (var next : List.of(snapshot(0, new Progress(SEEK_SPAWN, null, 0)),
                    snapshot(50, new Progress(TRAVELLING, WEST, 0)),
                    snapshot(100, new Progress(COUNTDOWN, EAST, 7980)),
                    snapshot(8080, new Progress(EXTRACTED, EAST, 0)),
                    snapshot(EnvironmentRounds.DURATION_MS, new Progress(EXPIRED, null, 0)),
                    snapshot(0, null))) {
                State.CODEC.encode(bytes, next);
                assertEquals(next, State.CODEC.decode(bytes));
                assertEquals(0, bytes.readableBytes());
            }
        } finally {
            bytes.release();
        }
    }

    @Test void rejectOtherPlayersRoundsAndReplacedSubscriptions() {
        var first = snapshot(500, new Progress(TRAVELLING, WEST, 0));
        assertFalse(inbox.accept(session, sample, first));
        inbox.begin(subscription);
        assertFalse(inbox.accept(session, null, first));
        assertFalse(inbox.accept(UUID.randomUUID(), sample, first));
        assertFalse(inbox.accept(session, sample,
                new State(session, subscription, UUID.randomUUID(), 1, anchor, first.progress())));
        assertFalse(inbox.accept(session, new EnvironmentInbox.Reading(UUID.randomUUID(), timeline, 1234), first));
        assertTrue(inbox.accept(session, sample, first));
        assertFalse(inbox.accept(session, sample, first));
        var otherAnchor = new Anchor(anchor.dimension(), 100, 0, 0);
        assertFalse(inbox.accept(session, sample,
                new State(session, subscription, raid, 501, otherAnchor, first.progress())));
        inbox.begin(UUID.randomUUID());
        assertNull(inbox.state());
        assertFalse(inbox.accept(session, sample, first));
    }

    @Test void neverReopenAnEndedVisit() {
        inbox.begin(subscription);
        var held = new Progress(COUNTDOWN, WEST, 8000);
        assertTrue(inbox.accept(session, sample, snapshot(1000, held)));
        assertFalse(inbox.accept(session, sample, snapshot(995, null)));
        assertTrue(inbox.accept(session, sample, snapshot(9000, new Progress(EXTRACTED, WEST, 0))));
        assertTrue(inbox.state().ended());
        assertFalse(inbox.accept(session, sample, snapshot(9050, held)));
        inbox.clear();
        assertNull(inbox.state());
        assertNull(inbox.subscription());
    }

    @Test void rejectImpossibleDurationsAndMissingGate() {
        inbox.begin(subscription);
        assertFalse(inbox.accept(session, sample, snapshot(0, new Progress(COUNTDOWN, WEST, 8001))));
        assertThrows(IllegalArgumentException.class, () -> snapshot(0, new Progress(COUNTDOWN, WEST, 300001)));
        assertThrows(IllegalArgumentException.class, () -> snapshot(0, new Progress(COUNTDOWN, null, 55)));
        assertThrows(IllegalArgumentException.class, () -> snapshot(0, new Progress(EXTRACTED, EAST, 1)));
        assertThrows(IllegalArgumentException.class, () -> snapshot(-1, null));
        assertThrows(IllegalArgumentException.class, () -> snapshot(EnvironmentRounds.DURATION_MS + 1, null));
    }

    @Test void routeHudReflectsOnlyServerTimeAndClearsTheBarOnCancel() {
        var walking = snapshot(100, new Progress(TRAVELLING, WEST, 0));
        var hint = MapHud.describe(walking, "庭院", false, -5.5, 80, 5.5);
        assertEquals("13 格", hint.value());
        assertTrue(hint.title().contains("东门"));
        var half = snapshot(5000, new Progress(COUNTDOWN, WEST, 4000));
        var bar = MapHud.describe(half, "庭院", false, 7.5, 80, 5.5);
        assertEquals(.5f, bar.filled());
        assertEquals("4.0 秒", bar.value());
        var last = snapshot(8999, new Progress(COUNTDOWN, WEST, 1));
        assertEquals("0.1 秒", MapHud.describe(last, "庭院", false, 7.5, 80, 5.5).value());
        var cancelled = MapHud.describe(walking, "木屋", true, 1, 80, 5);
        assertTrue(cancelled.title().contains("取消"));
        assertEquals(0f, cancelled.filled());
    }
}
