package io.github.nanamimanatsu.mceft;

import com.mojang.logging.LogUtils;
import io.github.nanamimanatsu.mceft.catalog.ItemCatalog;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;

@Mod(Mceft.ID)
public final class Mceft {
    public static final String ID = "mceft";
    private static final Logger LOG = LogUtils.getLogger();
    private volatile ItemCatalog catalog;

    public Mceft() {
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::stop);
        LOG.info("MCEFT initialized");
    }

    public Optional<ItemCatalog> catalog() {
        return Optional.ofNullable(catalog);
    }

    private void start(ServerStartingEvent event) {
        catalog = null;
        try {
            var loaded = ItemCatalog.load(FMLPaths.CONFIGDIR.get().resolve(ID).resolve("items"));
            catalog = loaded;
            LOG.info("MCEFT loaded {} template revisions", loaded.revisionCount());
        } catch (IOException | UncheckedIOException ex) {
            LOG.error("MCEFT catalog unavailable. Fix configuration and restart: {}", ex.getMessage(), ex);
        }
    }

    private void stop(ServerStoppedEvent event) {
        catalog = null;
    }
}
