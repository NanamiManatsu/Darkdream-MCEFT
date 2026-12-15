package io.github.nanamimanatsu.mceft.audio.room;

import io.github.nanamimanatsu.mceft.audio.room.RoomScene.Box;
import io.github.nanamimanatsu.mceft.environment.MapLayout;
import io.github.nanamimanatsu.mceft.environment.MapLayout.Kind;
import io.github.nanamimanatsu.mceft.environment.MapLayout.Zone;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Per-listener, client-thread cache of outdoor sound entering marked indoor rooms. */
public final class OutdoorPaths {
    private static final double CLOSED = 0.08;
    private static final double OPEN = 0.80;
    private static final double HALF_DISTANCE = 8.0;

    // Keep one arrival per direction, not per room. A quieter entrance may be nearer the listener.
    private static final class Arrival {
        final Zone portal;
        final String source;
        final boolean fromOutside;
        final List<Step> next = new ArrayList<>();
        int percent = -1;
        double transmission, gain;
        boolean settled;

        Arrival(Zone portal, String source, boolean fromOutside) {
            this.portal = portal;
            this.source = source;
            this.fromOutside = fromOutside;
        }
    }

    private record Step(Arrival target, double falloff) {}

    private final Map<String, List<Arrival>> entrances = new HashMap<>();
    private final List<Arrival> arrivals = new ArrayList<>();
    private boolean dirty;

    public OutdoorPaths(MapLayout layout) {
        var rooms = new HashMap<String, Kind>();
        for (Zone zone : layout.zones()) {
            if (zone.kind() == Kind.INDOOR || zone.kind() == Kind.OUTDOOR) rooms.put(zone.id(), zone.kind());
        }
        for (Zone portal : layout.zones()) {
            if (portal.from() == null) continue;
            add(rooms, portal, portal.from(), portal.to());
            add(rooms, portal, portal.to(), portal.from());
        }
        for (Arrival target : arrivals) {
            for (Arrival previous : entrances.getOrDefault(target.source, List.of())) {
                if (previous.portal == target.portal) continue;
                previous.next.add(new Step(target, falloff(previous.portal.box(), target.portal.box())));
            }
        }
    }

    private void add(Map<String, Kind> rooms, Zone portal, String from, String to) {
        if (rooms.get(to) != Kind.INDOOR || !rooms.containsKey(from)) return;
        var arrival = new Arrival(portal, from, rooms.get(from) == Kind.OUTDOOR);
        entrances.computeIfAbsent(to, ignored -> new ArrayList<>()).add(arrival);
        arrivals.add(arrival);
    }

    /** Additional outdoor weight. Unmarked space and outdoor rooms already hear the outdoor mix. */
    public double exposure(String roomId, double x, double y, double z, Map<String, Integer> openness) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Invalid listener position");
        }
        var candidates = entrances.get(roomId);
        if (candidates == null) return 0;
        for (Arrival arrival : arrivals) {
            var portal = arrival.portal;
            int percent = portal.kind() == Kind.OPENING ? 100
                    : openness.getOrDefault(portal.id(), portal.open() ? 100 : 0);
            if (percent < 0 || percent > 100) throw new IllegalArgumentException("Invalid portal openness");
            if (percent != arrival.percent) {
                arrival.percent = percent;
                arrival.transmission = CLOSED + (OPEN - CLOSED) * (percent / 100.0);
                dirty = true;
            }
        }
        if (dirty) propagate();

        double best = 0;
        for (Arrival arrival : candidates) {
            if (arrival.gain <= best) continue;
            Box b = arrival.portal.box();
            double attenuation = falloff(gap(x, x, b.x0(), b.x1()), gap(y, y, b.y0(), b.y1()),
                    gap(z, z, b.z0(), b.z1()));
            best = Math.max(best, arrival.gain * attenuation);
        }
        return best;
    }

    // Maximum-product Dijkstra. Every factor is <= 1, so cycles cannot improve a settled arrival.
    // At most two arrivals per portal. Only changed openings incur the quadratic pass.
    private void propagate() {
        for (Arrival arrival : arrivals) {
            arrival.gain = arrival.fromOutside ? arrival.transmission : 0;
            arrival.settled = false;
        }
        while (true) {
            Arrival best = null;
            for (Arrival arrival : arrivals) {
                if (!arrival.settled && arrival.gain > 0 && (best == null || arrival.gain > best.gain)) best = arrival;
            }
            if (best == null) break;
            best.settled = true;
            for (Step step : best.next) {
                Arrival target = step.target;
                target.gain = Math.max(target.gain, best.gain * step.falloff * target.transmission);
            }
        }
        dirty = false;
    }

    private static double falloff(Box a, Box b) {
        return falloff(gap(a.x0(), a.x1(), b.x0(), b.x1()), gap(a.y0(), a.y1(), b.y0(), b.y1()),
                gap(a.z0(), a.z1(), b.z0(), b.z1()));
    }

    private static double gap(double a0, double a1, double b0, double b1) {
        return Math.max(0, Math.max(a0 - b1, b0 - a1));
    }

    private static double falloff(double x, double y, double z) {
        return Math.pow(0.5, Math.sqrt(x * x + y * y + z * z) / HALF_DISTANCE);
    }
}
