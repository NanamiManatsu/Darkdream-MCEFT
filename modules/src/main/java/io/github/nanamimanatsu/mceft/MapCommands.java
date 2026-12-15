package io.github.nanamimanatsu.mceft;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.nanamimanatsu.mceft.audio.room.RoomScene;
import io.github.nanamimanatsu.mceft.environment.MapCourse.Gate;
import io.github.nanamimanatsu.mceft.environment.MapCourse.Phase;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

/** A walking test on existing terrain. Only the server decides which gate and how much time remains. */
final class MapCommands {
    private static final MapInbox MAP = Mceft.MAP;
    private static RoomScene.Session rooms;
    private static String location;
    private static Phase lastPhase;
    private static long cancelledUntil;
    private static MapHud hud;

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var root = Commands.literal("map").executes(ctx -> {
            ctx.getSource().sendSuccess(() -> Component.literal("/mceft map join | status | listen | leave"), false);
            return 1;
        });
        for (String operation : new String[]{"join", "status", "listen", "leave"}) {
            root.then(Commands.literal(operation).executes(ctx -> run(ctx.getSource(), operation)));
        }
        return root;
    }

    private static int run(CommandSourceStack source, String operation) {
        var mc = Minecraft.getInstance();
        var view = Mceft.INBOX.view();
        if (mc.player == null || view == null) {
            source.sendFailure(Component.literal("请先执行 /mceft enter"));
            return 0;
        }
        var connection = mc.getConnection();
        if (connection == null || !connection.hasChannel(MapChannel.Start.TYPE)
                || !connection.hasChannel(MapChannel.State.TYPE)
                || !connection.hasChannel(EnvironmentChannel.Request.TYPE)
                || !connection.hasChannel(EnvironmentChannel.Sync.TYPE)) {
            source.sendFailure(Component.literal("服务端未启用地图测试"));
            return 0;
        }
        if (operation.equals("join")) {
            clear();
            AudioPreviewCommands.stopSynced();
            var request = Mceft.ENVIRONMENT.join(view.session(), Util.getMillis());
            MAP.begin(request.subscription());
            PacketDistributor.sendToServer(new MapChannel.Start(request.session(), request.subscription()));
            return 1;
        }
        if (MAP.subscription() == null) {
            source.sendFailure(Component.literal("请先执行 /mceft map join"));
            return 0;
        }
        if (operation.equals("leave")) {
            EnvironmentCommands.leave(mc, "已退出地图测试，保留整备会话");
            return 1;
        }
        var state = MAP.state();
        var sample = Mceft.ENVIRONMENT.read(view.session(), Util.getMillis());
        if (state == null || state.ended() || sample == null || rooms == null
                || !state.anchor().dimension().equals(mc.player.level().dimension().location())) {
            source.sendFailure(Component.literal("地图测试尚未就绪"));
            return 0;
        }
        if (operation.equals("listen")) {
            AudioPreviewCommands.follow(mc, view.session(), sample, state.anchor());
        }
        mc.player.displayClientMessage(Component.literal(location + " · " + directions(state)), false);
        return 1;
    }

    static void clear() {
        AudioPreviewCommands.stopMap();
        MAP.clear();
        rooms = null;
        lastPhase = null;
        cancelledUntil = 0;
        hud = null;
    }

    static void render(GuiGraphics graphics) {
        if (hud == null || MAP.state() == null || MAP.state().ended()) return;
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || Mceft.INBOX.view() == null) return;
        hud.draw(graphics, mc.font);
    }

    static void tick(Minecraft mc) {
        if (MAP.subscription() == null) return;
        var view = Mceft.INBOX.view();
        if (mc.player == null || view == null || !Mceft.ENVIRONMENT.current(view.session())) {
            clear();
            return;
        }
        long now = Util.getMillis();
        var sample = Mceft.ENVIRONMENT.read(view.session(), now);
        if (sample == null) return;
        if (!MAP.subscription().equals(sample.subscription())) {
            clear();
            return;
        }
        var state = MAP.state();
        if (state == null) return;
        if (state.anchor() == null || !state.anchor().dimension().equals(mc.player.level().dimension().location())) {
            EnvironmentCommands.leave(mc, "地图测试已停止，请在原维度以存活角色加入");
            return;
        }
        if (state.ended()) {
            String message = state.progress().phase() != Phase.EXTRACTED ? "测试场次已结束"
                    : rooms == null ? "本场已完成测试撤离，请等待下一场" : "测试撤离成功 · 不结算物资";
            EnvironmentCommands.leave(mc, message);
            return;
        }

        var anchor = state.anchor();
        var player = mc.player;
        boolean first = rooms == null;
        if (first) rooms = RoomScene.demo().open(0);
        var room = rooms.update(player.getX() - anchor.x(), player.getEyeY() - anchor.y(),
                player.getZ() - anchor.z(), 0);
        location = switch (room.roomId()) {
            case "yard" -> "庭院";
            case "cabin" -> "木屋";
            case "upstairs" -> "楼上";
            default -> "标注区外";
        };
        if (first) {
            AudioPreviewCommands.follow(mc, view.session(), sample, anchor);
            player.displayClientMessage(Component.literal("地图测试 · /mceft audio stop 停止声音，/mceft map listen 恢复"), false);
        } else {
            AudioPreviewCommands.position(mc, sample.elapsedMs(), anchor);
        }

        var progress = state.progress();
        if (lastPhase == Phase.COUNTDOWN && progress.phase() == Phase.TRAVELLING) cancelledUntil = now + 1500;
        hud = MapHud.describe(state, location, now < cancelledUntil, player.getX(), player.getY(), player.getZ());
        lastPhase = progress.phase();
    }

    private static String directions(MapChannel.State state) {
        var anchor = state.anchor();
        var progress = state.progress();
        if (progress.phase() == Phase.COUNTDOWN) {
            return String.format(Locale.ROOT, "正在撤离 · 保持在区内 %.1f 秒", Math.ceil(progress.remainingMs() / 100.0) / 10);
        }
        if (progress.phase() == Phase.SEEK_SPAWN) {
            return "先进入出生区 · 西门 " + point(anchor, Gate.WEST) + " 或东门 " + point(anchor, Gate.EAST);
        }
        return (progress.exit() == Gate.EAST ? "前往东门 " : "前往西门 ")
                + point(anchor, progress.exit()) + " · 连续停留 8 秒";
    }

    private static String point(MapChannel.Anchor anchor, Gate gate) {
        return "(" + anchor.targetX(gate) + ", " + anchor.y() + ", " + anchor.z() + ")";
    }

    private MapCommands() {}
}
