package com.zacmods.skitterfall.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RewardsTest {
    @Test
    void nothingScoredNothingEarned() {
        for (Difficulty d : Difficulty.values()) {
            assertTrue(Rewards.forGame(0, d).isEmpty());
            assertTrue(Rewards.forGame(-5, d).isEmpty());
        }
        assertTrue(Rewards.forGame(49, Difficulty.NORMAL).isEmpty());
    }

    @Test
    void rewardsGrowWithTheScore() {
        assertEquals(new Rewards(1, 0), Rewards.forGame(50, Difficulty.NORMAL));
        assertEquals(new Rewards(59, 0), Rewards.forGame(2999, Difficulty.NORMAL));
        assertEquals(new Rewards(60, 1), Rewards.forGame(3000, Difficulty.NORMAL));
        assertEquals(new Rewards(186, 3), Rewards.forGame(9300, Difficulty.NORMAL));
    }

    @Test
    void theSameScorePaysMoreOnHarderSettings() {
        assertEquals(new Rewards(90, 1), Rewards.forGame(6000, Difficulty.EASY));
        assertEquals(new Rewards(120, 2), Rewards.forGame(6000, Difficulty.NORMAL));
        assertEquals(new Rewards(180, 3), Rewards.forGame(6000, Difficulty.HARD));
    }
}
