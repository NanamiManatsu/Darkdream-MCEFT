package io.github.nanamimanatsu.mceft;

record StashLayout(float scale, int left, int top, int height) {
    static final int WIDTH = 1920, X = 1265, Y = 79, CELL = 63, COLUMNS = 10;

    record ContainerPanel(int rig, int pockets, int bag, int secure, int bottom) {
        // Grid heights include internal gutters, excluding the header. Zero means unequipped.
        static ContainerPanel measure(int rigHeight, int bagHeight, int secureHeight) {
            int rig = 84;
            int pockets = rig + 20 + Math.max(128, rigHeight) + 24;
            int bag = pockets + 20 + 2 * CELL + 24;
            int secure = bag + 20 + Math.max(128, bagHeight) + 24;
            return new ContainerPanel(rig, pockets, bag, secure, secure + 20 + Math.max(128, secureHeight) + 14);
        }
    }

    enum Action { SELECT, INSPECT, OPEN }

    record Click(java.util.UUID id, long millis) {
        Action action(Click first, boolean container) {
            if (!follows(first)) return Action.SELECT;
            return container ? Action.OPEN : Action.INSPECT;
        }

        boolean follows(Click first) {
            return first != null && id.equals(first.id) && millis >= first.millis && millis - first.millis <= 300;
        }
    }

    static StashLayout fit(int width, int height) {
        float scale = Math.min(width / (float) WIDTH, height / 1080f);
        int logicalHeight = Math.min(1200, Math.round(height / scale));
        return new StashLayout(scale, Math.round((width - WIDTH * scale) / 2),
                Math.round((height - logicalHeight * scale) / 2), logicalHeight);
    }

    int x(double screenX) { return (int) Math.floor((screenX - left) / scale); }
    int y(double screenY) { return (int) Math.floor((screenY - top) / scale); }
    int screenX(int x) { return Math.round(left + scale * x); }
    int screenY(int y) { return Math.round(top + scale * y); }
    int bottom() { return height - 131; }
    int gridHeight() { return bottom() - Y; }

    boolean inside(int x, int y) {
        return x >= X && x < X + CELL * COLUMNS && y >= Y && y < bottom();
    }
}
