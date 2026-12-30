package com.zacmods.skitterfall.core;

/**
 * What happened during a tick. The Minecraft side drains these after each tick and turns them into
 * effects and sounds. Where things are is read from the game itself, not from events.
 */
public sealed interface GameEvent {

    /** A new wave's creature is hanging in the sky, about to come down. Not sent when a wave restarts after {@link LifeLost}. */
    record WaveStarted(int wave) implements GameEvent {
    }

    record ShotFired(Pos at) implements GameEvent {
    }

    /** A segment was hit. It leaves an obstacle at {@code at}, and anything behind it crawls on by itself. */
    record SegmentHit(int id, Pos at, boolean head, int points) implements GameEvent {
    }

    /** An obstacle was hit; {@code hitsLeft} 0 means it broke. */
    record ObstacleHit(Pos at, int hitsLeft) implements GameEvent {
    }

    /** The creature came down through an obstacle and crushed it. */
    record ObstacleCrushed(Pos at) implements GameEvent {
    }

    /** Every segment is gone. */
    record WaveCleared(int wave, int points) implements GameEvent {
    }

    /** A block has appeared in the sky and is coming down; {@code first} is true once per game. */
    record BlockFalling(Pos at, boolean first) implements GameEvent {
    }

    /** A falling block was shot out of the air. */
    record FallingHit(int id, Pos at, int points) implements GameEvent {
    }

    /** A falling block reached the bottom row and missed the ship. */
    record FallingMissed(Pos at) implements GameEvent {
    }

    /** The bonus target has started across; {@code first} is true once per game. */
    record BonusAppeared(Pos at, boolean first) implements GameEvent {
    }

    /** The bonus target was hit; {@code at} is its middle. */
    record BonusHit(int id, Pos at, int points) implements GameEvent {
    }

    record LifeLost(Pos at, int livesLeft, Cause cause) implements GameEvent {
    }

    enum Cause {
        /** A creature reached the bottom row. */
        CREATURE,
        /** A falling block came down on the ship. */
        FALLING_BLOCK
    }

    record GameOver(Reason reason, long score, int wave) implements GameEvent {
    }

    enum Reason {
        /** Out of lives. */
        LANDED,
        /** Stopped from the Remote, a command or the base. */
        STOPPED
    }
}
