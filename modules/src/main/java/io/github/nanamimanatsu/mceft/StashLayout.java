package io.github.nanamimanatsu.mceft;

record StashLayout(float scale, int left, int top, int height) {
    static final int WIDTH = 1920, X = 1265, Y = 79, CELL = 63, COLUMNS = 10;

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
