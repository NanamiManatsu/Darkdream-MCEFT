package io.github.nanamimanatsu.mceft.storage;

import com.google.gson.Gson;
import io.github.nanamimanatsu.mceft.domain.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.github.nanamimanatsu.mceft.storage.RaidStore.Action.*;
import static io.github.nanamimanatsu.mceft.storage.RaidStoreTest.*;
import static org.junit.jupiter.api.Assertions.*;

class RecoveryTest extends InventoryFixture {
    @TempDir Path temp;
    Path db;
    Path mainAssets;
    String original;

    @BeforeEach void isolate() throws IOException {
        db = temp.resolve("mceft");
        mainAssets = temp.resolve("main-project.txt");
        original = id(14) + " coins=75 items=4\n" + id(15) + " coins=28 items=2\n";
        Files.writeString(mainAssets, original);
    }

    @AfterEach void compareAssets() throws IOException {
        assertEquals(original, Files.readString(mainAssets));
    }

    private void leaveOnGround() throws IOException {
        try (var store = RaidStore.create(db, inv.snapshot())) {
            store.execute(new RaidStore.Request(A, id(17), ENTER, PA, bag(LEFT), Map.of(HOME, 2L, LEFT, 0L)));
            store.execute(new RaidStore.Request(A, id(18), MOVE, PA, bag(FLOOR), Map.of(LEFT, 1L, FLOOR, 0L)));
            assertEquals(FLOOR, store.snapshot().rootOf(CELL).id());
        }
    }

