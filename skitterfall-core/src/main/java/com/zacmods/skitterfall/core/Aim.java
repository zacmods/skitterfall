package com.zacmods.skitterfall.core;

import java.util.OptionalInt;

/** Look-to-steer: which column of the board the player's crosshair is over. */
public final class Aim {
    private Aim() {
    }

    /**
     * The board is a flat upright wall, so the column only depends on turning left and right, never on
     * looking up or down: the player can watch the sky and still steer.
     *
     * @param alongBoard   where the player stands, in blocks to the right of the board's left edge
     * @param toBoard      blocks from the player forward to the board (negative if they stand behind it)
     * @param lookRight    how much of the look direction points along the board, to the right
     * @param lookForward  how much of the look direction points at the board
     * @return the column, clamped to the board's edges, or empty if the player is looking away from it
     */
    public static OptionalInt column(double alongBoard, double toBoard, double lookRight, double lookForward, int width) {
        if (Math.abs(lookForward) < 1.0e-3 || Math.abs(toBoard) < 1.0e-3 || lookForward > 0 != toBoard > 0) {
            return OptionalInt.empty();
        }
        double at = alongBoard + lookRight * (toBoard / lookForward);
        return OptionalInt.of((int) Math.max(0, Math.min(width - 1, Math.floor(at))));
    }
}
