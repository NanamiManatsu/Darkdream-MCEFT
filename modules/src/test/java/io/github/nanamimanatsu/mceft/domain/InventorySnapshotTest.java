package io.github.nanamimanatsu.mceft.domain;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static io.github.nanamimanatsu.mceft.domain.Placement.Rotation.NORMAL;
import static io.github.nanamimanatsu.mceft.domain.Placement.Rotation.QUARTER_TURN;
import static org.junit.jupiter.api.Assertions.*;

class InventorySnapshotTest {
    private static UUID id(int n) { return new UUID(0, n); }

    private static Map<String, ItemTemplate> loadSamples() {
        var stream = InventorySnapshotTest.class.getResourceAsStream("/mceft/items.json");
        try (var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            return Arrays.stream(new Gson().fromJson(reader, ItemTemplate[].class))
                    .collect(Collectors.toUnmodifiableMap(ItemTemplate::key, t -> t));
        } catch (java.io.IOException ex) {
            throw new AssertionError(ex);
        }
    }

    private static final Map<String, ItemTemplate> SAMPLES = loadSamples();
    private final PlayerProfile a = new PlayerProfile(id(1), id(2), new Parent.RootId(id(3)));
    private final PlayerProfile b = new PlayerProfile(id(4), id(5), new Parent.RootId(id(6)));
    private final Participation session = new Participation(id(7), id(8), a.profileId(), Participation.State.ACTIVE);
    private final Participation second = new Participation(id(17), session.raidId(), b.profileId(), Participation.State.ACTIVE);
    private final Layout layout = new Layout(Map.of("main", new Size(4, 3)), Set.of("back"));
    private final InventoryRoot stashA = new InventoryRoot(a.stashId(), new InventoryRoot.Stash(a.profileId()), layout, 0);
    private final InventoryRoot stashB = new InventoryRoot(b.stashId(), new InventoryRoot.Stash(b.profileId()), layout, 0);
    private final InventoryRoot carried = new InventoryRoot(new Parent.RootId(id(9)), new InventoryRoot.Carried(session.id()), layout, 0);
    private final InventoryRoot ground = new InventoryRoot(new Parent.RootId(id(10)), new InventoryRoot.Ground(session.raidId()), layout, 0);
    private final InventoryRoot carriedB = new InventoryRoot(new Parent.RootId(id(18)), new InventoryRoot.Carried(second.id()), layout, 0);
    private final ItemTemplate pack = SAMPLES.get("mceft:canvas_pack");
    private final ItemTemplate cell = SAMPLES.get("mceft:cell");
    private final ItemTemplate bead = SAMPLES.get("mceft:ceramic_bead");
    private final ItemInstance bag = make(11, pack, 1);
    private final ItemInstance battery = new ItemInstance(new Parent.ItemId(id(12)), cell, 1, OptionalInt.of(65), 0);
    private final ItemInstance beads = make(13, bead, 10);

    private ItemInstance make(int n, ItemTemplate template, int count) {
        return new ItemInstance(new Parent.ItemId(id(n)), template, count, OptionalInt.empty(), 0);
    }

    private Placement at(ItemInstance item, Parent parent, int x, int y) {
        return new Placement(item.id(), parent, new Placement.Grid("main", x, y, NORMAL));
    }

    private InventorySnapshot snapshot(List<ItemInstance> items, Placement... places) {
        return new InventorySnapshot(List.of(a, b), List.of(session, second),
                List.of(stashA, stashB, carried, carriedB, ground), items, List.of(places));
    }

    @Test void changingOnlyTheBagParentChangesTheResolvedRootOfItsContents() {
        var inside = at(battery, bag.id(), 0, 0);
        var roots = List.of(stashA, carried, ground, carriedB, stashB);
        for (var root : roots) {
            var view = snapshot(List.of(bag, battery), inside, at(bag, root.id(), 0, 0));
            assertEquals(root, view.rootOf(battery.id()));
            assertEquals(root, view.rootOf(bag.id()));
            assertEquals(inside, view.placementOf(battery.id()));
            assertEquals(65, view.item(battery.id()).chargePercent().orElseThrow());
        }
    }

