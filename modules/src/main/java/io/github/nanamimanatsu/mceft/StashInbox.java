package io.github.nanamimanatsu.mceft;

import io.github.nanamimanatsu.mceft.storage.StashService.View;
import java.util.UUID;

/** Client main thread. Only the latest request may change the displayed session. */
final class StashInbox {
    private UUID pending;
    private View view;
    private boolean screen;

    private String status = "";
    boolean waiting() { return pending != null; }
    String status() { return status; }
    boolean showing() { return screen; }
    View view() { return view; }

    StashChannel.Request openScreen() {
        screen = true;
        return begin("enter");
    }

    StashChannel.Request begin(String command) {
        if (view == null && !"enter".equals(command)) throw new IllegalStateException("Enter first");
        pending = UUID.randomUUID();
        var request = new StashChannel.Request(pending, view == null ? new UUID(0, 0) : view.session(),
                view == null ? -1 : view.version(), command);
        if ("leave".equals(command)) {
            screen = false;
            view = null;
        }
        return request;
    }

    boolean accept(StashChannel.Response response) {
        if (!response.request().equals(pending)) return false;
        pending = null;
        status = response.reply().status();
        view = response.reply().view();
        if (view == null) screen = false;
        return true;
    }

    void clear() {
        screen = false;
        pending = null;
        view = null;
    }
}
