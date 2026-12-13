package io.github.nanamimanatsu.mceft.domain;

import java.util.Objects;

public record Placement(Parent.ItemId item, Parent parent, Position position) {
    public enum Rotation { NORMAL, QUARTER_TURN }
    public sealed interface Position permits Grid, Slot {}

    public record Grid(String name, int x, int y, Rotation rotation) implements Position {
        public Grid {
            Objects.requireNonNull(rotation);
            if (name.isBlank() || x < 0 || y < 0) {
                throw new IllegalArgumentException("Invalid grid coordinates or name");
            }
        }
    }

    public record Slot(String name) implements Position {
        public Slot {
            if (name.isBlank()) throw new IllegalArgumentException("Blank slot name");
        }
    }

    public Placement {
        Objects.requireNonNull(item);
        Objects.requireNonNull(parent);
        Objects.requireNonNull(position);
        if (item.equals(parent)) throw new IllegalArgumentException("Self placement: " + item);
    }
}
