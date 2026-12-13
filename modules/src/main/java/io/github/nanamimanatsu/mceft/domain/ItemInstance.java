package io.github.nanamimanatsu.mceft.domain;

import java.util.Objects;
import java.util.OptionalInt;

public record ItemInstance(Parent.ItemId id, ItemTemplate template, int quantity,
                           OptionalInt chargePercent, long version, int remaining, int durability) {
    public ItemInstance(Parent.ItemId id, ItemTemplate template, int quantity,
                        OptionalInt chargePercent, long version) {
        this(id, template, quantity, chargePercent, version, template.capacity(), template.maxDurability());
    }

    public ItemInstance {
        Objects.requireNonNull(id);
        Objects.requireNonNull(template);
        Objects.requireNonNull(chargePercent);
        if (remaining < 0 || remaining > template.capacity() || durability < 0 || durability > template.maxDurability()) {
            throw new IllegalArgumentException("Resource or durability outside limits: " + id);
        }
        if (quantity < 1 || quantity > template.maxStack() || version < 0) {
            throw new IllegalArgumentException("Invalid quantity or version: " + id);
        }
        if (chargePercent.isPresent() && (chargePercent.getAsInt() < 0 || chargePercent.getAsInt() > 100)) {
            throw new IllegalArgumentException("Charge outside 0..100: " + id);
        }
    }
}