    @Test void rejectedLayoutLeavesOriginalSnapshotIntact() {
        var inside = at(battery, bag.id(), 0, 0);
        var original = snapshot(List.of(bag, battery), inside, at(bag, a.stashId(), 0, 0));
        var invalid = new Placement(battery.id(), bag.id(), new Placement.Grid("side", 0, 1, NORMAL));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag, battery),
                invalid, at(bag, b.stashId(), 0, 0)));
        assertEquals(stashA, original.rootOf(battery.id()));
        assertEquals(inside, original.placementOf(battery.id()));
    }

    @Test void sameUuidForRootAndItemStillIdentifiesTwoDifferentParents() {
        var sameValue = make(3, pack, 1);
        var view = snapshot(List.of(sameValue, battery), at(sameValue, a.stashId(), 0, 0),
                at(battery, sameValue.id(), 0, 0));
        assertEquals(stashA, view.rootOf(battery.id()));
    }

    @Test void acceptsEdgeAndRejectsOverflowEvenAtMaxInteger() {
        var items = List.of(bag);
        snapshot(items, at(bag, a.stashId(), 2, 0));
        for (int x : List.of(3, Integer.MAX_VALUE)) {
            assertThrows(IllegalArgumentException.class, () -> snapshot(items, at(bag, a.stashId(), x, 0)));
        }
        assertThrows(IllegalArgumentException.class, () -> at(bag, a.stashId(), -1, 0));
    }

    @Test void rotationExchangesWidthAndHeightBeforeCollisionCheck() {
        var rotated = new Placement(bag.id(), a.stashId(), new Placement.Grid("main", 1, 1, QUARTER_TURN));
        var overflow = new Placement(bag.id(), a.stashId(), new Placement.Grid("main", 2, 0, QUARTER_TURN));
        assertEquals(new Size(3, 2), pack.footprint(QUARTER_TURN));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag), overflow));
        snapshot(List.of(bag, beads), rotated, at(beads, a.stashId(), 0, 2));
        assertThrows(IllegalArgumentException.class, () ->
                snapshot(List.of(bag, beads), rotated, at(beads, a.stashId(), 3, 2)));
        assertThrows(IllegalArgumentException.class, () -> cell.footprint(QUARTER_TURN));
    }

    @Test void equalCoordinatesInDifferentPartitionsAreIndependent() {
        var side = new Placement(battery.id(), bag.id(), new Placement.Grid("side", 0, 0, NORMAL));
        snapshot(List.of(bag, battery, beads), at(bag, a.stashId(), 0, 0), side, at(beads, bag.id(), 0, 0));
    }

    @Test void namedSlotsMustExistAndHoldOneItem() {
        var back = new Placement.Slot("back");
        var first = new Placement(bag.id(), carried.id(), back);
        snapshot(List.of(bag), first);
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag, battery), first,
                new Placement(battery.id(), carried.id(), back)));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag),
                new Placement(bag.id(), carried.id(), new Placement.Slot("absent"))));
    }

    @Test void rejectsDuplicateAndMissingLocationsAndItems() {
        var first = at(bag, a.stashId(), 0, 0);
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag, bag), first));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag), first, at(bag, b.stashId(), 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag)));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(), first));
    }

    @Test void rejectsOrphansAndNonContainers() {
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(battery), at(battery, bag.id(), 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag), at(bag, new Parent.RootId(id(99)), 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(battery, beads),
                at(battery, ground.id(), 0, 0), at(beads, battery.id(), 0, 0)));
    }

    @Test void rejectsSelfAndIndirectCycles() {
        var other = make(14, pack, 1);
        assertThrows(IllegalArgumentException.class, () -> at(bag, bag.id(), 0, 0));
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(bag, other),
                at(bag, other.id(), 0, 0), at(other, bag.id(), 0, 0)));
    }

    @Test void validatesTemplateAndInstanceLimits() {
        assertThrows(IllegalArgumentException.class, () -> make(15, bead, 11));
        assertThrows(IllegalArgumentException.class, () -> make(15, bead, 0));
        assertThrows(IllegalArgumentException.class, () -> new Size(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new ItemTemplate("bad key", 1, pack.size(), 1, 1, true, layout));
        assertThrows(IllegalArgumentException.class, () -> new ItemTemplate(pack.key(), 1, pack.size(), 1, 2, true, layout));
        assertThrows(IllegalArgumentException.class, () -> new ItemInstance(battery.id(), cell, 1, OptionalInt.of(101), 0));
    }

    @Test void rejectsConflictingDefinitionsForSameRevision() {
        var changed = make(16, new ItemTemplate(bead.key(), bead.revision(), bead.size(), 100, 10, false, Layout.EMPTY), 1);
        assertThrows(IllegalArgumentException.class, () -> snapshot(List.of(beads, changed),
                at(beads, ground.id(), 0, 0), at(changed, ground.id(), 1, 0)));
    }

    @Test void rejectsForeignStashAndClosedParticipation() {
        var wrong = new InventoryRoot(a.stashId(), new InventoryRoot.Stash(b.profileId()), layout, 0);
        assertThrows(IllegalArgumentException.class, () -> new InventorySnapshot(List.of(a, b),
                List.of(), List.of(wrong, stashB), List.of(), List.of()));
        var ended = new Participation(session.id(), session.raidId(), a.profileId(), Participation.State.EXTRACTED);
        assertThrows(IllegalArgumentException.class, () -> new InventorySnapshot(List.of(a),
                List.of(ended), List.of(stashA, carried), List.of(), List.of()));
    }

    @Test void layoutDefensivelyCopiesDefinitions() {
        var source = new HashMap<>(layout.grids());
        var result = new Layout(source, Set.of());
        source.clear();
        assertEquals(layout.grids(), result.grids());
        assertThrows(UnsupportedOperationException.class, () -> result.grids().clear());
    }
}
