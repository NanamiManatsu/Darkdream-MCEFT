package io.github.nanamimanatsu.mceft;

import io.github.nanamimanatsu.mceft.domain.Placement.Grid;
import io.github.nanamimanatsu.mceft.domain.Placement.Rotation;
import io.github.nanamimanatsu.mceft.domain.Size;
import io.github.nanamimanatsu.mceft.storage.StashService.Entry;
import io.github.nanamimanatsu.mceft.storage.StashService;
import java.util.Set;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Only projects an intent. Ownership and mutation stay on the server. */
record GridDrag(Entry item, int dx, int dy, Rotation rotation) {
    record Surface(UUID parent, String name, Size area, float left, float top, float pitch) {
        int col(int x) { return (int)Math.floor((x-left)/pitch); }
        int row(int y) { return (int)Math.floor((y-top)/pitch); }
        boolean contains(int x, int y) {
            return col(x)>=0 && row(y)>=0 && col(x)<area.width() && row(y)<area.height();
        }
        boolean includes(Entry i) {
            return i.grid()!=null && Objects.equals(parent,i.container()) && name.equals(i.grid().name());
        }
        boolean overlaps(Entry i, int x, int y, int w, int h) {
            if (!includes(i)) return false;
            var size = i.template().footprint(i.grid().rotation());
            return x < i.grid().x()+size.width() && x+w > i.grid().x()
                    && y < i.grid().y()+size.height() && y+h > i.grid().y();
        }
    }

    GridDrag rotate() {
        if (!item.template().rotatable()) return this;
        var size = item.template().size();
        return rotation == Rotation.NORMAL
                ? new GridDrag(item,size.height()-1-dy,dx,Rotation.QUARTER_TURN)
                : new GridDrag(item,dy,size.height()-1-dx,Rotation.NORMAL);
    }

    Grid target(Surface s, int x, int y, List<Entry> items) {
        if (s == null || !s.contains(x,y) || wouldCycle(s.parent(),items)) return null;
        int col = s.col(x)-dx, row = s.row(y)-dy;
        var size = item.template().footprint(rotation);
        if (col<0 || row<0 || col+size.width()>s.area.width() || row+size.height()>s.area.height()) return null;
        for (var other : items) {
            if (!other.id().equals(item.id()) && s.overlaps(other,col,row,size.width(),size.height())) return null;
        }
        return new Grid(s.name,col,row,rotation);
    }

    // A floating window can target any descendant. Reject broken paths as well as cycles.
    private boolean wouldCycle(UUID parent,List<Entry> items) {
        if (parent==null || item.template().layout().grids().isEmpty()) return false;
        for (int n=0;n<items.size();n++) {
            if (item.id().equals(parent)) return true;
            Entry ancestor=null;
            for (var entry:items) if (entry.id().equals(parent)) { ancestor=entry; break; }
            if (ancestor==null) return true;
            parent=ancestor.container();
            if (parent==null) return false;
        }
        return true;
    }

    String insertInto(Entry bag, List<Entry> items) {
        if (bag.id().equals(item.container()) || wouldCycle(bag.id(),items)) return null;
        var grids = bag.template().layout().grids();
        var size = item.template().footprint(rotation);
        for (var key : grids.keySet().stream().sorted(java.util.Comparator
                .comparing((String k) -> !k.equals("main")).thenComparing(k -> k)).toList()) {
            var area = grids.get(key);
            var s = new Surface(bag.id(),key,area,0,0,1);
            for (int row=0;row<=area.height()-size.height();row++) {
                for (int col=0;col<=area.width()-size.width();col++) {
                    var grid = target(s,col+dx,row+dy,items);
                    if (grid!=null) return command(s,grid);
                }
            }
        }
        return null;
    }

    boolean canEquip(String slot, Set<String> occupied) {
        return slot != null && item.container() == null && item.grid() != null
                && slot.equals(StashService.equipmentSlot(item.template())) && !occupied.contains(slot);
    }

    boolean canMerge(Entry other) {
        return other!=null && !item.id().equals(other.id()) && item.template().equals(other.template())
                && item.charge()==other.charge() && item.quantity()<=other.template().maxStack()-other.quantity();
    }

    String command(Surface s, Grid destination) {
        return command(s,destination,false);
    }

    String command(Surface s, Grid destination, boolean split) {
        if (destination == null || (s.includes(item) && item.grid().equals(destination))) return null;
        if (split && (item.quantity()<2 || (s.includes(item) && s.overlaps(item,destination.x(),destination.y(),
                item.template().footprint(rotation).width(),item.template().footprint(rotation).height())))) return null;
        return (split ? "split " : "move ") + item.id() + " " + (s.parent()==null ? "root" : s.parent()) + " "
                + destination.name() + " " + destination.x() + " " + destination.y()
                + (rotation == Rotation.NORMAL ? " 0" : " 90");
    }
}
