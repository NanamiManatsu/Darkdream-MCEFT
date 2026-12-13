package io.github.nanamimanatsu.mceft.domain;

import io.github.nanamimanatsu.mceft.domain.Parent.ItemId;
import io.github.nanamimanatsu.mceft.domain.Parent.RootId;

import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** One server-owned, in-memory inventory. Only publish fully validated snapshots. */
public final class Inventory {
    private InventorySnapshot state;

    public Inventory(InventorySnapshot initial) {
        state = Objects.requireNonNull(initial);
    }

    public synchronized InventorySnapshot snapshot() { return state; }

    /** Trusted server grant. */
    public synchronized void add(ItemInstance item, Parent parent, Placement.Position position, long version) {
        var edit = new Edit(Map.of(state.root(parent).id(), version), parent);
        edit.insert(item, parent, position);
        edit.commit();
    }

    /** Trusted server consumption. Snapshot validation rejects orphaned children. */
    public synchronized void remove(ItemId id, long version) {
        var edit = new Edit(Map.of(state.rootOf(id).id(), version), state.placementOf(id).parent());
        edit.items.remove(id);
        edit.places.remove(id);
        edit.commit();
    }

    public synchronized void move(UUID profile, Placement target, Map<RootId, Long> expected) {
        relocate(profile, target, expected, false);
    }

    /** For server-controlled entry or extraction only. */
    public synchronized void transfer(UUID profile, Placement target, Map<RootId, Long> expected) {
        relocate(profile, target, expected, true);
    }

    private void relocate(UUID profile, Placement target, Map<RootId, Long> expected, boolean boundary) {
        var source = state.placementOf(target.item());
        var edit = new Edit(expected, source.parent(), target.parent());
        authorize(profile, source.parent(), target.parent(), boundary);
        if (source.equals(target)) throw new IllegalArgumentException("Unchanged placement");
        edit.places.put(target.item(), target);
        edit.changed.add(target.item());
        edit.commit();
    }

    public synchronized ItemId split(UUID profile, ItemId id, int amount, Parent parent,
                                     Placement.Position position, Map<RootId, Long> expected) {
        var source = state.placementOf(id).parent();
        var edit = new Edit(expected, source, parent);
        authorize(profile, source, parent, false);
        var stack = state.item(id);
        if (amount <= 0 || amount >= stack.quantity()) throw new IllegalArgumentException("Invalid split");
        var newId = new ItemId(UUID.randomUUID());
        edit.insert(new ItemInstance(newId, stack.template(), amount, stack.chargePercent(), 0), parent, position);
        edit.quantity(stack, stack.quantity() - amount);
        edit.commit();
        return newId;
    }

    public synchronized void merge(UUID profile, ItemId from, ItemId into, Map<RootId, Long> expected) {
        if (from.equals(into)) throw new IllegalArgumentException("Self merge");
        var source = state.placementOf(from).parent();
        var target = state.placementOf(into).parent();
        var edit = new Edit(expected, source, target);
        authorize(profile, source, target, false);
        var a = state.item(from);
        var b = state.item(into);
        if (!a.template().equals(b.template()) || !a.chargePercent().equals(b.chargePercent())
                || a.quantity() > b.template().maxStack() - b.quantity()) {
            throw new IllegalArgumentException("Incompatible stacks or capacity exceeded");
        }
        edit.items.remove(from);
        edit.places.remove(from);
        edit.quantity(b, a.quantity() + b.quantity());
        edit.commit();
    }

    private void authorize(UUID profile, Parent source, Parent target, boolean boundary) {
        var a = state.root(source);
        var b = state.root(target);
        if (a.scope() instanceof InventoryRoot.Carried) {
            var tmp = a;
            a = b;
            b = tmp;
        }
        if (a.scope() instanceof InventoryRoot.Stash stash && stash.profileId().equals(profile)
                && a.equals(b) && !boundary) return;
        if (b.scope() instanceof InventoryRoot.Carried carried) {
            var session = state.sessions().get(carried.participationId());
            if (session.profileId().equals(profile)) {
                if (boundary && a.scope() instanceof InventoryRoot.Stash s && s.profileId().equals(profile)) return;
                if (!boundary && (a.equals(b) || a.scope() instanceof InventoryRoot.Ground g
                        && session.raidId().equals(g.raidId()))) return;
            }
        }
        throw new IllegalArgumentException("Unauthorized inventory route");
    }

