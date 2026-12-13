package io.github.nanamimanatsu.mceft.domain;

import java.util.Objects;
import java.util.UUID;

public record InventoryRoot(Parent.RootId id, Scope scope, Layout layout, long version) {
    public sealed interface Scope permits Stash, Carried, Ground {}

    public record Stash(UUID profileId) implements Scope {
        public Stash { Objects.requireNonNull(profileId); }
    }

    public record Carried(UUID participationId) implements Scope {
        public Carried { Objects.requireNonNull(participationId); }
    }

    public record Ground(UUID raidId) implements Scope {
        public Ground { Objects.requireNonNull(raidId); }
    }

    public InventoryRoot {
        Objects.requireNonNull(id);
        Objects.requireNonNull(scope);
        Objects.requireNonNull(layout);
        if (version < 0 || layout.isEmpty()) {
            throw new IllegalArgumentException("Root requires a layout and non-negative version");
        }
    }
}
