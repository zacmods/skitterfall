package com.zacmods.skitterfall.core;

/**
 * The presets. The board is the same size on each; what changes is how fast the creature crawls,
 * how long it starts, and how many obstacles are in its way (more obstacles bring it down sooner).
 */
public enum Difficulty {
    EASY(6, 8, 18),
    NORMAL(5, 10, 26),
    HARD(4, 12, 34);

    private final int startStepTicks;
    private final int startLength;
    private final int obstacles;

    Difficulty(int startStepTicks, int startLength, int obstacles) {
        this.startStepTicks = startStepTicks;
        this.startLength = startLength;
        this.obstacles = obstacles;
    }

    /** Ticks the creature takes to crawl one square in wave 1. */
    public int startStepTicks() {
        return startStepTicks;
    }

    /** Segments in the wave 1 creature, head included. */
    public int startLength() {
        return startLength;
    }

    /** Obstacles on the board when a game starts. */
    public int obstacles() {
        return obstacles;
    }
}
