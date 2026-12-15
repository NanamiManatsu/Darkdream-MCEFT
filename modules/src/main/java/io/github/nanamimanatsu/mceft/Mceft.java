package io.github.nanamimanatsu.mceft;

import com.mojang.logging.LogUtils;
import io.github.nanamimanatsu.mceft.catalog.ItemCatalog;
import io.github.nanamimanatsu.mceft.environment.EnvironmentRounds;
import io.github.nanamimanatsu.mceft.storage.StashService;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.Util;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.Optional;

@Mod(Mceft.ID)
public final class Mceft {
    public static final String ID = "mceft";
    private static final Logger LOG = LogUtils.getLogger();
    private volatile ItemCatalog catalog;

    static final StashInbox INBOX = new StashInbox();
    static final EnvironmentInbox ENVIRONMENT = new EnvironmentInbox();
    private StashService stashes;
    private EnvironmentRounds rounds;

    public Mceft(IEventBus modBus) {
        modBus.addListener(this::register);
        NeoForge.EVENT_BUS.addListener(this::logout);
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::stop);
        NeoForge.EVENT_BUS.addListener(this::tick);
        LOG.info("MCEFT initialized");
    }

    private void register(RegisterPayloadHandlersEvent event) {
        var environment = event.registrar("1").optional();
        environment.playToServer(EnvironmentChannel.Request.TYPE, EnvironmentChannel.Request.CODEC, this::subscribe);
        environment.playToClient(EnvironmentChannel.Sync.TYPE, EnvironmentChannel.Sync.CODEC, (packet, context) -> {
            var view = INBOX.view();
            if (view != null) ENVIRONMENT.accept(view.session(), packet, Util.getMillis());
        });
        var registrar = event.registrar("3").optional();
        registrar.playToServer(StashChannel.Request.TYPE, StashChannel.Request.CODEC, this::request);
        registrar.playToClient(StashChannel.Response.TYPE, StashChannel.Response.CODEC, (packet, context) -> {
            if (!INBOX.accept(packet) || INBOX.showing() || packet.reply().status().equals("closed")) return;
            var reply = packet.reply();
            var view = reply.view();
            var player = context.player();
            player.displayClientMessage(Component.literal("MCEFT " + reply.status()
                    + (view == null ? "" : " v" + view.version() + " · " + view.items().size() + " 件")), false);
            if (view != null) for (var entry : view.items()) {
                var grid = entry.grid();
                player.displayClientMessage(Component.literal(entry.template().key() + " ×" + entry.quantity()
                        + " " + entry.id() + " → " + (entry.container() == null ? "root" : entry.container())
                        + " " + (grid == null ? entry.slot() : grid.name() + " " + grid.x() + "," + grid.y() + " " + grid.rotation())), false);
            }
        });
    }

    private void subscribe(EnvironmentChannel.Request packet, IPayloadContext context) {
        var player = (ServerPlayer) context.player();
        if (rounds == null || !player.connection.hasChannel(EnvironmentChannel.Sync.TYPE)
                || !stashes.hasSession(player.getUUID(), packet.session())) return;
        var listener = new EnvironmentRounds.Listener(player.getUUID(), packet.session(), packet.subscription());
        if (!packet.join()) {
            rounds.leave(listener);
            return;
        }
        long now = Util.getMillis();
        syncEnvironment(player.server, now);
        var update = rounds.join(listener, now, Instant.now().getEpochSecond());
        context.reply(EnvironmentChannel.Sync.of(update, true));
    }

    private void tick(ServerTickEvent.Post event) {
        if (rounds != null) syncEnvironment(event.getServer(), Util.getMillis());
    }

    private void syncEnvironment(MinecraftServer server, long now) {
        for (var update : rounds.tick(now)) {
            var listener = update.listener();
            var player = server.getPlayerList().getPlayer(listener.player());
            if (player == null || !stashes.hasSession(listener.player(), listener.session())
                    || !player.connection.hasChannel(EnvironmentChannel.Sync.TYPE)) {
                rounds.leave(listener);
                continue;
            }
            PacketDistributor.sendToPlayer(player, EnvironmentChannel.Sync.of(update, false));
        }
    }

    private void request(StashChannel.Request packet, IPayloadContext context) {
        var player = (ServerPlayer) context.player();
        if (!player.connection.hasChannel(StashChannel.Response.TYPE)) return;
        StashService.Reply result = new StashService.Reply("unavailable", null);
        if (stashes != null) {
            if ("leave".equals(packet.command()) && stashes.hasSession(player.getUUID(), packet.session())) {
                rounds.disconnect(player.getUUID());
            }
            try {
                result = stashes.handle(player.getUUID(), player.hasPermissions(2), packet.session(),
                        packet.version(), packet.command());
            } catch (IOException | RuntimeException ex) {
                LOG.error("MCEFT stash unavailable", ex);
            }
        }
        context.reply(new StashChannel.Response(packet.request(), result));
    }

    private void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (stashes == null || !(event.getEntity() instanceof ServerPlayer player)) return;
        rounds.disconnect(player.getUUID());
        try { stashes.disconnect(player.getUUID()); }
        catch (IOException ex) { LOG.error("MCEFT failed to close stash", ex); }
    }

    public Optional<ItemCatalog> catalog() {
        return Optional.ofNullable(catalog);
    }

    private void start(ServerStartingEvent event) {
        catalog = null;
        try {
            var loaded = ItemCatalog.load(FMLPaths.CONFIGDIR.get().resolve(ID).resolve("items"));
            catalog = loaded;
            stashes = new StashService(event.getServer().getWorldPath(LevelResource.ROOT)
                    .resolve(ID).resolve("stashes"), loaded);
            rounds = new EnvironmentRounds();
            LOG.info("MCEFT loaded {} template revisions", loaded.revisionCount());
        } catch (IOException | UncheckedIOException ex) {
            LOG.error("MCEFT catalog unavailable. Fix configuration and restart: {}", ex.getMessage(), ex);
        }
    }

    private void stop(ServerStoppedEvent event) {
        catalog = null;
        rounds = null;
        try {
            if (stashes != null) stashes.close();
        } catch (IOException ex) {
            LOG.error("MCEFT failed to close stashes", ex);
        } finally {
            stashes = null;
        }
    }
}
