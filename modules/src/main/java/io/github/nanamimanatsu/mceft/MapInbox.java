package io.github.nanamimanatsu.mceft;

import io.github.nanamimanatsu.mceft.environment.RouteLayout;

import java.util.UUID;

/** The route shares the environment subscription and never changes its clock. */
final class MapInbox {
    private UUID subscription;
    private MapChannel.State state;
    private String name;
    private RouteLayout layout;
    private MapChannel.Anchor expectedAnchor;
    private UUID layoutRaid;

    void begin(UUID subscription) { begin(subscription, ""); }

    void begin(UUID subscription, String name) {
        this.name = name;
        layout = name.isEmpty() ? RouteLayout.demo() : null;
        expectedAnchor = null;
        layoutRaid = null;
        this.subscription = subscription;
        state = null;
    }

    boolean accept(UUID session, EnvironmentInbox.Reading reading, MapChannel.Layout packet) {
        if (reading == null || layout != null || state != null || !packet.name().equals(name)
                || !packet.session().equals(session) || !packet.subscription().equals(subscription)
                || !reading.subscription().equals(subscription) || !reading.weather().raidId().equals(packet.raid())) {
            return false;
        }
        layout = RouteLayout.compile(packet.layout());
        expectedAnchor = MapChannel.Anchor.absolute(packet.layout());
        layoutRaid = packet.raid();
        return true;
    }

    boolean accept(UUID session, EnvironmentInbox.Reading reading, MapChannel.State packet) {
        if (reading == null || !packet.session().equals(session) || !packet.subscription().equals(subscription)
                || !reading.subscription().equals(subscription) || !reading.weather().raidId().equals(packet.raid())) {
            return false;
        }
        if (state != null && (state.ended() || packet.elapsedMs() <= state.elapsedMs()
                || packet.anchor() != null && !packet.anchor().equals(state.anchor()))) return false;
        if (layoutRaid != null && !layoutRaid.equals(packet.raid())) return false;
        if (packet.anchor() != null) {
            if (layout == null || expectedAnchor != null && !expectedAnchor.equals(packet.anchor())) return false;
            var progress = packet.progress();
            if (progress.remainingMs() > 0 && progress.remainingMs() > layout.gate(progress.exit()).holdMs()) return false;
        }
        state = packet;
        return true;
    }

    UUID subscription() { return subscription; }
    RouteLayout layout() { return layout; }
    boolean named() { return expectedAnchor != null; }
    MapChannel.State state() { return state; }
    void clear() { begin(null); }
}
