package io.github.nanamimanatsu.mceft;

import io.github.nanamimanatsu.mceft.storage.StashService;
import io.github.nanamimanatsu.mceft.storage.StashService.Entry;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

record StashMenu(Entry item, int x, int y, List<Action> rows) {
    static final int WIDTH = 144, ROW = 22;

    enum Action {
        INSPECT("i","查看"), USE("↑","使用"), EQUIP("+","装备"), UNEQUIP("−","解除装备"), OPEN(">","打开");
        final String icon, label;
        Action(String icon,String label) { this.icon = icon; this.label = label; }
    }

    static StashMenu at(Entry item,int x,int y,int height) {
        var actions = new ArrayList<Action>();
        actions.add(Action.INSPECT);
        if (item.template().capacity()>0) actions.add(Action.USE);
        if (StashService.equipmentSlot(item.template()) != null)
            actions.add(item.slot()==null ? Action.EQUIP : Action.UNEQUIP);
        if (!item.template().layout().grids().isEmpty()) actions.add(Action.OPEN);
        return new StashMenu(item,Math.clamp(x,2,StashLayout.WIDTH-WIDTH-2),
                Math.clamp(y,2,height-actions.size()*ROW-2),List.copyOf(actions));
    }

    static boolean canToggle(Entry item,Set<String> occupied) {
        String slot = StashService.equipmentSlot(item.template());
        if (slot==null || item.container()!=null) return false;
        return item.slot()==null ? !occupied.contains(slot) : slot.equals(item.slot());
    }

    boolean enabled(Action action,Set<String> occupied) {
        return rows.contains(action) && switch (action) {
            case USE -> item.remaining()>0;
            case OPEN, INSPECT -> true;
            case EQUIP, UNEQUIP -> canToggle(item,occupied);
        };
    }

    Action hit(int mx,int my) {
        if (mx<x || mx>=x+WIDTH || my<y || my>=y+ROW*rows.size()) return null;
        return rows.get((my-y)/ROW);
    }
}