    /** Retire one active participation and stow all top-level items as a single change. */
    public synchronized java.util.List<ItemId> extract(UUID profile, UUID sessionId, Map<RootId, Long> expected) {
        var session = state.sessions().get(sessionId);
        if (session == null || !session.profileId().equals(profile) || session.state() != Participation.State.ACTIVE) {
            throw new IllegalArgumentException("Invalid participation");
        }
        var carried = state.roots().values().stream()
                .filter(r -> r.scope().equals(new InventoryRoot.Carried(sessionId))).toList();
        if (carried.size() != 1) throw new IllegalArgumentException("Expected one carried inventory");
        var source = carried.getFirst().id();
        var stash = state.profiles().stream().filter(p -> p.profileId().equals(profile))
                .findFirst().orElseThrow().stashId();
        var edit = new Edit(expected, source, stash);
        var ids = state.placements().values().stream().filter(p -> p.parent().equals(source))
                .map(Placement::item).sorted(java.util.Comparator.comparing(ItemId::value)).toList();
        var candidate = state;
        for (var id : ids) {
            Placement.Grid fit = candidate.firstFit(state.item(id), stash, "main");
            edit.places.put(id, new Placement(id, stash, fit));
            edit.quantity(state.item(id), state.item(id).quantity());
            candidate = new InventorySnapshot(state.profiles(), state.sessions().values(), edit.roots.values(),
                    edit.items.values(), edit.places.values());
        }
        edit.roots.remove(source);
        var sessions = new HashMap<>(state.sessions());
        sessions.put(sessionId, new Participation(sessionId, session.raidId(), profile, Participation.State.EXTRACTED));
        state = new InventorySnapshot(state.profiles(), sessions.values(), edit.roots.values(),
                edit.items.values(), edit.places.values());
        return ids;
    }

    /** Deduct resource units or server-assessed wear without resetting the other instance fields. */
    public synchronized void spend(UUID profile, ItemId id, int units, int wear, long version) {
        var parent = state.placementOf(id).parent();
        authorize(profile, parent, parent, false);
        var current = state.item(id);
        if (units < 0 || wear < 0 || (units == 0 && wear == 0) || units > current.remaining()
                || wear > current.durability() || (current.template().maxDurability() > 0 && current.durability() == 0)) {
            throw new IllegalArgumentException("Invalid resource or wear amount");
        }
        var edit = new Edit(Map.of(state.rootOf(id).id(), version), parent);
        edit.items.put(id, new ItemInstance(id, current.template(), current.quantity(), current.chargePercent(),
                Math.incrementExact(current.version()), current.remaining() - units, current.durability() - wear));
        edit.commit();
    }

    private final class Edit {
        final Map<ItemId, ItemInstance> items = new HashMap<>(state.items());
        final Map<ItemId, Placement> places = new HashMap<>(state.placements());
        final Map<RootId, InventoryRoot> roots = new HashMap<>(state.roots());
        final HashSet<ItemId> changed = new HashSet<>();

        Edit(Map<RootId, Long> expected, Parent... parents) {
            var actual = new HashMap<RootId, Long>();
            for (var parent : parents) {
                var root = state.root(parent);
                actual.put(root.id(), root.version());
                while (parent instanceof ItemId id && changed.add(id)) parent = state.placementOf(id).parent();
            }
            if (!actual.equals(expected)) throw new ConcurrentModificationException("Refresh inventory");
            for (var id : actual.keySet()) {
                var old = state.root(id);
                roots.put(id, new InventoryRoot(id, old.scope(), old.layout(), Math.incrementExact(old.version())));
            }
        }

        void insert(ItemInstance item, Parent parent, Placement.Position position) {
            if (items.putIfAbsent(item.id(), item) != null) throw new IllegalArgumentException("Duplicate item");
            places.put(item.id(), new Placement(item.id(), parent, position));
        }

        void quantity(ItemInstance item, int value) {
            items.put(item.id(), new ItemInstance(item.id(), item.template(), value, item.chargePercent(),
                    Math.incrementExact(item.version()), item.remaining(), item.durability()));
        }

        void commit() {
            for (var id : changed) {
                var item = items.get(id);
                quantity(item, item.quantity());
            }
            state = new InventorySnapshot(state.profiles(), state.sessions().values(), roots.values(),
                    items.values(), places.values());
        }
    }
}
