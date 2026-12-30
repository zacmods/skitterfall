package com.zacmods.skycrawler.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SkycrawlerGameTest {
    private static SkycrawlerGame started(long seed) {
        SkycrawlerGame game = new SkycrawlerGame(Difficulty.NORMAL, seed);
        game.start();
        return game;
    }

    /** A running game with exactly this field and these creatures ("dir,id:x:y,..." joined by "/"). */
    private static SkycrawlerGame scene(Field field, String creatures, int ship) {
        SkycrawlerGame game = SkycrawlerGame.load("v=1;difficulty=NORMAL;random=1;nextId=100;ship=" + ship
                + ";score=0;wave=1;lives=3;delay=0;step=0;field=" + field.save() + ";creatures=" + creatures);
        game.setPaused(false);
        return game;
    }

    private static Field empty() {
        return new Field(GameRules.WIDTH, GameRules.HEIGHT);
    }

    private static void tick(SkycrawlerGame game, int n) {
        for (int i = 0; i < n; i++) {
            game.tick();
        }
    }

    private static <T extends GameEvent> List<T> of(List<GameEvent> events, Class<T> type) {
        return events.stream().filter(type::isInstance).map(type::cast).toList();
    }

    @Test
    void startsWithTheCreatureHangingInTheSky() {
        SkycrawlerGame game = started(1);
        assertEquals(1, game.creatures().size());
        Creature c = game.creatures().get(0);
        assertEquals(Difficulty.NORMAL.startLength(), c.segments().size());
        assertTrue(c.segments().stream().allMatch(s -> s.pos().y() >= GameRules.HEIGHT));
        assertEquals(Difficulty.NORMAL.obstacles(), game.field().count());
        for (int y = 0; y < GameRules.LOWEST_START_OBSTACLE; y++) {
            assertTrue(game.field().isRowEmpty(y));
        }
        Pos head = c.head();
        tick(game, GameRules.WAVE_DELAY);
        assertEquals(head, game.creatures().get(0).head());
        tick(game, 1);
        assertEquals(new Pos(head.x(), head.y() - 1), game.creatures().get(0).head());
    }

    @Test
    void turnsAndComesDownAtWallsAndObstacles() {
        Field field = empty();
        field.set(10, 20, 3);
        SkycrawlerGame game = scene(field, "1,1:9:20,2:8:20", 0);
        tick(game, 1);
        Creature c = game.creatures().get(0);
        assertEquals(new Pos(9, 19), c.head());
        assertEquals(-1, c.direction());
        assertEquals(new Pos(9, 20), c.segments().get(1).pos());
        tick(game, game.stepTicks());
        assertEquals(new Pos(8, 19), game.creatures().get(0).head());

        SkycrawlerGame wall = scene(empty(), "-1,1:0:20", 5);
        tick(wall, 1);
        assertEquals(new Pos(0, 19), wall.creatures().get(0).head());
        assertEquals(1, wall.creatures().get(0).direction());
    }

    @Test
    void crushesAnObstacleItComesDownOn() {
        Field field = empty();
        field.set(0, 19, 3);
        SkycrawlerGame game = scene(field, "-1,1:0:20", 5);
        tick(game, 1);
        assertEquals(0, game.field().get(0, 19));
        assertEquals(1, of(game.drainEvents(), GameEvent.ObstacleCrushed.class).size());
    }

    @Test
    void hittingTheMiddleCutsItInTwoAndLeavesAnObstacle() {
        // Crawling right along row 5: head at 14, tail at 10. The shot starts in row 0 and reaches row 5.
        SkycrawlerGame game = scene(empty(), "1,1:14:5,2:13:5,3:12:5,4:11:5,5:10:5", 12);
        game.press(Input.FIRE);
        game.release(Input.FIRE);
        List<GameEvent> events = new ArrayList<>();
        for (int i = 0; i < 6 && of(events, GameEvent.SegmentHit.class).isEmpty(); i++) {
            game.tick();
            events.addAll(game.drainEvents());
        }
        GameEvent.SegmentHit hit = of(events, GameEvent.SegmentHit.class).get(0);
        assertEquals(new Pos(12, 5), hit.at());
        assertFalse(hit.head());
        assertEquals(GameRules.OBSTACLE_HITS, game.field().get(12, 5));
        assertEquals(2, game.creatures().size());
        int total = game.creatures().stream().mapToInt(c -> c.segments().size()).sum();
        assertEquals(4, total);
        // The rear part was crawling right, straight at the new obstacle.
        assertEquals(1, game.creatures().get(1).direction());
        assertEquals(GameRules.BODY_POINTS, game.score());
    }

    @Test
    void theHeadIsWorthMoreAndTheNextSegmentTakesOver() {
        SkycrawlerGame game = scene(empty(), "1,1:12:2,2:11:2,3:10:2", 13);
        game.press(Input.FIRE);
        tick(game, 2);
        assertEquals(GameRules.HEAD_POINTS, game.score());
        assertEquals(1, game.creatures().size());
        assertEquals(2, game.creatures().get(0).segments().get(0).id());
    }

    @Test
    void obstaclesTakeSeveralHits() {
        Field field = empty();
        field.set(4, 3, GameRules.OBSTACLE_HITS);
        SkycrawlerGame game = scene(field, "1,1:12:25", 4);
        game.press(Input.FIRE);
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < 40 && game.field().get(4, 3) > 0; i++) {
            game.tick();
            of(game.drainEvents(), GameEvent.ObstacleHit.class).forEach(e -> left.add(e.hitsLeft()));
        }
        assertEquals(List.of(2, 1, 0), left);
        assertEquals(GameRules.OBSTACLE_POINTS, game.score());
    }

    @Test
    void reachingTheBottomCostsALifeAndTheWaveStartsAgain() {
        SkycrawlerGame game = scene(empty(), "-1,1:0:1,2:1:1", 12);
        tick(game, 1);
        GameEvent.LifeLost lost = of(game.drainEvents(), GameEvent.LifeLost.class).get(0);
        assertEquals(new Pos(0, 0), lost.at());
        assertEquals(GameEvent.Cause.CREATURE, lost.cause());
        assertEquals(2, game.lives());
        assertFalse(game.isOver());
        assertEquals(1, game.wave());
        assertEquals(Difficulty.NORMAL.startLength(), game.creatures().get(0).segments().size());
        assertTrue(game.creatures().get(0).head().y() >= GameRules.HEIGHT);
    }

    @Test
    void leftAloneTheGameEndsAfterThreeLives() {
        SkycrawlerGame game = started(5);
        List<GameEvent> events = new ArrayList<>();
        for (int i = 0; i < 60_000 && !game.isOver(); i++) {
            game.tick();
            events.addAll(game.drainEvents());
        }
        assertTrue(game.isOver());
        assertEquals(GameRules.LIVES, of(events, GameEvent.LifeLost.class).size());
        assertEquals(GameEvent.Reason.LANDED, of(events, GameEvent.GameOver.class).get(0).reason());
    }

    @Test
    void clearingEverySegmentStartsALongerWave() {
        SkycrawlerGame game = scene(empty(), "1,1:12:2", 13);
        game.press(Input.FIRE);
        tick(game, 2);
        assertEquals(2, game.wave());
        assertEquals(GameRules.HEAD_POINTS + GameRules.WAVE_POINTS, game.score());
        assertEquals(Difficulty.NORMAL.startLength() + 1, game.creatures().get(0).segments().size());
    }

    @Test
    void theShipFollowsTheAimWithoutJumping() {
        SkycrawlerGame game = started(1);
        int from = game.shipX();
        game.aim(from + 5);
        tick(game, 1);
        assertEquals(from + 1, game.shipX());
        tick(game, 10);
        assertEquals(from + 5, game.shipX());
        game.aim(-3);
        tick(game, 40);
        assertEquals(0, game.shipX());
    }

    @Test
    void arrowKeysTapAndHold() {
        SkycrawlerGame game = started(1);
        int from = game.shipX();
        game.press(Input.LEFT);
        game.release(Input.LEFT);
        tick(game, 5);
        assertEquals(from - 1, game.shipX());
        game.press(Input.RIGHT);
        tick(game, 1 + 3 * GameRules.KEY_MOVE_INTERVAL);
        assertEquals(from + 3, game.shipX());
    }

    @Test
    void shotsAreLimited() {
        SkycrawlerGame game = scene(empty(), "1,1:12:25", 0);
        game.press(Input.FIRE);
        for (int i = 0; i < 100; i++) {
            game.tick();
            assertTrue(game.shots().size() <= GameRules.MAX_SHOTS);
        }
    }

    @Test
    void pausingFreezesEverything() {
        SkycrawlerGame game = started(3);
        tick(game, 50);
        String before = game.save();
        game.setPaused(true);
        tick(game, 100);
        assertEquals(before, game.save());
    }

    @Test
    void aSavedGameCarriesOnExactly() {
        SkycrawlerGame a = started(9);
        tick(a, 333);
        SkycrawlerGame b = SkycrawlerGame.load(a.save());
        assertTrue(b.isPaused());
        b.setPaused(false);
        tick(a, 2000);
        tick(b, 2000);
        assertEquals(a.save(), b.save());
        assertThrows(IllegalArgumentException.class, () -> SkycrawlerGame.load("v=1;nonsense=2"));
        assertThrows(IllegalArgumentException.class, () -> SkycrawlerGame.load("v=1;x"));
    }

    /** Wave 2 with a creature far up in a corner, and one block falling at (x, y). */
    private static SkycrawlerGame withFalling(Field field, int ship, int x, int y) {
        SkycrawlerGame game = SkycrawlerGame.load("v=1;difficulty=NORMAL;random=1;nextId=100;ship=" + ship
                + ";score=0;wave=2;lives=3;delay=0;step=0;field=" + field.save() + ";creatures=1,1:0:27"
                + ";fallTimer=9999;fallStep=1;fallenBefore=true;falling=50:" + x + ":" + y);
        game.setPaused(false);
        return game;
    }

    @Test
    void nothingFallsInWaveOneThenBlocksDropFromAboveTheBoard() {
        SkycrawlerGame game = started(4);
        while (game.lives() == GameRules.LIVES) {
            game.tick();
            assertTrue(game.falling().isEmpty());
        }
        SkycrawlerGame second = clearWaveOne(GameRules.FALLING_FIRST_WAIT);
        assertEquals(2, second.wave());
        second.drainEvents();
        int longest = GameRules.WAVE_DELAY + GameRules.FALLING_FIRST_WAIT;
        for (int i = 0; i <= longest && second.falling().isEmpty(); i++) {
            second.tick();
        }
        assertEquals(1, second.falling().size());
        assertEquals(GameRules.HEIGHT + GameRules.FALLING_START_ABOVE, second.falling().get(0).pos().y());
        assertTrue(of(second.drainEvents(), GameEvent.BlockFalling.class).get(0).first());
    }

    /** Clears wave 1 with this long left until the next falling block. */
    private static SkycrawlerGame clearWaveOne(int fallTimer) {
        SkycrawlerGame game = SkycrawlerGame.load("v=1;difficulty=NORMAL;random=1;nextId=100;ship=13;score=0;wave=1;lives=3"
                + ";delay=0;step=0;field=" + empty().save() + ";creatures=1,1:12:2;fallTimer=" + fallTimer);
        game.setPaused(false);
        game.press(Input.FIRE);
        tick(game, 2);
        game.release(Input.FIRE);
        return game;
    }

    @Test
    void theWaitForAFallingBlockCarriesOverToTheNextWave() {
        // Otherwise someone who clears waves quickly would never see one.
        SkycrawlerGame game = clearWaveOne(5);
        assertEquals(2, game.wave());
        tick(game, GameRules.WAVE_DELAY + 5);
        assertEquals(1, game.falling().size());
    }

    @Test
    void aFallingBlockCanBeShot() {
        SkycrawlerGame game = withFalling(empty(), 6, 6, 12);
        game.press(Input.FIRE);
        game.release(Input.FIRE);
        tick(game, 10);
        assertTrue(game.falling().isEmpty());
        assertEquals(GameRules.FALLING_POINTS, game.score());
        assertEquals(3, game.lives());
    }

    /** Falling down and shooting up: they must meet whatever the distance between them (closer than row 3 is too late to fire). */
    @Test
    void shotsNeverPassThroughAFallingBlock() {
        for (int y = 3; y < GameRules.HEIGHT; y++) {
            for (int wait = 0; wait < 2; wait++) {
                SkycrawlerGame game = withFalling(empty(), 6, 6, y);
                tick(game, wait);
                game.press(Input.FIRE);
                game.release(Input.FIRE);
                tick(game, 25);
                assertEquals(GameRules.FALLING_POINTS, game.score(), "from row " + y);
            }
        }
    }

    @Test
    void aFallingBlockOnTheShipCostsALifeAndBesideItDoesNot() {
        SkycrawlerGame hit = withFalling(empty(), 6, 6, 2);
        tick(hit, 4);
        assertEquals(2, hit.lives());
        GameEvent.LifeLost lost = of(hit.drainEvents(), GameEvent.LifeLost.class).get(0);
        assertEquals(GameEvent.Cause.FALLING_BLOCK, lost.cause());
        assertTrue(hit.falling().isEmpty());

        SkycrawlerGame missed = withFalling(empty(), 7, 6, 2);
        tick(missed, 4);
        assertEquals(3, missed.lives());
        assertEquals(new Pos(6, 0), of(missed.drainEvents(), GameEvent.FallingMissed.class).get(0).at());
        assertTrue(missed.falling().isEmpty());
    }

    @Test
    void fallingBlocksLeaveObstaclesOnlyInTheirColumnAndNeverLow() {
        int left = 0;
        for (int x = 2; x < GameRules.WIDTH; x++) {
            Field field = empty();
            field.set(x, 10, 1);
            SkycrawlerGame game = withFalling(field, 0, x, GameRules.HEIGHT + 3);
            tick(game, 70);
            assertEquals(1, game.field().get(x, 10), "an obstacle it passes stays as it was");
            for (int y = 0; y < GameRules.HEIGHT; y++) {
                for (int col = 0; col < GameRules.WIDTH; col++) {
                    if (game.field().get(col, y) > 0) {
                        assertEquals(x, col);
                        assertTrue(y >= GameRules.LOWEST_START_OBSTACLE);
                        left++;
                    }
                }
            }
        }
        assertTrue(left > GameRules.WIDTH, "expected a trail, found " + left);
    }

    @Test
    void aGameSavedByTheFirstVersionStillLoads() {
        // What 0.1.0 wrote: nothing about falling blocks.
        String old = "v=1;difficulty=EASY;random=77;nextId=40;ship=3;score=250;wave=3;lives=2;delay=0;step=1;field="
                + empty().save() + ";creatures=1,1:9:20,2:8:20";
        SkycrawlerGame game = SkycrawlerGame.load(old);
        assertTrue(game.falling().isEmpty());
        assertEquals(250, game.score());
        game.setPaused(false);
        for (int i = 0; i < 400 && game.falling().isEmpty(); i++) {
            game.tick();
        }
        assertEquals(1, game.falling().size());
    }

    @Test
    void aGameSavedWithABlockInTheAirCarriesOnExactly() {
        SkycrawlerGame a = withFalling(empty(), 6, 9, 20);
        tick(a, 5);
        SkycrawlerGame b = SkycrawlerGame.load(a.save());
        b.setPaused(false);
        assertEquals(a.falling(), b.falling());
        tick(a, 1500);
        tick(b, 1500);
        assertEquals(a.save(), b.save());
    }

    /** Wave 3 with a creature far off, and the bonus target with its middle at x. */
    private static SkycrawlerGame withBonus(int ship, int x, int direction) {
        SkycrawlerGame game = SkycrawlerGame.load("v=1;difficulty=NORMAL;random=1;nextId=100;ship=" + ship
                + ";score=0;wave=3;lives=3;delay=0;step=0;field=" + empty().save() + ";creatures=1,1:0:27"
                + ";fallTimer=9999;bonusTimer=9999;bonusStep=" + GameRules.BONUS_STEP_TICKS + ";bonus=50:" + x + ":" + direction);
        game.setPaused(false);
        return game;
    }

    @Test
    void theBonusTargetCrossesTheWholeBoardAndLeaves() {
        SkycrawlerGame game = started(2);
        List<GameEvent> events = new ArrayList<>();
        for (int i = 0; i <= GameRules.WAVE_DELAY + GameRules.BONUS_FIRST_WAIT; i++) {
            game.tick();
            events.addAll(game.drainEvents());
        }
        assertTrue(of(events, GameEvent.BonusAppeared.class).get(0).first());
        Set<Integer> columns = new HashSet<>();
        for (int i = 0; i < 200 && game.bonus() != null; i++) {
            assertEquals(GameRules.BONUS_ROW, game.bonus().pos().y());
            columns.add(game.bonus().pos().x());
            game.tick();
        }
        assertEquals(null, game.bonus());
        for (int x = 0; x < GameRules.WIDTH; x++) {
            assertTrue(columns.contains(x));
        }
        assertEquals(0, game.score());
        assertEquals(GameRules.LIVES, game.lives());
    }

    @Test
    void theBonusTargetCanBeHitAnywhereAcrossIt() {
        // A shot takes 16 ticks to get there, and it flies 5 squares meanwhile.
        int hits = 0;
        for (int ship = 10; ship <= 20; ship++) {
            SkycrawlerGame game = withBonus(ship, 10, 1);
            game.press(Input.FIRE);
            game.release(Input.FIRE);
            tick(game, 30);
            if (game.score() > 0) {
                hits++;
                assertEquals(GameRules.BONUS_POINTS + 3 * GameRules.BONUS_POINTS_PER_WAVE, game.score());
                assertEquals(null, game.bonus());
                assertEquals(3, game.lives());
            }
        }
        assertEquals(1 + 2 * GameRules.BONUS_REACH, hits);
    }

    @Test
    void theCreatureCannotBeHitInTheSky() {
        SkycrawlerGame game = SkycrawlerGame.load("v=1;difficulty=NORMAL;random=1;nextId=100;ship=6;score=0;wave=1;lives=3"
                + ";delay=500;step=0;field=" + empty().save() + ";creatures=1,1:6:28,2:6:29,3:6:30");
        game.setPaused(false);
        game.press(Input.FIRE);
        tick(game, 100);
        assertEquals(0, game.score());
        assertEquals(3, game.creatures().get(0).segments().size());
    }

    @Test
    void aGameSavedWithTheBonusTargetFlyingCarriesOnExactly() {
        SkycrawlerGame a = withBonus(3, 8, -1);
        tick(a, 4);
        SkycrawlerGame b = SkycrawlerGame.load(a.save());
        b.setPaused(false);
        assertEquals(a.bonus(), b.bonus());
        tick(a, 1500);
        tick(b, 1500);
        assertEquals(a.save(), b.save());
    }

    /** Whatever the player does, the board stays consistent. */
    @Test
    void randomPlayNeverBreaksTheRules() {
        for (int seed = 0; seed < 60; seed++) {
            Difficulty difficulty = Difficulty.values()[seed % 3];
            SkycrawlerGame game = new SkycrawlerGame(difficulty, seed);
            game.start();
            SplitMix64 r = new SplitMix64(seed * 31L + 7);
            long score = 0;
            for (int t = 0; t < 20_000 && !game.isOver(); t++) {
                if (r.nextInt(6) == 0) {
                    game.aim(r.nextInt(GameRules.WIDTH));
                }
                if (r.nextInt(10) == 0) {
                    game.press(Input.FIRE);
                }
                if (r.nextInt(60) == 0) {
                    game.release(Input.FIRE);
                }
                game.tick();
                assertTrue(game.score() >= score);
                score = game.score();
                assertTrue(game.field().isRowEmpty(0), "obstacle in the ship's row");
                Set<Integer> ids = new HashSet<>();
                for (Creature c : game.creatures()) {
                    assertFalse(c.segments().isEmpty());
                    Pos previous = null;
                    for (Creature.Segment s : c.segments()) {
                        assertTrue(ids.add(s.id()), "segment twice");
                        assertTrue(s.pos().x() >= 0 && s.pos().x() < GameRules.WIDTH && s.pos().y() >= 1);
                        if (previous != null) {
                            int gap = Math.abs(previous.x() - s.pos().x()) + Math.abs(previous.y() - s.pos().y());
                            assertEquals(1, gap, "the creature came apart");
                        }
                        previous = s.pos();
                    }
                }
                for (SkycrawlerGame.Falling f : game.falling()) {
                    assertTrue(ids.add(f.id()) && f.pos().y() >= 1);
                }
                if (t % 500 == 0 && !game.isOver()) {
                    assertEquals(game.save(), SkycrawlerGame.load(game.save()).save());
                }
            }
        }
    }
}
