package io.github.nanamimanatsu.mceft;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.logging.LogUtils;
import io.github.nanamimanatsu.mceft.audio.ListeningRoute.Mode;
import io.github.nanamimanatsu.mceft.audio.MapAmbience;
import io.github.nanamimanatsu.mceft.audio.PreviewPlayer;
import io.github.nanamimanatsu.mceft.audio.WeatherRoute;
import io.github.nanamimanatsu.mceft.audio.output.OpenAlOutput;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;

import java.util.Locale;
import java.util.UUID;

/** Opt-in comparisons use the same local output for fixed and server-timed weather. */
final class AudioPreviewCommands {
    private static final PreviewPlayer PLAYER = new PreviewPlayer(OpenAlOutput::new);
    private static UUID session;
    private static boolean synced;
    private static MapAmbience ambience;
    private static String device;
    private static SoundSource category;

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var audio = Commands.literal("audio").executes(ctx -> {
            ctx.getSource().sendSuccess(() -> Component.literal(
                    "声音试听  /mceft audio normal | clear | warm | switch | weather | outdoor | stop"), false);
            return 1;
        });
        for (Mode mode : Mode.values()) {
            String name = mode.name().toLowerCase(Locale.ROOT);
            audio.then(Commands.literal(name).executes(ctx -> {
                var view = Mceft.INBOX.view();
                var mc = Minecraft.getInstance();
                if (view == null || mc.player == null) {
                    ctx.getSource().sendFailure(Component.literal("请先执行 /mceft enter"));
                    return 0;
                }
                prepare(mc, view.session(), false, mode.ambient() ? SoundSource.WEATHER : SoundSource.PLAYERS);
                PLAYER.start(mode, device, volume(mc), mc.isPaused());
                String scene = switch (mode) {
                    case WEATHER -> "风雨入夜 · 第 4 秒进屋，第 12 秒出屋";
                    case OUTDOOR -> "风雨入夜 · 全程室外对照";
                    default -> "石地 → 木屋 → 喘息";
                };
                mc.player.displayClientMessage(Component.literal("MCEFT · " + name + " · " + scene
                        + " · " + mode.seconds() + " 秒 · /mceft audio stop 可停止"), false);
                return 1;
            }));
        }
        return audio.then(Commands.literal("stop").executes(ctx -> {
            stop();
            return 1;
        }));
    }

    static void playSynced(Minecraft mc, UUID token, EnvironmentInbox.Reading sample, boolean outside) {
        prepare(mc, token, true, SoundSource.WEATHER);
        PLAYER.start(() -> WeatherRoute.render(sample.timeline(), sample.elapsedMs(), sample.remainingMs(), outside),
                device, volume(mc), mc.isPaused());
    }

    static void follow(Minecraft mc, UUID token, EnvironmentInbox.Reading reading,
                       MapChannel.Anchor anchor, double exposure) {
        prepare(mc, token, true, SoundSource.WEATHER);
        ambience = new MapAmbience(reading.timeline(), Mceft.MAP.layout().scene());
        position(mc, reading.elapsedMs(), anchor, exposure);
        PLAYER.start(ambience, device, volume(mc), mc.isPaused());
    }

    static void position(Minecraft mc, long elapsedMs, MapChannel.Anchor anchor, double exposure) {
        if (ambience == null) return;
        var player = mc.player;
        ambience.update(elapsedMs, player.getX() - anchor.x(), player.getEyeY() - anchor.y(),
                player.getZ() - anchor.z(), exposure);
    }

    static void stopMap() {
        if (ambience != null) stop();
    }

    private static void prepare(Minecraft mc, UUID token, boolean fromRound, SoundSource source) {
        ambience = null;
        session = token;
        synced = fromRound;
        device = mc.options.soundDevice().get();
        category = source;
        String hint = muteHint(mc.options.getSoundSourceVolume(SoundSource.MASTER),
                mc.options.getSoundSourceVolume(source), source);
        if (!hint.isEmpty()) mc.player.displayClientMessage(Component.literal(hint), false);
    }

    static String muteHint(float master, float group, SoundSource source) {
        if (master > 0 && group > 0) return "";
        String label = source == SoundSource.WEATHER ? "天气音量" : "玩家音量";
        String muted = master > 0 ? label : group > 0 ? "主音量" : "主音量和" + label;
        return "MCEFT 试听已静音（" + muted + "为 0），请检查游戏「音乐和声音」设置";
    }

    static void stopSynced() {
        if (synced) stop();
    }

    static void tick(Minecraft mc) {
        if (session == null) return;
        var view = Mceft.INBOX.view();
        if (mc.player == null || view == null || !session.equals(view.session())
                || !device.equals(mc.options.soundDevice().get())) {
            stop();
            return;
        }
        PLAYER.update(volume(mc), mc.isPaused());
        if (!PLAYER.active()) {
            var failure = PLAYER.takeFailure();
            ambience = null;
            session = null;
            synced = false;
            if (failure != null) {
                LogUtils.getLogger().warn("MCEFT audio preview unavailable", failure);
                mc.player.displayClientMessage(Component.literal("MCEFT 独立声音输出不可用，请检查音频设备后重试"), false);
            }
        }
    }

    static void stop() {
        PLAYER.stop();
        ambience = null;
        session = null;
        synced = false;
        device = null;
    }

    private static float volume(Minecraft mc) {
        return mc.options.getSoundSourceVolume(SoundSource.MASTER)
                * mc.options.getSoundSourceVolume(category);
    }

    private AudioPreviewCommands() {}
}
