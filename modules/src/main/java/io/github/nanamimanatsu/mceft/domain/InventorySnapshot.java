package io.github.nanamimanatsu.mceft.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** A complete, immutable view. Construct a new view to validate a proposed state. */
public final class InventorySnapshot {
    private final List<PlayerProfile> profiles;
    private final Map<java.util.UUID, Participation> sessions;
    private final Map<Parent.RootId, InventoryRoot> roots;
    private final Map<Parent.ItemId, ItemInstance> items;
    private final Map<Parent.ItemId, Placement> placements;
    private final Map<Parent.ItemId, InventoryRoot> resolved = new HashMap<>();

    public InventorySnapshot(Collection<PlayerProfile> profiles, Collection<Participation> participants,
                             Collection<InventoryRoot> roots, Collection<ItemInstance> items,
                             Collection<Placement> placements) {
        this.profiles = List.copyOf(profiles);
        this.sessions = index(participants, Participation::id);
        this.roots = index(roots, InventoryRoot::id);
        this.items = index(items, ItemInstance::id);
        this.placements = index(placements, Placement::item);
        if (!this.items.keySet().equals(this.placements.keySet())) {
            throw new IllegalArgumentException("Each item must have exactly one placement");
        }
        validateProfiles(this.profiles, sessions.values());
        for (var id : this.items.keySet()) resolve(id);
        validatePositions();
    }

    public List<PlayerProfile> profiles() { return profiles; }
    public Map<java.util.UUID, Participation> sessions() { return sessions; }
    public Map<Parent.RootId, InventoryRoot> roots() { return roots; }
    public Map<Parent.ItemId, ItemInstance> items() { return items; }
    public Map<Parent.ItemId, Placement> placements() { return placements; }

    public InventoryRoot root(Parent parent) {
        return switch (parent) {
            case Parent.RootId id -> require(roots, id);
            case Parent.ItemId id -> rootOf(id);
        };
    }

    private Layout layout(Parent parent) {
        return switch (parent) {
            case Parent.RootId id -> require(roots, id).layout();
            case Parent.ItemId id -> item(id).template().layout();
        };
    }

    public InventoryRoot rootOf(Parent.ItemId item) {
        return require(resolved, item);
    }

    public Placement placementOf(Parent.ItemId item) {
        return require(placements, item);
    }

    public ItemInstance item(Parent.ItemId id) {
        return require(items, id);
    }

    private static <K, V> Map<K, V> index(Collection<V> values, Function<V, K> keyOf) {
        var result = new HashMap<K, V>();
        for (V value : values) {
            K key = keyOf.apply(value);
            if (result.putIfAbsent(key, value) != null) {
                throw new IllegalArgumentException("Duplicate key: " + key);
            }
        }
        return Map.copyOf(result);
    }

    private static <K, V> V require(Map<K, V> map, K key) {
        V value = map.get(key);
        if (value == null) throw new IllegalArgumentException("Missing reference: " + key);
        return value;
    }

    private void validateProfiles(Collection<PlayerProfile> profiles, Collection<Participation> participants) {
        var byProfile = index(profiles, PlayerProfile::profileId);
        index(profiles, PlayerProfile::playerId);
        for (var session : participants) require(byProfile, session.profileId());
        for (var profile : profiles) {
            if (!require(roots, profile.stashId()).scope().equals(new InventoryRoot.Stash(profile.profileId()))) {
                throw new IllegalArgumentException("Mismatched stash: " + profile.stashId());
            }
        }
        for (var root : roots.values()) {
            switch (root.scope()) {
                case InventoryRoot.Stash stash -> {
                    if (!require(byProfile, stash.profileId()).stashId().equals(root.id())) {
                        throw new IllegalArgumentException("Unbound stash: " + root.id());
                    }
                }
                case InventoryRoot.Carried carried -> {
                    var session = require(sessions, carried.participationId());
                    if (session.state() != Participation.State.ACTIVE) {
                        throw new IllegalArgumentException("Closed participation: " + session.id());
                    }
                }
                case InventoryRoot.Ground ignored -> { /* No player owns a ground root. */ }
            }
        }
    }

