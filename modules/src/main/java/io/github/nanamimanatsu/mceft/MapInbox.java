package io.github.nanamimanatsu.mceft;

import java.util.UUID;

/** The route shares the environment subscription and never changes its clock. */
final class MapInbox {
    private UUID subscription;
    private MapChannel.State state;

    void begin(UUID subscription) {
        this.subscription = subscription;
        state = null;
    }

    boolean accept(UUID session, EnvironmentInbox.Reading reading, MapChannel.State packet) {
        if (reading == null || !packet.session().equals(session) || !packet.subscription().equals(subscription)
                || !reading.subscription().equals(subscription) || !reading.weather().raidId().equals(packet.raid())) {
            return false;
        }
        if (state != null && (state.ended() || packet.elapsedMs() <= state.elapsedMs()
                || packet.anchor() != null && !packet.anchor().equals(state.anchor()))) return false;
        state = packet;
        return true;
    }

    UUID subscription() { return subscription; }
    MapChannel.State state() { return state; }
    void clear() { begin(null); }
}
