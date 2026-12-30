package com.pearhub.core.config;

import java.util.Arrays;

public class CrosshairConfig {
    public boolean enabled, outline = true, dynamicHideInF5 = true;
    public String activePreset = "default";
    public int gridSize = 16, color = 0xFF76C945;
    public float opacity = 1.0f;
    public boolean[] pixels = new boolean[256];

    // Parametric styles & advanced controls (backward compatible with legacy JSON profiles)
    public String style = "CROSS"; // "CROSS", "DOT", "CIRCLE", "SQUARE", "TSHAPE", "CUSTOM"
    public float lineLength = 5.0f;
    public float thickness = 2.0f;
    public float gap = 3.0f;
    public float outlineThickness = 1.0f;
    public int outlineColor = 0xFF000000;
    public boolean centerDot = false;
    public float dotSize = 2.0f;
    public int dotColor = 0xFFFFFFFF;
    public boolean dynamic = false;
    public boolean targetEntityColorEnabled = false;
    public int targetEntityColor = 0xFFEB5757;

    public CrosshairConfig() {
        // Default symmetric 16x16 cross with a 2x2 center gap
        for (int i = 3; i <= 6; i++) {
            setPixel(7, i, true);
            setPixel(8, i, true);
            setPixel(i, 7, true);
            setPixel(i, 8, true);
        }
        for (int i = 9; i <= 12; i++) {
            setPixel(7, i, true);
            setPixel(8, i, true);
            setPixel(i, 7, true);
            setPixel(i, 8, true);
        }
    }

    public void ensureBuffer() {
        if (gridSize <= 0) {
            gridSize = 16;
        } else if (gridSize > 256) {
            gridSize = 256;
        }
        int expected = gridSize * gridSize;
        if (pixels == null || pixels.length != expected) {
            boolean[] next = new boolean[expected];
            if (pixels != null) {
                System.arraycopy(pixels, 0, next, 0, Math.min(pixels.length, expected));
            }
            pixels = next;
        }
    }

    private boolean valid(int x, int y) {
        return x >= 0 && y >= 0 && x < gridSize && y < gridSize;
    }

    public boolean getPixel(int x, int y) {
        ensureBuffer();
        return valid(x, y) && pixels[y * gridSize + x];
    }

    public void setPixel(int x, int y, boolean val) {
        ensureBuffer();
        if (valid(x, y)) {
            pixels[y * gridSize + x] = val;
        }
    }

    public void clear() {
        ensureBuffer();
        Arrays.fill(pixels, false);
    }

    /**
     * Resamples the pixel grid cleanly to n x n:
     * - Upscaling uses nearest-neighbor mapping (exact 2x/4x preservation for 16->32->64).
     * - Downscaling OR-pools each source cell block so thin 1px crosshairs never vanish.
     */
    public void resize(int n) {
        if (n < 1 || n > 256) {
            throw new IllegalArgumentException("Invalid grid size");
        }
        ensureBuffer();
        if (n == gridSize) {
            return;
        }
        int old = gridSize;
        boolean[] src = pixels;
        boolean[] next = new boolean[n * n];

        if (n > old) {
            for (int y = 0; y < n; y++) {
                int sy = Math.min(old - 1, (int) Math.floor(((y + 0.5) * old) / n));
                for (int x = 0; x < n; x++) {
                    int sx = Math.min(old - 1, (int) Math.floor(((x + 0.5) * old) / n));
                    next[y * n + x] = src[sy * old + sx];
                }
            }
        } else {
            for (int y = 0; y < n; y++) {
                int y0 = (y * old) / n;
                int y1 = Math.max(y0 + 1, ((y + 1) * old) / n);
                for (int x = 0; x < n; x++) {
                    int x0 = (x * old) / n;
                    int x1 = Math.max(x0 + 1, ((x + 1) * old) / n);
                    boolean on = false;
                    for (int sy = y0; sy < y1 && sy < old && !on; sy++) {
                        for (int sx = x0; sx < x1 && sx < old; sx++) {
                            if (src[sy * old + sx]) {
                                on = true;
                                break;
                            }
                        }
                    }
                    next[y * n + x] = on;
                }
            }
        }

        gridSize = n;
        pixels = next;
    }
}
