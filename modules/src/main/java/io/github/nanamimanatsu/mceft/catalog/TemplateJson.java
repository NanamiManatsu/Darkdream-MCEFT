package io.github.nanamimanatsu.mceft.catalog;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import io.github.nanamimanatsu.mceft.domain.ItemTemplate;
import io.github.nanamimanatsu.mceft.domain.Layout;
import io.github.nanamimanatsu.mceft.domain.Size;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Parse tokens directly to catch duplicate names and prevent implicit type coercion. */
final class TemplateJson {
    private final JsonReader json;

    private TemplateJson(Reader input) {
        json = new JsonReader(input);
        json.setLenient(false);
    }

    static List<ItemTemplate> read(Reader input, String source) throws IOException {
        var parser = new TemplateJson(input);
        var json = parser.json;
        try {
            var items = new ArrayList<ItemTemplate>();
            json.beginArray();
            while (json.hasNext()) items.add(parser.template());
            json.endArray();
            if (items.isEmpty() || json.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Expected one nonempty array");
            }
            return items;
        } catch (IOException | IllegalArgumentException | IllegalStateException ex) {
            throw new IOException(source + " " + json.getPath() + ": " + ex.getMessage(), ex);
        }
    }

    private String field(Set<String> seen) throws IOException {
        String name = json.nextName();
        if (!seen.add(name)) throw new IllegalArgumentException("Duplicate field " + name);
        return name;
    }

    private void expect(JsonToken token) throws IOException {
        if (json.peek() != token) throw new IllegalArgumentException("Expected " + token);
    }

    private int number(int minimum) throws IOException {
        expect(JsonToken.NUMBER);
        int value = Integer.parseInt(json.nextString());
        if (value < minimum) throw new IllegalArgumentException("Expected integer >= " + minimum);
        return value;
    }

    private ItemTemplate template() throws IOException {
        var seen = new HashSet<String>();
        String key = null;
        int revision = 0, weight = -1, stack = 0;
        int capacity = 0, durability = 0;
        boolean rotatable = false;
        Size size = null;
        Layout layout = null;
        json.beginObject();
        while (json.hasNext()) {
            switch (field(seen)) {
                case "key" -> {
                    expect(JsonToken.STRING);
                    key = json.nextString();
                }
                case "revision" -> revision = number(1);
                case "size" -> size = size();
                case "weightGrams" -> weight = number(0);
                case "maxStack" -> stack = number(1);
                case "capacity" -> capacity = number(1);
                case "maxDurability" -> durability = number(1);
                case "rotatable" -> {
                    expect(JsonToken.BOOLEAN);
                    rotatable = json.nextBoolean();
                }
                case "layout" -> layout = layout();
                default -> throw new IllegalArgumentException("Unknown template field");
            }
        }
        for (String name : List.of("key", "revision", "size", "weightGrams", "maxStack", "rotatable", "layout")) {
            if (!seen.contains(name)) throw new IllegalArgumentException("Missing " + name);
        }
        var item = new ItemTemplate(key, revision, size, weight, stack, rotatable, layout, capacity, durability);
        json.endObject();
        return item;
    }

    private Size size() throws IOException {
        var seen = new HashSet<String>();
        int width = 0, height = 0;
        json.beginObject();
        while (json.hasNext()) {
            switch (field(seen)) {
                case "width" -> width = number(1);
                case "height" -> height = number(1);
                default -> throw new IllegalArgumentException("Unknown dimension");
            }
        }
        if (width == 0 || height == 0) throw new IllegalArgumentException("Required width and height");
        json.endObject();
        return new Size(width, height);
    }

    private Layout layout() throws IOException {
        var seen = new HashSet<String>();
        var grids = new HashMap<String, Size>();
        var slots = new HashSet<String>();
        json.beginObject();
        while (json.hasNext()) {
            switch (field(seen)) {
                case "grids" -> {
                    json.beginObject();
                    while (json.hasNext()) {
                        String name = json.nextName();
                        if (grids.putIfAbsent(name, size()) != null) {
                            throw new IllegalArgumentException("Duplicate grid " + name);
                        }
                    }
                    json.endObject();
                }
                case "slots" -> {
                    json.beginArray();
                    while (json.hasNext()) {
                        expect(JsonToken.STRING);
                        String name = json.nextString();
                        if (!slots.add(name)) throw new IllegalArgumentException("Duplicate slot " + name);
                    }
                    json.endArray();
                }
                default -> throw new IllegalArgumentException("Unknown layout field");
            }
        }
        if (seen.size() != 2) throw new IllegalArgumentException("Required grids and slots");
        var layout = new Layout(grids, slots);
        json.endObject();
        return layout;
    }
}
