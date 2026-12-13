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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StashTest {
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
        assertEquals(4, parts.items().size());
        assertEquals("stale", send(rotated, split).status());
        var part = parts.items().stream().filter(e -> e.quantity() == 3).findFirst().orElseThrow();
        var merged = send(parts, "merge " + part.id() + " " + stack).view();
        assertEquals(rotated.items(), merged.items());
        assertEquals("rejected", send(merged, "move " + bag + " root main 10 12 0").status());
        assertEquals("rejected", send(merged, "split bad").status());
        assertEquals(merged, enter(a));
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
            var response = new StashChannel.Response(request.request(), new StashService.Reply("opened", seed(a)));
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
