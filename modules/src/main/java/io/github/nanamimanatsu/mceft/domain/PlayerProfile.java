package io.github.nanamimanatsu.mceft.domain;

import java.util.Objects;
import java.util.UUID;

public record PlayerProfile(UUID profileId, UUID playerId, Parent.RootId stashId) {
    public PlayerProfile {
        Objects.requireNonNull(profileId);
        Objects.requireNonNull(playerId);
        Objects.requireNonNull(stashId);
    }
}
