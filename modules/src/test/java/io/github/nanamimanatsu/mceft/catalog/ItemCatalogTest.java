package io.github.nanamimanatsu.mceft.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class ItemCatalogTest {
    @TempDir Path directory;

    private static final String SAMPLE = """
            [{"key":"mceft:tag","revision":1,"size":{"width":1,"height":2},
              "weightGrams":20,"maxStack":5,"rotatable":false,"layout":{"grids":{},"slots":[]}}]
            """;

    private void write(String name, String text) throws IOException {
        Files.writeString(directory.resolve(name), text);
    }

    @Test void loadsBuiltInsWithoutCreatingAConfigDirectory() throws IOException {
        var absent = directory.resolve("missing");
        var catalog = ItemCatalog.load(absent);
        assertEquals(6, catalog.revisionCount());
        assertFalse(Files.exists(absent));
        assertEquals(2, catalog.find("mceft:canvas_pack", 1).orElseThrow().layout().grids().size());
        assertTrue(catalog.latest("mceft:unknown").isEmpty());
        assertTrue(catalog.find("mceft:cell", 2).isEmpty());
    }

    @Test void createsDistinctUnplacedInstancesWithExplicitState() throws IOException {
        var catalog = ItemCatalog.load(directory);
        var first = catalog.create("mceft:cell", 1, OptionalInt.of(40));
        var second = catalog.create("mceft:cell", 1, OptionalInt.of(0));
        assertNotEquals(first.id(), second.id());
        assertSame(first.template(), second.template());
        assertEquals(40, first.chargePercent().orElseThrow());
        assertEquals(0, first.version());
        assertThrows(IllegalArgumentException.class, () -> catalog.create("mceft:none", 1, OptionalInt.empty()));
        assertThrows(IllegalArgumentException.class, () -> catalog.create("mceft:cell", 2, OptionalInt.empty()));
        assertThrows(IllegalArgumentException.class, () -> catalog.create("mceft:cell", 1, OptionalInt.of(-1)));
    }

    @Test void latestUsesNumericalRevisionAndOldDefinitionsRemainQueryable() throws IOException {
        write("a.json", SAMPLE.replace("\"revision\":1", "\"revision\":10"));
        write("z.json", SAMPLE);
        write("ignore.txt", "invalid");
        var catalog = ItemCatalog.load(directory);
        assertEquals(8, catalog.revisionCount());
        assertEquals(1, catalog.find("mceft:tag", 1).orElseThrow().revision());
        assertEquals(10, catalog.create("mceft:tag", 2, OptionalInt.empty()).template().revision());
    }

    @Test void refusesToOverwriteBuiltInsOrSilentlySkipABrokenFile() throws IOException {
        write("a.json", SAMPLE);
        var previous = ItemCatalog.load(directory);
        write("b.json", SAMPLE.replace("mceft:tag", "mceft:cell"));
        var ex = assertThrows(IOException.class, () -> ItemCatalog.load(directory));
        assertTrue(ex.getMessage().contains("b.json"));
        assertTrue(ex.getMessage().contains("/mceft/items.json"));
        assertEquals(7, previous.revisionCount());
        assertTrue(previous.latest("mceft:tag").isPresent());
    }

    @Test void rejectsDuplicatesWithinOneFileAndAcrossFiles() throws IOException {
        String item = SAMPLE.trim().substring(1, SAMPLE.trim().length() - 1);
        write("a.json", "[" + item + "," + item + "]");
        var ex = assertThrows(IOException.class, () -> ItemCatalog.load(directory));
        assertTrue(ex.getMessage().contains("$[1]"));
        write("a.json", SAMPLE);
        write("b.json", SAMPLE);
        ex = assertThrows(IOException.class, () -> ItemCatalog.load(directory));
        assertTrue(ex.getMessage().contains("a.json"));
        assertTrue(ex.getMessage().contains("b.json"));
    }

    @Test void rejectsMalformedStructureAndCoercion() throws IOException {
        for (String invalid : List.of("", "[]", "{}", "[null]", SAMPLE + "[]",
                SAMPLE.replace("false", "\"false\""), SAMPLE.replace("false", "null"),
                SAMPLE.replace("20", "\"20\""), SAMPLE.replace("20", "1.5"),
                SAMPLE.replace("20", "2147483648"), SAMPLE.replace("20", "-1"),
                SAMPLE.replace("\"weightGrams\":20,", ""), SAMPLE.replace("weightGrams", "weight"),
                SAMPLE.replace("20", "20,\"weightGrams\":10"),
                SAMPLE.replace("\"width\":1", "\"width\":0"),
                SAMPLE.replace("mceft:tag", "Invalid Key"))) {
            write("bad.json", invalid);
            var ex = assertThrows(IOException.class, () -> ItemCatalog.load(directory), invalid);
            assertTrue(ex.getMessage().contains("bad.json"), ex.getMessage());
        }
    }

    @Test void rejectsRepeatedSlotNamesAndStackableContainers() throws IOException {
        String slots = SAMPLE.replace("\"slots\":[]", "\"slots\":[\"label\"]");
        write("slots.json", slots);
        assertThrows(IOException.class, () -> ItemCatalog.load(directory));
        slots = slots.replace("\"maxStack\":5", "\"maxStack\":1");
        write("slots.json", slots.replace("[\"label\"]", "[\"label\",\"label\"]"));
        assertThrows(IOException.class, () -> ItemCatalog.load(directory));
        write("slots.json", slots);
        assertTrue(ItemCatalog.load(directory).latest("mceft:tag").orElseThrow().layout().slots().contains("label"));
    }

    @Test void reportsFieldPathForInvalidNestedValue() throws IOException {
        write("nested.json", SAMPLE.replace("\"height\":2", "\"height\":-1"));
        var ex = assertThrows(IOException.class, () -> ItemCatalog.load(directory));
        assertTrue(ex.getMessage().contains("$[0].size.height"), ex.getMessage());
    }
}
