package io.github.nanamimanatsu.mceft.storage;

import io.github.nanamimanatsu.mceft.domain.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.*;
import java.util.*;

import static io.github.nanamimanatsu.mceft.storage.RaidStore.Action.*;
import static org.junit.jupiter.api.Assertions.*;

class RaidStoreTest extends InventoryFixture {
    @TempDir Path temp;
    Path dir() { return temp.resolve("db"); }

    static RaidStore.Request pickup() {
        return new RaidStore.Request(B, id(20), MOVE, PB, bag(RIGHT), Map.of(FLOOR, 1L, RIGHT, 0L));
    }

    static RaidStore.Request extract(int n) {
        return new RaidStore.Request(B, id(n), EXTRACT, PB, null, Map.of(RIGHT, 1L, AWAY, 0L));
    }

    @Test void recoverAndRetry() throws IOException {
        drop();
        RaidStore.Result result;
        try (var store = RaidStore.create(dir(), inv.snapshot())) {
            store.execute(pickup());
            result = store.execute(extract(21));
        }
        try (var store = RaidStore.open(dir())) {
            var before = store.snapshot();
            assertEquals(result, store.execute(extract(21)));
            assertEquals(result, store.execute(extract(22)));
            assertThrows(IllegalArgumentException.class, () -> store.execute(extract(20)));
            assertEquals(AWAY, before.rootOf(CELL).id());
            assertEquals(72, before.item(CELL).chargePercent().orElseThrow());
            assertEquals(Participation.State.EXTRACTED, before.sessions().get(PB).state());
            assertFalse(before.roots().containsKey(RIGHT));
            assertSame(before, store.snapshot());
        }
    }

    @Test void refuseCorruptionAndSecondWriter() throws IOException {
        try (var store = RaidStore.create(dir(), inv.snapshot())) {
            assertEquals(2, store.snapshot().items().size());
            assertThrows(OverlappingFileLockException.class, () -> RaidStore.open(dir()));
        }
        Files.writeString(dir().resolve("inventory.v1"), "truncated");
        assertThrows(IOException.class, () -> RaidStore.open(dir()));
        assertThrows(FileAlreadyExistsException.class, () -> RaidStore.create(dir(), inv.snapshot()));
    }

    @Test void failedWriteDoesNotPublish() throws IOException {
        drop();
        try (var store = RaidStore.create(dir(), inv.snapshot())) { store.execute(pickup()); }
        try (var store = new RaidStore(dir(), null, () -> { throw new IllegalStateException("fault"); })) {
            var initial = store.snapshot();
            assertThrows(IllegalStateException.class, () -> store.execute(extract(21)));
            assertSame(initial, store.snapshot());
        }
        try (var store = RaidStore.open(dir())) {
            assertEquals(RIGHT, store.snapshot().rootOf(CELL).id());
            assertTrue(store.settlement(PB).isEmpty());
        }
    }

    @Test void fullStashRejectsWholeSettlement() throws IOException {
        drop();
        var pack = catalog.create("mceft:canvas_pack", 1, OptionalInt.empty());
        inv.add(pack, AWAY, grid(1, 0), 0);
        try (var store = RaidStore.create(dir(), inv.snapshot())) {
            store.execute(pickup());
            var before = store.snapshot();
            assertThrows(IllegalArgumentException.class, () -> store.execute(new RaidStore.Request(
                    B, id(21), EXTRACT, PB, null, Map.of(RIGHT, 1L, AWAY, 1L))));
            assertSame(before, store.snapshot());
            assertTrue(store.settlement(PB).isEmpty());
        }
    }
}