    private void settleInChild(boolean crash) throws Exception {
        leaveOnGround();
        try (var store = RaidStore.open(db)) { store.execute(pickup()); }
        var classpath = Stream.of(SettlementProcess.class, RaidStore.class, Gson.class)
                .map(c -> c.getProtectionDomain().getCodeSource().getLocation())
                .map(url -> Path.of(java.net.URI.create(url.toExternalForm())).toString())
                .collect(Collectors.joining(File.pathSeparator));
        var log = temp.resolve("worker.log");
        var child = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", classpath, SettlementProcess.class.getName(), db.toString(), PB.toString(),
                id(21).toString(), Boolean.toString(crash)).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertTrue(child.waitFor(30, TimeUnit.SECONDS), "Settlement process timed out");
            assertEquals(crash ? SettlementProcess.BEFORE_COMMIT : SettlementProcess.AFTER_COMMIT,
                    child.exitValue(), Files.readString(log));
        } finally {
            if (child.isAlive()) child.destroyForcibly().waitFor();
        }
    }

    private void checkOwner(InventorySnapshot s, Parent.RootId owner) {
        assertEquals(Set.of(BAG, CELL), s.items().keySet());
        assertEquals(s.items().keySet(), s.placements().keySet());
        assertEquals(owner, s.rootOf(BAG).id());
        assertEquals(owner, s.rootOf(CELL).id());
        assertEquals(inv.snapshot().placementOf(CELL), s.placementOf(CELL));
        assertEquals(inv.snapshot().item(CELL), s.item(CELL));
    }

    @Test void disconnectAfterExtraction() throws Exception {
        settleInChild(false);
        try (var store = RaidStore.open(db)) {
            var s = store.snapshot();
            assertEquals(Participation.State.ACTIVE, s.sessions().get(PA).state());
            assertEquals(Participation.State.EXTRACTED, s.sessions().get(PB).state());
            checkOwner(s, AWAY);
            assertEquals(List.of(BAG), store.settlement(PB).orElseThrow().items());
            // A reconnects with the pre-drop version. The stale action cannot restore the bag.
            assertThrows(IllegalArgumentException.class, () -> store.execute(new RaidStore.Request(
                    A, id(23), MOVE, PA, bag(FLOOR), Map.of(LEFT, 1L, FLOOR, 0L))));
            assertSame(s, store.snapshot());
        }
    }

    @Test void concurrentPickup() throws Exception {
        leaveOnGround();
        var a = new RaidStore.Request(A, id(19), MOVE, PA, bag(LEFT), Map.of(LEFT, 2L, FLOOR, 1L));
        var gate = new CyclicBarrier(2);
        try (var store = RaidStore.open(db); var pool = Executors.newFixedThreadPool(2)) {
            var jobs = Stream.of(a, pickup()).<Callable<Boolean>>map(command -> () -> {
                gate.await(5, TimeUnit.SECONDS);
                try { store.execute(command); return true; }
                catch (ConcurrentModificationException stale) { return false; }
            }).toList();
            var results = pool.invokeAll(jobs);
            assertNotEquals(results.get(0).get(), results.get(1).get());
        }
        try (var store = RaidStore.open(db)) {
            var s = store.snapshot();
            assertEquals(2, s.root(FLOOR).version());
            assertTrue(Set.of(LEFT, RIGHT).contains(s.rootOf(BAG).id()));
            checkOwner(s, s.rootOf(BAG).id());
        }
    }

    @Test void rejectNestedMoves() throws IOException {
        var inner = catalog.create("mceft:canvas_pack", 1, OptionalInt.empty());
        inv.add(inner, BAG, grid(1, 0), 2);
        try (var store = RaidStore.create(db, inv.snapshot())) {
            store.execute(new RaidStore.Request(A, id(17), ENTER, PA, bag(LEFT), Map.of(HOME, 3L, LEFT, 0L)));
            var saved = Files.readAllBytes(db.resolve("inventory.v1"));
            var before = store.snapshot();
            var small = new Placement(inner.id(), BAG, new Placement.Grid("side", 0, 0, Placement.Rotation.NORMAL));
            for (var target : List.of(small, bag(inner.id()))) {
                assertThrows(IllegalArgumentException.class, () -> store.execute(
                        new RaidStore.Request(A, id(18), MOVE, PA, target, Map.of(LEFT, 1L))));
                assertSame(before, store.snapshot());
                assertArrayEquals(saved, Files.readAllBytes(db.resolve("inventory.v1")));
            }
        }
    }

    @Test void lostResponse() throws Exception {
        settleInChild(false);
        try (var store = RaidStore.open(db)) {
            var first = store.settlement(PB).orElseThrow();
            assertEquals(id(21), first.originalRequest());
            assertEquals(first, store.execute(extract(21)));
            assertEquals(first, store.execute(extract(22)));
        }
        try (var store = RaidStore.open(db)) {
            assertEquals(1, store.snapshot().root(AWAY).version());
            assertEquals(id(21), store.execute(extract(22)).originalRequest());
            checkOwner(store.snapshot(), AWAY);
        }
    }

    @Test void crashBeforeCommit() throws Exception {
        settleInChild(true);
        try (var files = Files.list(db)) {
            var partial = files.filter(p -> p.toString().endsWith(".tmp")).findFirst().orElseThrow();
            assertTrue(Files.readString(partial).contains("EXTRACTED"));
        }
        try (var store = RaidStore.open(db)) {
            checkOwner(store.snapshot(), RIGHT);
            assertTrue(store.settlement(PB).isEmpty());
            assertEquals(Participation.State.ACTIVE, store.snapshot().sessions().get(PB).state());
            store.execute(extract(21));
        }
        try (var store = RaidStore.open(db)) {
            checkOwner(store.snapshot(), AWAY);
            assertEquals(1, store.snapshot().root(AWAY).version());
            assertEquals(id(21), store.settlement(PB).orElseThrow().originalRequest());
        }
    }

    @Test void raidIsolation() throws IOException {
        var second = catalog.create("mceft:canvas_pack", 1, OptionalInt.empty());
        inv.add(second, OTHER, grid(0, 0), 0);
        leaveOnGround();
        try (var store = RaidStore.open(db)) {
            assertThrows(IllegalArgumentException.class, () -> store.execute(new RaidStore.Request(B, id(24), MOVE,
                    PB, new Placement(second.id(), RIGHT, grid(0, 0)), Map.of(OTHER, 1L, RIGHT, 0L))));
            store.execute(pickup());
        }
        try (var store = RaidStore.open(db)) {
            var s = store.snapshot();
            assertFalse(s.placements().values().stream().anyMatch(p -> p.parent().equals(FLOOR)));
            assertEquals(inv.snapshot().root(OTHER), s.root(OTHER));
            assertEquals(inv.snapshot().placementOf(second.id()), s.placementOf(second.id()));
            assertEquals(second, s.item(second.id()));
            assertEquals(RIGHT, s.rootOf(CELL).id());
        }
    }
}
