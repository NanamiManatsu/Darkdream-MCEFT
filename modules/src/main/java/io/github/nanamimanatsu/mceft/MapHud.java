package io.github.nanamimanatsu.mceft;

import io.github.nanamimanatsu.mceft.environment.MapCourse;
import io.github.nanamimanatsu.mceft.environment.MapCourse.Gate;
import io.github.nanamimanatsu.mceft.environment.MapCourse.Phase;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** A presentation of the last server decision. No client-side extraction timer. */
record MapHud(String room, String title, String detail, String value, int accent, float filled) {
    private static final int CYAN = 0xff80d6e4;
    private static final int GREEN = 0xffa5ed8b;
    private static final int AMBER = 0xffffbd69;

    static MapHud describe(MapChannel.State state, String room, boolean cancelled, double x, double y, double z) {
        var anchor = state.anchor();
        var progress = state.progress();
        if (progress.phase() == Phase.SEEK_SPAWN) {
            return new MapHud(room, "进入任一出生区", "西门 X " + anchor.targetX(Gate.WEST)
                    + "   东门 X " + anchor.targetX(Gate.EAST) + "   Z " + anchor.z(), "待分组", CYAN, 0);
        }
        var gate = progress.exit();
        String name = gate == Gate.WEST ? "西门" : "东门";
        if (progress.phase() == Phase.COUNTDOWN) {
            long tenths = (progress.remainingMs() + 99) / 100;
            return new MapHud(room, name + "  /  正在撤离", "留在区域内，离开将取消计时",
                    tenths / 10 + "." + tenths % 10 + " 秒", GREEN,
                    1 - (float) progress.remainingMs() / MapCourse.HOLD_MS);
        }
        int tx = anchor.targetX(gate);
        double distance = Math.hypot(Math.hypot(tx + .5 - x, anchor.z() + .5 - z), anchor.y() - y);
        String point = "X " + tx + "   Y " + anchor.y() + "   Z " + anchor.z();
        return new MapHud(room, cancelled ? "撤离取消  /  返回" + name : "前往" + name + "  /  停留 8 秒",
                point, (int) Math.ceil(distance) + " 格", cancelled ? AMBER : CYAN, 0);
    }

    void draw(GuiGraphics g, Font font) {
        int x = 8, y = 9;
        int w = Math.min(g.guiWidth() - 16, Math.max(210, font.width(room) + font.width(title) + font.width(value) + 44));
        int left = x + 10, right = x + w - 9;
        g.fill(x, y, x + w, y + 33, 0xe40b1319);
        g.fill(x, y, x + 2, y + 33, accent);
        g.fill(x + 2, y, x + w, y + 1, 0x566e8590);
        int separator = left + font.width(room) + 7;
        g.drawString(font, room, left, y + 6, accent, false);
        g.fill(separator, y + 6, separator + 1, y + 15, 0xff52636b);
        g.drawString(font, title, separator + 8, y + 6, 0xfff1f5f7, false);
        g.drawString(font, value, right - font.width(value), y + 6, accent, false);
        g.drawString(font, detail, left, y + 19, 0xffb3c5cd, false);
        if (filled > 0) {
            g.fill(x + 2, y + 31, x + w, y + 33, 0xff35443d);
            g.fill(x + 2, y + 31, x + 2 + Math.round((w - 2) * filled), y + 33, accent);
        }
    }
}
