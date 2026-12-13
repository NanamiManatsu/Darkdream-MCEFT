package io.github.nanamimanatsu.mceft.storage;

import io.github.nanamimanatsu.mceft.domain.InventoryRoot;

import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

/** Test-only JVM. Simulates a server exiting without closing its store or sending a reply. */
public final class SettlementProcess {
    static final int BEFORE_COMMIT = 81;
    static final int AFTER_COMMIT = 82;

    public static void main(String[] args) throws Exception {
        Path directory = Path.of(args[0]);
        UUID session = UUID.fromString(args[1]);
        UUID request = UUID.fromString(args[2]);
        boolean crash = Boolean.parseBoolean(args[3]);
        try (var store = new RaidStore(directory, null, () -> {
            if (crash) Runtime.getRuntime().halt(BEFORE_COMMIT);
        })) {
            var view = store.snapshot();
            var owner = view.sessions().get(session).profileId();
            var carried = view.roots().values().stream()
                    .filter(r -> r.scope().equals(new InventoryRoot.Carried(session))).findFirst().orElseThrow();
            var stash = view.roots().values().stream()
                    .filter(r -> r.scope().equals(new InventoryRoot.Stash(owner))).findFirst().orElseThrow();
            store.execute(new RaidStore.Request(owner, request, RaidStore.Action.EXTRACT, session, null,
                    Map.of(carried.id(), carried.version(), stash.id(), stash.version())));
            Runtime.getRuntime().halt(AFTER_COMMIT);
        }
    }
}
