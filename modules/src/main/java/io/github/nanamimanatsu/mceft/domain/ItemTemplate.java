package io.github.nanamimanatsu.mceft.domain;

import java.util.Objects;

public record ItemTemplate(String key, int revision, Size size, int weightGrams,
                           int maxStack, boolean rotatable, Layout layout, int capacity, int maxDurability) {
    public ItemTemplate(String key, int revision, Size size, int weightGrams,
                        int maxStack, boolean rotatable, Layout layout) {
        this(key, revision, size, weightGrams, maxStack, rotatable, layout, 0, 0);
    }

    public ItemTemplate {
        Objects.requireNonNull(size);
        Objects.requireNonNull(layout);
        if (!key.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || revision < 1) {
            throw new IllegalArgumentException("Invalid template key or revision: " + key);
        }
        if (weightGrams < 0 || maxStack < 1 || capacity < 0 || maxDurability < 0
                || ((!layout.isEmpty() || capacity > 0 || maxDurability > 0) && maxStack != 1)) {
            throw new IllegalArgumentException("Invalid weight or stack limit: " + key);
        }
    }

    public Size footprint(Placement.Rotation rotation) {
        return switch (rotation) {
            case NORMAL -> size;
            case QUARTER_TURN -> {
                if (!rotatable) throw new IllegalArgumentException("Rotation disabled: " + key);
                yield new Size(size.height(), size.width());
            }
        };
    }
}
