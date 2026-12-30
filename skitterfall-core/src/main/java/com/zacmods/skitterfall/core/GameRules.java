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

    /** Blocks start dropping from the sky in this wave. */
    public static final int FALLING_FROM_WAVE = 2;
    /** Rows above the board where a falling block appears, so it can be seen coming. */
    public static final int FALLING_START_ABOVE = 8;
    /** Ticks a falling block takes to drop one square. */
    public static final int FALLING_STEP_TICKS = 2;
    /** Wait before the game's first falling block, from when wave {@link #FALLING_FROM_WAVE} starts moving. */
    public static final int FALLING_FIRST_WAIT = 80;
    /** Longest and shortest wait between falling blocks, before the random part. Each wave is a step shorter. */
    public static final int FALLING_LONGEST_WAIT = 220;
    public static final int FALLING_SHORTEST_WAIT = 100;
    public static final int FALLING_WAIT_STEP = 20;
    public static final int FALLING_RANDOM_WAIT = 80;
    /** One in this many falling blocks comes down right over the ship. */
    public static final int FALLING_AIMED = 3;
    /** A falling block leaves an obstacle in one in this many of the empty squares it passes. */
    public static final int FALLING_TRAIL = 7;
    public static final int FALLING_POINTS = 75;

    /**
     * The row the bonus target crosses: above the board, so it's never behind an obstacle, with a row's gap
     * so it stands out. Shots fly this high.
     */
    public static final int BONUS_ROW = HEIGHT + 1;
    /** Columns it reaches either side of its middle; a shot anywhere across it counts. */
    public static final int BONUS_REACH = 1;
    /** Ticks it takes to fly one square. */
    public static final int BONUS_STEP_TICKS = 3;
    /** Wait before a game's first one, then the wait between them, before the random part. */
    public static final int BONUS_FIRST_WAIT = 160;
    public static final int BONUS_WAIT = 450;
    public static final int BONUS_RANDOM_WAIT = 300;
    /** Worth this, plus a bit more each wave so it stays worth chasing. */
    public static final int BONUS_POINTS = 200;
    public static final int BONUS_POINTS_PER_WAVE = 50;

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

    /** Shortest wait before the next falling block in a wave; up to {@link #FALLING_RANDOM_WAIT} is added. */
    public static int fallingWait(int wave) {
        return Math.max(FALLING_SHORTEST_WAIT, FALLING_LONGEST_WAIT - FALLING_WAIT_STEP * (wave - FALLING_FROM_WAVE));
    }

    /** Segments in a wave's creature. */
    public static int length(Difficulty difficulty, int wave) {
        return Math.min(MAX_LENGTH, difficulty.startLength() + wave - 1);
    }
}
