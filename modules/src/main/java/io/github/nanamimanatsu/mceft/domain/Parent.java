package io.github.nanamimanatsu.mceft.domain;

import java.util.Objects;
import java.util.UUID;

/** The two namespaces stay distinct even if their UUID values coincide. */
public sealed interface Parent {
    record RootId(UUID value) implements Parent {
        public RootId { Objects.requireNonNull(value); }
    }

    record ItemId(UUID value) implements Parent {
        public ItemId { Objects.requireNonNull(value); }
    }
}
