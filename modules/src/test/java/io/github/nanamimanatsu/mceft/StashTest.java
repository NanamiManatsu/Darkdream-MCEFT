package io.github.nanamimanatsu.mceft;

import io.github.nanamimanatsu.mceft.catalog.ItemCatalog;
import io.github.nanamimanatsu.mceft.storage.StashService;
import io.github.nanamimanatsu.mceft.storage.StashService.View;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import io.github.nanamimanatsu.mceft.domain.*;
import io.github.nanamimanatsu.mceft.storage.RaidStore;

import static org.junit.jupiter.api.Assertions.*;

class StashTest {
    @Test void doubleClickRequiresSameContainerWithinWindow() {
        var id = UUID.randomUUID();
        var first = new StashLayout.Click(id, 100);
        assertFalse(first.follows(null));
        assertTrue(new StashLayout.Click(id, 400).follows(first));
        assertFalse(new StashLayout.Click(id, 401).follows(first));
        assertFalse(new StashLayout.Click(UUID.randomUUID(), 200).follows(first));
    }

    @Test void unequippedContainersCollapseWithoutReservingGridSpace() {
        var empty = StashLayout.ContainerPanel.measure(0, 0, 0);
        assertEquals(24, empty.pockets() - empty.rig() - 148);
        assertEquals(24, empty.secure() - empty.bag() - 148);
        assertTrue(empty.bottom() <= StashLayout.fit(1440, 810).bottom());
        var full = StashLayout.ContainerPanel.measure(259, 315, 189);
        assertEquals(131, full.pockets() - empty.pockets());
        assertEquals(131 + 187, full.secure() - empty.secure());
        assertEquals(131 + 187 + 61, full.bottom() - empty.bottom());
    }

    @Test void fitUsesBothAxesAndKeepsGridClipped() {
        for (int[] wh : new int[][]{{960,540}, {480,300}, {1280,540}, {320,200}}) {
            var l = StashLayout.fit(wh[0], wh[1]);
            assertTrue(l.screenX(1920) <= wh[0] && l.screenY(l.height()) <= wh[1]);
            assertTrue(l.inside(l.x(l.screenX(1300)), l.y(l.screenY(135))));
            assertFalse(l.inside(1895, 140));
            assertFalse(l.inside(1300, l.bottom()));
        }
    }

    @TempDir Path temp;
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    private StashService service;
    private ItemCatalog catalog;
    private Path dir;

    @BeforeEach void setup() throws IOException {
        dir = temp.resolve("stashes");
        catalog = ItemCatalog.load(temp.resolve("items"));
        service = new StashService(dir, catalog);
    }

    @AfterEach void close() throws IOException { service.close(); }

    private View enter(UUID player) throws IOException {
        return service.handle(player, false, null, -1, "enter").view();
    }

    private View seed(UUID player) throws IOException {
        return service.handle(player, true, enter(player).session(), 0, "sample").view();
    }

    private StashService.Reply send(View view, String command) throws IOException {
        return service.handle(a, false, view.session(), view.version(), command);
    }

    private static UUID item(View view, String key) {
        return view.items().stream().filter(e -> e.template().key().equals("mceft:" + key))
                .findFirst().orElseThrow().id();
    }

