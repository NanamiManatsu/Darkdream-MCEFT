package io.github.nanamimanatsu.mceft.domain;

import java.util.Objects;
import java.util.UUID;

public record Participation(UUID id, UUID raidId, UUID profileId, State state) {
    public enum State { ACTIVE, EXTRACTED, FAILED }

    public Participation {
        Objects.requireNonNull(id);
        Objects.requireNonNull(raidId);
        Objects.requireNonNull(profileId);
        Objects.requireNonNull(state);
    }
}
