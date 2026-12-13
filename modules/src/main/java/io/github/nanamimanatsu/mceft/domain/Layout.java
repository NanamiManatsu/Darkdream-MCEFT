package io.github.nanamimanatsu.mceft.domain;

import java.util.Map;
import java.util.Set;

public record Layout(Map<String, Size> grids, Set<String> slots) {
    public static final Layout EMPTY = new Layout(Map.of(), Set.of());

    public Layout {
        grids = Map.copyOf(grids);
        slots = Set.copyOf(slots);
        for (String name : grids.keySet()) {
            if (name.isBlank() || slots.contains(name)) {
                throw new IllegalArgumentException("Invalid grid name: " + name);
            }
        }
        if (slots.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("Blank slot name");
        }
    }

    public boolean isEmpty() {
        return grids.isEmpty() && slots.isEmpty();
    }
}