    @Test void equipmentKeepsContentsAcrossSessionsAndRejectsForeignAndRepeatedRequests() throws IOException {
        var v = seed(a);
        var other = seed(b);
        var bag = item(v, "canvas_pack");
        var cell = item(v, "cell");
        assertEquals("rejected", send(v, "equip " + cell).status());
        assertEquals("rejected", send(v, "equip " + item(other, "canvas_pack")).status());
        assertEquals("rejected", send(v, "unequip " + bag).status());
        var loaded = send(v, "move " + cell + " " + bag + " side 0 0 0").view();
        var worn = send(loaded, "equip " + bag).view();
        assertEquals(loaded.version()+1, worn.version());
        assertEquals("stale", send(loaded, "equip " + bag).status());
        assertEquals("rejected", send(worn, "equip " + bag).status());
        for (String key : List.of("field_rig", "safe_case")) worn = send(worn, "equip " + item(worn, key)).view();
        assertEquals(Set.of("bag", "rig", "secure"), worn.items().stream().map(StashService.Entry::slot)
                .filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet()));
        service.disconnect(a);
        assertEquals(worn.items(), enter(a).items());
        assertEquals(other, enter(b));
        service.close();
        service = new StashService(dir, catalog);
        var restored = enter(a);
        assertEquals(worn.items(), restored.items());
        var returned = send(restored, "unequip " + bag).view();
        assertEquals("stale", send(restored, "unequip " + bag).status());
        assertTrue(returned.items().stream().anyMatch(i -> bag.equals(i.id()) && i.grid()!=null && i.container()==null));
        assertTrue(returned.items().stream().anyMatch(i -> cell.equals(i.id()) && bag.equals(i.container())
                && i.grid().name().equals("side")));
        assertEquals(v.items().size(), returned.items().size());
    }

    @Test void legacyGridUpgradesWithoutOverwritingOccupiedSlotOrFullStash() throws IOException {
        var profile = new PlayerProfile(UUID.randomUUID(), a, new Parent.RootId(UUID.randomUUID()));
        var root = new InventoryRoot(profile.stashId(), new InventoryRoot.Stash(profile.profileId()),
                new Layout(Map.of("main", new Size(4,3)), Set.of()), 9);
        var first = catalog.create("mceft:canvas_pack", 1, OptionalInt.empty());
        var second = catalog.create("mceft:canvas_pack", 1, OptionalInt.empty());
        var bead = catalog.create("mceft:ceramic_bead", 1, OptionalInt.empty());
        var initial = new InventorySnapshot(List.of(profile), List.of(), List.of(root), List.of(first, second, bead),
                List.of(new Placement(first.id(), root.id(), new Placement.Grid("main",0,0,Placement.Rotation.NORMAL)),
                        new Placement(second.id(), root.id(), new Placement.Grid("main",2,0,Placement.Rotation.NORMAL)),
                        new Placement(bead.id(), first.id(), new Placement.Grid("main",0,0,Placement.Rotation.NORMAL))));
        Files.createDirectories(dir);
        try (var store = RaidStore.create(dir.resolve(a.toString()), initial)) {
            assertTrue(store.snapshot().root(root.id()).layout().slots().isEmpty());
        }
        var worn = send(enter(a), "equip " + first.id().value()).view();
        assertEquals(10, worn.version());
        assertEquals(new Size(4,3), worn.layout().grids().get("main"));
        assertEquals("rejected", send(worn, "equip " + second.id().value()).status());
        var blocked = send(worn, "move " + bead.id().value() + " root main 1 1 0").view();
        assertEquals(11, blocked.version());
        assertEquals("rejected", send(blocked, "unequip " + first.id().value()).status());
        assertEquals(blocked, enter(a));
        service.disconnect(a);
        assertEquals(blocked.items(), enter(a).items());
    }

    @Test void explicitEntryOnly() throws IOException {
        assertFalse(Files.exists(dir));
        assertNull(service.handle(b, false, null, 0, "list").view());
        assertFalse(Files.exists(dir));
        var v = enter(a);
        assertEquals(v, enter(a));
        assertEquals("rejected", send(v, "sample").status());
        assertFalse(Files.exists(dir.resolve(b.toString())));
        assertNull(send(v, "leave").view());
        assertNull(send(v, "list").view());
    }

    @Test void readsOldCheckpointWithoutStateFields() throws Exception {
        enter(a);
        service.disconnect(a);
        Path file = dir.resolve(a.toString()).resolve("inventory.v1");
        var lines = Files.readAllLines(file);
        var data = com.google.gson.JsonParser.parseString(lines.getFirst()).getAsJsonObject();
        String root = data.getAsJsonArray("roots").get(0).getAsJsonObject().get("id").toString();
        var id = UUID.randomUUID();
        data.getAsJsonArray("items").add(com.google.gson.JsonParser.parseString("""
                {"id":{"value":"%s"},"template":{"key":"mceft:cell","revision":1,
                "size":{"width":1,"height":2},"weightGrams":180,"maxStack":1,"rotatable":false,
                "layout":{"grids":{},"slots":[]}},"quantity":1,"chargePercent":72,"version":0}
                """.formatted(id)));
        data.getAsJsonArray("placements").add(com.google.gson.JsonParser.parseString("""
                {"item":{"value":"%s"},"parent":{"kind":"RootId","value":"%s"},
                "position":{"kind":"Grid","name":"main","x":0,"y":0,"rotation":"NORMAL"}}
                """.formatted(id, com.google.gson.JsonParser.parseString(root).getAsJsonObject().get("value").getAsString())));
        String body = data + "\n" + lines.get(1);
        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.writeString(file, body + "\n" + java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256").digest(bytes)));
        var cell = enter(a).items().getFirst();
        assertEquals(id, cell.id());
        assertEquals(72, cell.charge());
        assertEquals(0, cell.remaining());
        assertEquals(0, cell.durability());
    }

    @Test void crossPlayerAttempts() throws IOException {
        var left = seed(a);
        var right = seed(b);
        assertNull(service.handle(b, false, left.session(), left.version(), "list").view());
        var foreign = item(right, "cell");
        assertEquals("rejected", send(left, "move " + foreign + " root main 7 0 0").status());
        assertEquals("rejected", send(left, "move " + item(left, "cell") + " "
                + item(right, "canvas_pack") + " main 0 0 0").status());
        assertEquals(left, enter(a));
        assertEquals(right, enter(b));
    }

    @Test void nestedMoveStaleReplayAndRestart() throws IOException {
        var v = seed(a);
        var bag = item(v, "canvas_pack");
        String command = "move " + item(v, "cell") + " " + bag + " side 0 0 0";
        var moved = send(v, command).view();
        assertEquals(v.version() + 1, moved.version());
        assertEquals("stale", send(v, command).status());
        assertEquals("rejected", service.handle(a, true, v.session(), moved.version(), "sample").status());
        service.disconnect(a);
        assertNotEquals(v.session(), enter(a).session());
        assertNull(send(moved, "leave").view());
        assertEquals(moved.items(), enter(a).items());
        service.close();
        service = new StashService(dir, catalog);
        var restored = enter(a);
        assertEquals(moved.items(), restored.items());
        assertTrue(restored.items().stream().anyMatch(e -> bag.equals(e.container()) && e.charge() == 72));
        assertEquals(moved.version(), restored.version());
    }

    @Test void rotateSplitAndMerge() throws IOException {
        var v = seed(a);
        var bag = item(v, "canvas_pack");
        var stack = item(v, "ceramic_bead");
        var rotated = send(v, "move " + bag + " root main 4 5 90").view();
        assertEquals(v.version() + 1, rotated.version());
        String split = "split " + stack + " root main 0 0 0 3";
        var parts = send(rotated, split).view();
        assertEquals(7, parts.items().size());
        assertEquals("stale", send(rotated, split).status());
        var part = parts.items().stream().filter(e -> e.quantity() == 3).findFirst().orElseThrow();
        var merged = send(parts, "merge " + part.id() + " " + stack).view();
        assertEquals(rotated.items(), merged.items());
        assertEquals("rejected", send(merged, "move " + bag + " root main 10 12 0").status());
        assertEquals("rejected", send(merged, "split bad").status());
        assertEquals(merged, enter(a));
    }

    @Test void consumptionIsVersionedAndSurvivesMovingAndReopening() throws IOException {
        var initial = seed(a);
        var flask = item(initial, "flask");
        String use = "use " + flask + " ";
        var used = send(initial, use + 15).view();
        assertEquals("stale", send(initial, use + 15).status());
        for (int bad : new int[]{-1, 0, 46}) assertEquals("rejected", send(used, use + bad).status());
        var moved = send(used, "move " + flask + " root main 7 5 90").view();
        service.disconnect(a);
        var restored = enter(a);
        assertEquals(moved.items(), restored.items());
        assertTrue(restored.items().stream().anyMatch(i -> i.id().equals(flask) && i.remaining() == 45
                && i.durability() == 100 && i.quantity() == 1));
        var empty = send(restored, use + 45).view();
        assertEquals("rejected", send(empty, use + 1).status());
        assertEquals(flask, item(empty, "flask"));
    }

    @Test void rejectMismatchedProfile() throws IOException {
        seed(a);
        service.disconnect(a);
        Files.move(dir.resolve(a.toString()), dir.resolve(b.toString()));
        assertThrows(IOException.class, () -> enter(b));
    }

    @Test void wireRoundTripAndLateReplies() throws IOException {
        var inbox = new StashInbox();
        var request = inbox.begin("enter");
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            StashChannel.Request.CODEC.encode(bytes, request);
            assertEquals(request, StashChannel.Request.CODEC.decode(bytes));
            var sample = seed(a);
            var response = new StashChannel.Response(request.request(), send(sample, "equip " + item(sample, "canvas_pack")));
            StashChannel.Response.CODEC.encode(bytes, response);
            var decoded = StashChannel.Response.CODEC.decode(bytes);
            assertEquals(response, decoded);
            assertEquals(0, bytes.readableBytes());
            assertTrue(inbox.accept(decoded));
            var list = inbox.begin("list");
            assertEquals(decoded.reply().view().session(), list.session());
            inbox.begin("leave");
            assertFalse(inbox.accept(new StashChannel.Response(list.request(), decoded.reply())));
            var pending = inbox.begin("enter");
            inbox.clear();
            assertFalse(inbox.accept(new StashChannel.Response(pending.request(), decoded.reply())));
            assertThrows(IllegalStateException.class, () -> inbox.begin("list"));
        } finally {
            bytes.release();
        }
    }
}
