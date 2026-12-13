package io.github.nanamimanatsu.mceft.domain;

import java.util.Objects;
import java.util.OptionalInt;

public record ItemInstance(Parent.ItemId id, ItemTemplate template, int quantity,
                           OptionalInt chargePercent, long version) {
    public ItemInstance {
        Objects.requireNonNull(id);
        Objects.requireNonNull(template);
        Objects.requireNonNull(chargePercent);
        if (quantity < 1 || quantity > template.maxStack() || version < 0) {
            throw new IllegalArgumentException("Invalid quantity or version: " + id);
        }
        if (chargePercent.isPresent() && (chargePercent.getAsInt() < 0 || chargePercent.getAsInt() > 100)) {
            throw new IllegalArgumentException("Charge outside 0..100: " + id);
        }
    }
}
