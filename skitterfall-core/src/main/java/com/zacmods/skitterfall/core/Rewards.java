package com.zacmods.skitterfall.core;

/**
 * What a finished game earns in Survival. It goes by score, so it grows with skill, and is adjusted for
 * difficulty: Easy games last longer and score higher, and shouldn't pay better than Hard ones.
 *
 * @param experience experience points
 * @param emeralds   emeralds
 */
public record Rewards(int experience, int emeralds) {
    /** Adjusted points for each experience point. */
    public static final int POINTS_PER_XP = 50;
    /** Adjusted points for each emerald. */
    public static final int POINTS_PER_EMERALD = 3000;

    public static final Rewards NONE = new Rewards(0, 0);

    public static Rewards forGame(long score, Difficulty difficulty) {
        if (score <= 0) {
            return NONE;
        }
        long points = score * percent(difficulty) / 100;
        return new Rewards((int) Math.min(Integer.MAX_VALUE, points / POINTS_PER_XP),
                (int) Math.min(Integer.MAX_VALUE, points / POINTS_PER_EMERALD));
    }

    /** How much of the score counts, as a percentage. */
    public static int percent(Difficulty difficulty) {
        return switch (difficulty) {
            case EASY -> 75;
            case NORMAL -> 100;
            case HARD -> 150;
        };
    }

    public boolean isEmpty() {
        return experience == 0 && emeralds == 0;
    }
}
