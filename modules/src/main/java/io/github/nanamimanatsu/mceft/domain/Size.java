package io.github.nanamimanatsu.mceft.domain;

/** Positive dimensions in cells, independent of the storage inside an item. */
public record Size(int width, int height) {
    public Size {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Dimensions must be positive");
        }
    }
}
