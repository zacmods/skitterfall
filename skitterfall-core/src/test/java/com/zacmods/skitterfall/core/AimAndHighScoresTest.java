package com.zacmods.skitterfall.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class AimAndHighScoresTest {
    @Test
    void lookingStraightAheadPicksTheColumnInFront() {
        assertEquals(OptionalInt.of(12), Aim.column(12.5, 25, 0, 1, 24));
    }

    @Test
    void turningPicksTheColumnUnderTheCrosshair() {
        // 45 degrees to the right from 5 blocks away: 5 blocks along.
        assertEquals(OptionalInt.of(17), Aim.column(12.5, 5, 1, 1, 24));
        assertEquals(OptionalInt.of(7), Aim.column(12.5, 5, -1, 1, 24));
    }

    @Test
    void lookingPastAnEdgeKeepsTheShipAtThatEdge() {
        assertEquals(OptionalInt.of(23), Aim.column(12.5, 50, 1, 1, 24));
        assertEquals(OptionalInt.of(0), Aim.column(12.5, 50, -1, 1, 24));
    }

    @Test
    void lookingAwayDoesNothing() {
        assertTrue(Aim.column(12.5, 25, 0, -1, 24).isEmpty());
        assertTrue(Aim.column(12.5, 25, 1, 0, 24).isEmpty());
    }

    @Test
    void worksFromBehindTheBoardToo() {
        assertEquals(OptionalInt.of(12), Aim.column(12.5, -25, 0, -1, 24));
    }

    @Test
    void highScoresSortSaveAndLoad() {
        HighScores t = new HighScores();
        assertEquals(0, t.submit(new HighScores.Entry("Zero", 0, 1, Difficulty.EASY)));
        assertEquals(1, t.submit(new HighScores.Entry("A", 100, 2, Difficulty.EASY)));
        assertEquals(1, t.submit(new HighScores.Entry("B|;", 300, 4, Difficulty.HARD)));
        assertEquals(2, t.submit(new HighScores.Entry("C", 200, 3, Difficulty.NORMAL)));
        assertEquals("B__", t.entries().get(0).player());
        assertEquals(t.entries(), HighScores.load(t.save()).entries());
        assertTrue(HighScores.load("junk;a|b|c|d;").isEmpty());
    }
}
