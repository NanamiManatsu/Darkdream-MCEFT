package io.github.nanamimanatsu.mceft.catalog;

import io.github.nanamimanatsu.mceft.domain.ItemInstance;
import io.github.nanamimanatsu.mceft.domain.ItemTemplate;
import io.github.nanamimanatsu.mceft.domain.Parent;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/** Immutable server-side definitions. Creating an instance does not place it in an inventory. */
public final class ItemCatalog {
    private record Revision(String key, int revision) {}

    private final Map<Revision, ItemTemplate> versions;
    private final Map<String, ItemTemplate> latest;

    private ItemCatalog(Map<Revision, ItemTemplate> versions) {
        this.versions = Map.copyOf(versions);
        var current = new HashMap<String, ItemTemplate>();
        for (var item : versions.values()) {
            current.merge(item.key(), item, (a, b) -> a.revision() > b.revision() ? a : b);
        }
        latest = Map.copyOf(current);
    }

    public static ItemCatalog load(Path directory) throws IOException {
        var definitions = new HashMap<Revision, ItemTemplate>();
        var sources = new HashMap<Revision, String>();
        String defaults = "/mceft/items.json";
        var stream = ItemCatalog.class.getResourceAsStream(defaults);
        if (stream == null) throw new IOException("Missing " + defaults);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            register(reader, defaults, definitions, sources);
        }
        if (!Files.notExists(directory)) {
            try (var entries = Files.list(directory)) {
                for (var file : entries.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList()) {
                    try (var reader = Files.newBufferedReader(file)) {
                        register(reader, file.toString(), definitions, sources);
                    }
                }
            }
        }
        return new ItemCatalog(definitions);
    }

    private static void register(Reader reader, String source, Map<Revision, ItemTemplate> definitions,
                                 Map<Revision, String> sources) throws IOException {
        var templates = TemplateJson.read(reader, source);
        for (int i = 0; i < templates.size(); i++) {
            var item = templates.get(i);
            var id = new Revision(item.key(), item.revision());
            String here = source + "$[" + i + "]";
            String previous = sources.putIfAbsent(id, here);
            if (previous != null) {
                throw new IOException(here + ": duplicate " + id + ", first defined at " + previous);
            }
            definitions.put(id, item);
        }
    }

    public int revisionCount() {
        return versions.size();
    }

    public Optional<ItemTemplate> find(String key, int revision) {
        return Optional.ofNullable(versions.get(new Revision(key, revision)));
    }

    public Optional<ItemTemplate> latest(String key) {
        return Optional.ofNullable(latest.get(key));
    }

    public ItemInstance create(String key, int quantity, OptionalInt chargePercent) {
        var template = latest(key).orElseThrow(() -> new IllegalArgumentException("Unknown item: " + key));
        return new ItemInstance(new Parent.ItemId(UUID.randomUUID()), template, quantity, chargePercent, 0);
    }
}
