package io.github.nanamimanatsu.mceft.domain;

import io.github.nanamimanatsu.mceft.catalog.ItemCatalog;
import io.github.nanamimanatsu.mceft.domain.Parent.ItemId;
import io.github.nanamimanatsu.mceft.domain.Parent.RootId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

public class InventoryFixture {
    protected static UUID id(int n) { return new UUID(0, n); }
    protected static RootId root(int n) { return new RootId(id(n)); }
    protected static final UUID A = id(1), B = id(2), RAID = id(3), PA = id(4), PB = id(5);
    protected static final RootId HOME = root(6), AWAY = root(7), LEFT = root(8), RIGHT = root(9),
            FLOOR = root(10), OTHER = root(11);
    protected static final ItemId BAG = new ItemId(id(12)), CELL = new ItemId(id(13));
    protected static final Layout AREA = new Layout(Map.of("main", new Size(4, 3), "wide", new Size(3, 2)), Set.of());
    protected Inventory inv;
    protected ItemCatalog catalog;

    protected static Placement.Grid grid(int x, int y) {
        return new Placement.Grid("main", x, y, Placement.Rotation.NORMAL);
    }

    protected static Placement bag(Parent parent) { return new Placement(BAG, parent, grid(0, 0)); }

    @BeforeEach
    void prepare(@TempDir Path dir) throws IOException {
        catalog = ItemCatalog.load(dir);
        inv = new Inventory(new InventorySnapshot(
                List.of(new PlayerProfile(A, id(14), HOME), new PlayerProfile(B, id(15), AWAY)),
                List.of(new Participation(PA, RAID, A, Participation.State.ACTIVE),
                        new Participation(PB, RAID, B, Participation.State.ACTIVE)),
                List.of(new InventoryRoot(HOME, new InventoryRoot.Stash(A), AREA, 0),
                        new InventoryRoot(AWAY, new InventoryRoot.Stash(B), AREA, 0),
                        new InventoryRoot(LEFT, new InventoryRoot.Carried(PA), AREA, 0),
                        new InventoryRoot(RIGHT, new InventoryRoot.Carried(PB), AREA, 0),
                        new InventoryRoot(FLOOR, new InventoryRoot.Ground(RAID), AREA, 0),
                        new InventoryRoot(OTHER, new InventoryRoot.Ground(id(16)), AREA, 0)),
                List.of(), List.of()));
        inv.add(new ItemInstance(BAG, catalog.latest("mceft:canvas_pack").orElseThrow(), 1,
                OptionalInt.empty(), 0), HOME, grid(0, 0), 0);
        inv.add(new ItemInstance(CELL, catalog.latest("mceft:cell").orElseThrow(), 1,
                OptionalInt.of(72), 0), BAG, grid(0, 0), 1);
    }

    protected void drop() {
        inv.transfer(A, bag(LEFT), Map.of(HOME, 2L, LEFT, 0L));
        inv.move(A, bag(FLOOR), Map.of(LEFT, 1L, FLOOR, 0L));
    }
}
