package com.zacmods.skitterfall.core;

/**
 * The obstacles on the board: how many hits each square's obstacle has left, 0 for none.
 * x runs left to right from 0, y runs up from 0 at the bottom, like Minecraft.
 */
public final class Field {
    private final int width;
    private final int height;
    private final int[] hits;

    public Field(int width, int height) {
        this.width = width;
        this.height = height;
        this.hits = new int[width * height];
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean inBounds(int x, int y) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    /** Hits left on the obstacle at a square; 0 if there's none, or the square is off the board. */
    public int get(int x, int y) {
        return inBounds(x, y) ? hits[y * width + x] : 0;
    }

    public void set(int x, int y, int hitsLeft) {
        if (!inBounds(x, y)) {
            throw new IndexOutOfBoundsException("(" + x + ", " + y + ")");
        }
        hits[y * width + x] = Math.max(0, hitsLeft);
    }

    public boolean isRowEmpty(int y) {
        for (int x = 0; x < width; x++) {
            if (get(x, y) > 0) {
                return false;
            }
        }
        return true;
    }

    public int count() {
        int n = 0;
        for (int h : hits) {
            if (h > 0) {
                n++;
            }
        }
        return n;
    }

    /** One digit per square, for saving. */
    String save() {
        StringBuilder b = new StringBuilder(hits.length);
        for (int h : hits) {
            b.append((char) ('0' + h));
        }
        return b.toString();
    }

    static Field load(int width, int height, String data) {
        if (data.length() != width * height) {
            throw new IllegalArgumentException("Wrong board size");
        }
        Field field = new Field(width, height);
        for (int i = 0; i < data.length(); i++) {
            int h = data.charAt(i) - '0';
            if (h < 0 || h > GameRules.OBSTACLE_HITS) {
                throw new IllegalArgumentException("Bad obstacle " + data.charAt(i));
            }
            field.hits[i] = h;
        }
        return field;
    }
}
