package io.github.nanamimanatsu.mceft.domain;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class InventoryTest extends InventoryFixture {
    @Test void resourceAndWearAreIndependentAndCannotBeResetByMoving() {
        var flask = catalog.create("mceft:flask", 1, OptionalInt.empty());
        var id = flask.id();
        inv.add(flask, BAG, grid(1, 0), 2);
        inv.spend(A, id, 15, 7, 3);
        assertEquals(3, inv.snapshot().item(BAG).version());
        inv.move(A, new Placement(id, HOME, grid(2, 0)), Map.of(HOME, 4L));
        var before = inv.snapshot();
        assertEquals(45, before.item(id).remaining());
        assertEquals(93, before.item(id).durability());
        assertThrows(IllegalArgumentException.class, () -> inv.spend(B, id, 1, 0, 5));
        assertThrows(IllegalArgumentException.class, () -> inv.spend(A, id, 1, 94, 5));
        assertSame(before, inv.snapshot());
        inv.spend(A, id, 0, 93, 5);
        assertThrows(IllegalArgumentException.class, () -> inv.spend(A, id, 1, 0, 6));
        assertEquals(45, inv.snapshot().item(id).remaining());
    }

    @Test void handoff() {
        var cell = inv.snapshot().placementOf(CELL);
        drop();
        assertEquals(FLOOR, inv.snapshot().rootOf(CELL).id());
        inv.move(B, bag(RIGHT), Map.of(FLOOR, 1L, RIGHT, 0L));
        inv.transfer(B, bag(AWAY), Map.of(RIGHT, 1L, AWAY, 0L));
        var s = inv.snapshot();
        assertEquals(AWAY, s.rootOf(CELL).id());
        assertEquals(cell, s.placementOf(CELL));
        assertEquals(0, s.item(CELL).version());
        assertEquals(5, s.item(BAG).version());
        assertEquals(2, s.items().size());
    }

    @Test void race() throws Exception {
        drop();
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var attempts = pool.invokeAll(List.<Callable<Void>>of(
                    () -> { barrier.await(5, TimeUnit.SECONDS); inv.move(A, bag(LEFT), Map.of(FLOOR, 1L, LEFT, 2L)); return null; },
                    () -> { barrier.await(5, TimeUnit.SECONDS); inv.move(B, bag(RIGHT), Map.of(FLOOR, 1L, RIGHT, 0L)); return null; }));
            int conflicts = 0;
            for (var attempt : attempts) {
                try { attempt.get(); }
                catch (ExecutionException ex) {
                    assertInstanceOf(ConcurrentModificationException.class, ex.getCause());
                    conflicts++;
                }
            }
            assertEquals(1, conflicts);
        }
        assertEquals(2, inv.snapshot().root(FLOOR).version());
        assertTrue(Set.of(LEFT, RIGHT).contains(inv.snapshot().rootOf(CELL).id()));
    }

    @Test void failedMovesPreserveSnapshot() {
        var nested = catalog.create("mceft:canvas_pack", 1, OptionalInt.empty());
        inv.add(nested, BAG, grid(1, 0), 2);
        var before = inv.snapshot();
        var v = Map.of(HOME, 3L);
        assertThrows(IllegalArgumentException.class, () -> inv.move(A, bag(nested.id()), v));
        assertThrows(IllegalArgumentException.class, () -> inv.move(A, new Placement(nested.id(), BAG,
                new Placement.Grid("side", 0, 0, Placement.Rotation.NORMAL)), v));
        assertThrows(IllegalArgumentException.class, () -> inv.remove(BAG, 3));
        assertThrows(IllegalArgumentException.class, () -> inv.add(nested, HOME, grid(2, 0), 3));
        assertThrows(ConcurrentModificationException.class, () -> inv.remove(CELL, 2));
        assertSame(before, inv.snapshot());
        inv.remove(CELL, 3);
        assertFalse(inv.snapshot().items().containsKey(CELL));
    }

    @Test void fitAndRotate() {
        var s = inv.snapshot();
        var rotated = s.firstFit(s.item(BAG), HOME, "wide");
        assertEquals(Placement.Rotation.QUARTER_TURN, rotated.rotation());
        assertEquals(grid(1, 0), s.firstFit(s.item(BAG), BAG, "main"));
        assertThrows(IllegalArgumentException.class, () -> s.firstFit(s.item(BAG), BAG, "side"));
        inv.move(A, new Placement(BAG, HOME, rotated), Map.of(HOME, 2L));
        assertEquals(rotated, inv.snapshot().placementOf(BAG).position());
        assertEquals(3, inv.snapshot().root(HOME).version());
    }

    @Test void restrictRoutes() {
        assertThrows(IllegalArgumentException.class, () -> inv.move(A, bag(LEFT), Map.of(HOME, 2L, LEFT, 0L)));
        assertThrows(IllegalArgumentException.class, () -> inv.transfer(B, bag(LEFT), Map.of(HOME, 2L, LEFT, 0L)));
        drop();
        assertThrows(IllegalArgumentException.class, () -> inv.move(A, bag(RIGHT), Map.of(FLOOR, 1L, RIGHT, 0L)));
        inv.move(B, bag(RIGHT), Map.of(FLOOR, 1L, RIGHT, 0L));
        assertThrows(IllegalArgumentException.class, () -> inv.move(B, bag(OTHER), Map.of(RIGHT, 1L, OTHER, 0L)));
    }

    @Test void conserveStacks() {
        var beads = catalog.create("mceft:ceramic_bead", 8, OptionalInt.empty());
        inv.add(beads, BAG, grid(1, 0), 2);
        var part = inv.split(A, beads.id(), 3, HOME, grid(2, 0), Map.of(HOME, 3L));
        assertEquals(5, inv.snapshot().item(beads.id()).quantity());
        assertEquals(3, inv.snapshot().item(part).quantity());
        inv.merge(A, part, beads.id(), Map.of(HOME, 4L));
        assertFalse(inv.snapshot().items().containsKey(part));
        assertEquals(8, inv.snapshot().item(beads.id()).quantity());
        var more = catalog.create("mceft:ceramic_bead", 5, OptionalInt.empty());
        inv.add(more, HOME, grid(2, 0), 5);
        var before = inv.snapshot();
        assertThrows(IllegalArgumentException.class, () -> inv.merge(A, more.id(), beads.id(), Map.of(HOME, 6L)));
        assertThrows(IllegalArgumentException.class, () -> inv.split(A, more.id(), 2, HOME, grid(0, 0), Map.of(HOME, 6L)));
        assertSame(before, inv.snapshot());
    }
}
