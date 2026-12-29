package com.zacmods.skitterfall.core;

/**
 * Sizes, timings and points. These are the numbers to change while tuning how the game feels.
 * All times are in Minecraft ticks (20 per second).
 */
public final class GameRules {
    /** Board size in blocks. Fits the view from about 25 blocks back. */
    public static final int WIDTH = 24;
    public static final int HEIGHT = 28;

    public static final int LIVES = 3;

    /** Squares a shot climbs each tick. Every square on the way is checked, so shots can't skip one. */
    public static final int SHOT_SPEED = 2;
    /** Shots that can be in the air at once. Missing costs you: the next shot has to wait. */
    public static final int MAX_SHOTS = 2;
    /** Ticks between shots while fire is held. */
    public static final int FIRE_INTERVAL = 5;

    /** Hits an obstacle takes before it breaks. */
    public static final int OBSTACLE_HITS = 3;
    /** No obstacle starts below this row, so there's always some room to shoot from. */
    public static final int LOWEST_START_OBSTACLE = 4;
    /** Obstacles added at the start of each wave after the first. */
    public static final int OBSTACLES_PER_WAVE = 5;

    /** The creature grows by one segment each wave, up to this. */
    public static final int MAX_LENGTH = 18;
    /** The creature gets one tick per square faster every this many waves, down to {@link #MIN_STEP_TICKS}. */
    public static final int WAVES_PER_SPEEDUP = 2;
    public static final int MIN_STEP_TICKS = 2;

    /** Squares the ship can move in a tick when steering by looking. */
    public static final int SHIP_SPEED = 1;
    /** Ticks a held arrow key waits between squares (arrow-key steering). */
    public static final int KEY_MOVE_INTERVAL = 2;

    /** Pause before a wave drops in, and after losing a life. */
    public static final int WAVE_DELAY = 30;
    public static final int LIFE_LOST_DELAY = 50;

    public static final int BODY_POINTS = 10;
    public static final int HEAD_POINTS = 50;
    public static final int OBSTACLE_POINTS = 1;
    /** For clearing wave n: this times n. */
    public static final int WAVE_POINTS = 100;

    private GameRules() {
    }

    /** Ticks per square for a wave (1 is the first). */
    public static int stepTicks(Difficulty difficulty, int wave) {
        return Math.max(MIN_STEP_TICKS, difficulty.startStepTicks() - (wave - 1) / WAVES_PER_SPEEDUP);
    }

    /** Segments in a wave's creature. */
    public static int length(Difficulty difficulty, int wave) {
        return Math.min(MAX_LENGTH, difficulty.startLength() + wave - 1);
    }
}