    // Resolve iteratively so even a malformed deep chain cannot overflow the call stack.
    private void resolve(Parent.ItemId start) {
        if (resolved.containsKey(start)) return;
        var path = new HashSet<Parent.ItemId>();
        Parent cursor = start;
        while (cursor instanceof Parent.ItemId id && !resolved.containsKey(id)) {
            if (!path.add(id)) throw new IllegalArgumentException("Container cycle: " + id);
            cursor = require(placements, id).parent();
        }
        InventoryRoot root = switch (cursor) {
            case Parent.RootId id -> require(roots, id);
            case Parent.ItemId id -> require(resolved, id);
        };
        for (var id : path) resolved.put(id, root);
    }

    private record Partition(Parent parent, String name) {}
    private record Bounds(int left, int top, int right, int bottom) {
        boolean overlaps(Bounds other) {
            return left < other.right && other.left < right && top < other.bottom && other.top < bottom;
        }
    }

    // A first fit starts at zero or just beyond an occupied edge on each axis.
    public Placement.Grid firstFit(ItemInstance moving, Parent parent, String name) {
        Size area = require(layout(parent).grids(), name);
        var xs = new java.util.TreeSet<>(List.of(0));
        var ys = new java.util.TreeSet<>(List.of(0));
        var occupied = new ArrayList<Bounds>();
        for (var p : placements.values()) {
            if (p.item().equals(moving.id()) || !p.parent().equals(parent)
                    || !(p.position() instanceof Placement.Grid g) || !g.name().equals(name)) continue;
            var size = item(p.item()).template().footprint(g.rotation());
            var box = new Bounds(g.x(), g.y(), g.x() + size.width(), g.y() + size.height());
            occupied.add(box);
            xs.add(box.right());
            ys.add(box.bottom());
        }
        for (var rotation : Placement.Rotation.values()) {
            if (rotation != Placement.Rotation.NORMAL && !moving.template().rotatable()) continue;
            var size = moving.template().footprint(rotation);
            for (int y : ys) {
                if (y > area.height() - size.height()) break;
                for (int x : xs) {
                    if (x > area.width() - size.width()) break;
                    var box = new Bounds(x, y, x + size.width(), y + size.height());
                    if (occupied.stream().noneMatch(box::overlaps)) return new Placement.Grid(name, x, y, rotation);
                }
            }
        }
        throw new IllegalArgumentException("No free space in " + name);
    }

    private void validatePositions() {
        var grids = new HashMap<Partition, List<Bounds>>();
        var slots = new HashSet<Partition>();
        record Revision(String key, int revision) {}
        var templates = new HashMap<Revision, ItemTemplate>();
        for (var placement : placements.values()) {
            var template = item(placement.item()).template();
            var revision = new Revision(template.key(), template.revision());
            var existing = templates.putIfAbsent(revision, template);
            if (existing != null && !existing.equals(template)) {
                throw new IllegalArgumentException("Conflicting definitions: " + revision);
            }
            Layout layout = layout(placement.parent());
            switch (placement.position()) {
                case Placement.Slot slot -> {
                    if (!layout.slots().contains(slot.name())
                            || !slots.add(new Partition(placement.parent(), slot.name()))) {
                        throw new IllegalArgumentException("Missing or occupied slot: " + slot.name());
                    }
                }
                case Placement.Grid grid -> {
                    Size area = require(layout.grids(), grid.name());
                    Size size = template.footprint(grid.rotation());
                    // Subtract before adding so coordinates near Integer.MAX_VALUE cannot wrap.
                    if (grid.x() > area.width() - size.width() || grid.y() > area.height() - size.height()) {
                        throw new IllegalArgumentException("Out of bounds: " + placement.item());
                    }
                    var bounds = new Bounds(grid.x(), grid.y(), grid.x() + size.width(), grid.y() + size.height());
                    var key = new Partition(placement.parent(), grid.name());
                    var occupied = grids.computeIfAbsent(key, ignored -> new ArrayList<>());
                    if (occupied.stream().anyMatch(bounds::overlaps)) {
                        throw new IllegalArgumentException("Grid overlap: " + placement.item());
                    }
                    occupied.add(bounds);
                }
            }
        }
    }
}
