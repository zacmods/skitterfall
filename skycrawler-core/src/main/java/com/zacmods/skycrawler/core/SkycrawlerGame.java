package com.zacmods.skycrawler.core;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One game of Skycrawler, with no Minecraft code in it. Call {@link #tick()} 20 times a second.
 *
 * <p>A long creature hangs in the sky, drops in at the top and crawls side to side, coming down a row
 * whenever a wall or an obstacle stops it. The ship slides along the bottom row and shoots straight up.
 * A segment that's hit turns into an obstacle and cuts the creature in two. Clear every segment to win
 * the wave; if any head reaches the bottom row, you lose a life.
 *
 * <p>From wave 2, single blocks also drop straight down, leaving obstacles behind them. They can be shot
 * or dodged; one that lands on the ship costs a life too. Now and then a bonus target crosses above the
 * board. It does no harm and is worth a lot.
 */
public final class SkycrawlerGame {
    /** A shot on its way up. The id never changes while it flies. */
    public record Shot(int id, Pos pos) {
    }

    /** A block on its way down from the sky. The id never changes. */
    public record Falling(int id, Pos pos) {
    }

    /** The bonus target: its middle square, and the way it's flying (1 right, -1 left). The id never changes. */
    public record Bonus(int id, Pos pos, int direction) {
    }

    private final Difficulty difficulty;
    private final SplitMix64 random;
    private Field field = new Field(GameRules.WIDTH, GameRules.HEIGHT);
    private final List<Creature> creatures = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<Falling> falling = new ArrayList<>();
    private final List<GameEvent> events = new ArrayList<>();

    private int nextId = 1;
    private int shipX = GameRules.WIDTH / 2;
    /** Where look-to-steer wants the ship, or -1. */
    private int aimX = -1;
    private long score;
    private int wave;
    private int lives = GameRules.LIVES;
    /** Ticks the creature still hangs in the sky before it moves. */
    private int delay;
    private int stepTimer;
    /** Ticks until the next block falls (carried over from wave to wave), and until the ones in the air drop another square. */
    private int fallTimer = GameRules.FALLING_FIRST_WAIT;
    private int fallStepTimer;
    private boolean fallenBefore;
    /** The bonus target, or null when there isn't one. */
    private Bonus bonus;
    /** Ticks until the next bonus target, and until the one flying moves another square. */
    private int bonusTimer = GameRules.BONUS_FIRST_WAIT;
    private int bonusStepTimer;
    private boolean bonusBefore;
    private boolean started;
    private boolean over;
    private boolean paused;

    private final Set<Input> held = EnumSet.noneOf(Input.class);
    /** Set by a press and used by the next tick, so even a very quick tap counts once. */
    private boolean fireTapped;
    private int fireCooldown;
    private int tappedMove;
    private int moveTimer;

    public SkycrawlerGame(Difficulty difficulty, long seed) {
        this.difficulty = difficulty;
        this.random = new SplitMix64(seed);
    }

    // ------------------------------------------------------------------ control

    public void start() {
        if (started) {
            throw new IllegalStateException("Already started");
        }
        started = true;
        scatterObstacles(difficulty.obstacles());
        startWave(1);
        events.add(new GameEvent.WaveStarted(wave));
    }

    /** Ends the game now. */
    public void stop() {
        if (!over) {
            gameOver(GameEvent.Reason.STOPPED);
        }
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public void press(Input input) {
        if (over || !held.add(input)) {
            return;
        }
        switch (input) {
            case FIRE -> fireTapped = true;
            case LEFT -> tappedMove = -1;
            case RIGHT -> tappedMove = 1;
        }
    }

    public void release(Input input) {
        held.remove(input);
    }

    public void releaseAll() {
        held.clear();
        aimX = -1;
    }

    /** Look-to-steer: the column to slide the ship to, as fast as it can go. */
    public void aim(int column) {
        aimX = Math.max(0, Math.min(GameRules.WIDTH - 1, column));
    }

    // ------------------------------------------------------------------ the tick

    public void tick() {
        if (!started || over || paused) {
            return;
        }
        moveShip();
        // The creature first, then the shots: a shot checks the square it's in before moving on, so
        // a segment that crawls into a shot is hit, and the two can never pass through each other.
        crawl();
        if (over) {
            return;
        }
        dropBlocks();
        if (over) {
            return;
        }
        flyBonus();
        moveShots();
        fire();
        if (creatures.isEmpty()) {
            int points = GameRules.WAVE_POINTS * wave;
            score += points;
            events.add(new GameEvent.WaveCleared(wave, points));
            scatterObstacles(GameRules.OBSTACLES_PER_WAVE);
            startWave(wave + 1);
            events.add(new GameEvent.WaveStarted(wave));
        }
    }

    private void moveShip() {
        int dir = (held.contains(Input.RIGHT) ? 1 : 0) - (held.contains(Input.LEFT) ? 1 : 0);
        if (tappedMove != 0) {
            slide(tappedMove);
            tappedMove = 0;
            moveTimer = GameRules.KEY_MOVE_INTERVAL;
            aimX = -1;
        } else if (dir != 0) {
            aimX = -1;
            if (--moveTimer <= 0) {
                slide(dir);
                moveTimer = GameRules.KEY_MOVE_INTERVAL;
            }
        } else if (aimX >= 0) {
            slide(Math.max(-GameRules.SHIP_SPEED, Math.min(GameRules.SHIP_SPEED, aimX - shipX)));
        }
    }

    private void slide(int dx) {
        shipX = Math.max(0, Math.min(GameRules.WIDTH - 1, shipX + dx));
    }

    private void crawl() {
        if (delay > 0) {
            delay--;
            return;
        }
        if (--stepTimer > 0) {
            return;
        }
        stepTimer = stepTicks();
        for (Creature creature : creatures) {
            Pos head = creature.crawl(field);
            if (field.get(head.x(), head.y()) > 0) {
                field.set(head.x(), head.y(), 0);
                events.add(new GameEvent.ObstacleCrushed(head));
            }
            if (head.y() <= 0) {
                loseLife(head, GameEvent.Cause.CREATURE);
                return;
            }
        }
    }

    private void dropBlocks() {
        if (wave >= GameRules.FALLING_FROM_WAVE && delay == 0 && falling.isEmpty() && --fallTimer <= 0) {
            fallTimer = nextFallWait();
            int x = random.nextInt(GameRules.FALLING_AIMED) == 0 ? shipX : random.nextInt(GameRules.WIDTH);
            Pos at = new Pos(x, GameRules.HEIGHT + GameRules.FALLING_START_ABOVE);
            falling.add(new Falling(nextId++, at));
            fallStepTimer = GameRules.FALLING_STEP_TICKS;
            events.add(new GameEvent.BlockFalling(at, !fallenBefore));
            fallenBefore = true;
            return;
        }
        if (falling.isEmpty() || --fallStepTimer > 0) {
            return;
        }
        fallStepTimer = GameRules.FALLING_STEP_TICKS;
        List<Falling> dropping = new ArrayList<>(falling);
        falling.clear();
        for (Falling block : dropping) {
            leaveTrail(block.pos());
            Pos next = new Pos(block.pos().x(), block.pos().y() - 1);
            if (next.y() > 0) {
                falling.add(new Falling(block.id(), next));
            } else if (next.x() == shipX) {
                loseLife(next, GameEvent.Cause.FALLING_BLOCK);
                return;
            } else {
                events.add(new GameEvent.FallingMissed(next));
            }
        }
    }

    /** Sometimes leaves an obstacle in the square a falling block just left, but never in the bottom rows. */
    private void leaveTrail(Pos at) {
        if (at.y() >= GameRules.HEIGHT || at.y() < GameRules.LOWEST_START_OBSTACLE
                || random.nextInt(GameRules.FALLING_TRAIL) != 0 || field.get(at.x(), at.y()) > 0
                || creatures.stream().anyMatch(c -> c.indexAt(at.x(), at.y()) >= 0)) {
            return;
        }
        field.set(at.x(), at.y(), GameRules.OBSTACLE_HITS);
    }

    private int nextFallWait() {
        return GameRules.fallingWait(wave) + random.nextInt(GameRules.FALLING_RANDOM_WAIT);
    }

    private void flyBonus() {
        int outside = 1 + GameRules.BONUS_REACH;
        if (bonus == null) {
            if (delay == 0 && --bonusTimer <= 0) {
                bonusTimer = GameRules.BONUS_WAIT + random.nextInt(GameRules.BONUS_RANDOM_WAIT);
                int direction = random.nextInt(2) == 0 ? -1 : 1;
                Pos at = new Pos(direction > 0 ? -outside : GameRules.WIDTH - 1 + outside, GameRules.BONUS_ROW);
                bonus = new Bonus(nextId++, at, direction);
                bonusStepTimer = GameRules.BONUS_STEP_TICKS;
                events.add(new GameEvent.BonusAppeared(at, !bonusBefore));
                bonusBefore = true;
            }
            return;
        }
        if (--bonusStepTimer > 0) {
            return;
        }
        bonusStepTimer = GameRules.BONUS_STEP_TICKS;
        int x = bonus.pos().x() + bonus.direction();
        bonus = x < -outside || x > GameRules.WIDTH - 1 + outside ? null
                : new Bonus(bonus.id(), new Pos(x, GameRules.BONUS_ROW), bonus.direction());
    }

    private void moveShots() {
        List<Shot> flying = new ArrayList<>(shots);
        shots.clear();
        for (Shot shot : flying) {
            int x = shot.pos().x();
            int y = shot.pos().y();
            boolean gone = hit(x, y);
            for (int i = 0; i < GameRules.SHOT_SPEED && !gone; i++) {
                y++;
                gone = y > GameRules.BONUS_ROW || hit(x, y);
            }
            if (!gone) {
                shots.add(new Shot(shot.id(), new Pos(x, y)));
            }
        }
    }

    private void fire() {
        if (fireCooldown > 0) {
            fireCooldown--;
        }
        boolean wanted = fireTapped || held.contains(Input.FIRE);
        if (wanted && fireCooldown == 0 && shots.size() < GameRules.MAX_SHOTS) {
            Pos at = new Pos(shipX, 0);
            shots.add(new Shot(nextId++, at));
            events.add(new GameEvent.ShotFired(at));
            fireCooldown = GameRules.FIRE_INTERVAL;
            fireTapped = false;
        }
    }

    /** A shot in a square: hits the bonus target there, or else the falling block, the segment or the obstacle. True if it hit something. */
    private boolean hit(int x, int y) {
        if (bonus != null && y == bonus.pos().y() && Math.abs(x - bonus.pos().x()) <= GameRules.BONUS_REACH) {
            int points = GameRules.BONUS_POINTS + GameRules.BONUS_POINTS_PER_WAVE * wave;
            score += points;
            events.add(new GameEvent.BonusHit(bonus.id(), bonus.pos(), points));
            bonus = null;
            return true;
        }
        for (Falling block : falling) {
            if (block.pos().x() == x && block.pos().y() == y) {
                falling.remove(block);
                score += GameRules.FALLING_POINTS;
                events.add(new GameEvent.FallingHit(block.id(), block.pos(), GameRules.FALLING_POINTS));
                return true;
            }
        }
        // The creature can't be hit while it hangs in the sky.
        for (int c = 0; y < GameRules.HEIGHT && c < creatures.size(); c++) {
            Creature creature = creatures.get(c);
            int i = creature.indexAt(x, y);
            if (i < 0) {
                continue;
            }
            int points = i == 0 ? GameRules.HEAD_POINTS : GameRules.BODY_POINTS;
            score += points;
            events.add(new GameEvent.SegmentHit(creature.segments().get(i).id(), new Pos(x, y), i == 0, points));
            creatures.remove(c);
            creatures.addAll(c, creature.without(i));
            field.set(x, y, GameRules.OBSTACLE_HITS);
            return true;
        }
        int hitsLeft = field.get(x, y);
        if (hitsLeft == 0) {
            return false;
        }
        hitsLeft--;
        field.set(x, y, hitsLeft);
        if (hitsLeft == 0) {
            score += GameRules.OBSTACLE_POINTS;
        }
        events.add(new GameEvent.ObstacleHit(new Pos(x, y), hitsLeft));
        return true;
    }

    private void loseLife(Pos at, GameEvent.Cause cause) {
        lives--;
        events.add(new GameEvent.LifeLost(at, lives, cause));
        shots.clear();
        falling.clear();
        if (lives <= 0) {
            gameOver(GameEvent.Reason.LANDED);
            return;
        }
        // The same wave again, whole.
        startWave(wave);
        delay = GameRules.LIFE_LOST_DELAY;
        fallTimer = nextFallWait();
    }

    private void gameOver(GameEvent.Reason reason) {
        over = true;
        creatures.clear();
        shots.clear();
        falling.clear();
        bonus = null;
        releaseAll();
        events.add(new GameEvent.GameOver(reason, score, wave));
    }

    /** Hangs a new creature in the sky, tail up, above a random column. */
    private void startWave(int number) {
        wave = number;
        creatures.clear();
        int x = 3 + random.nextInt(GameRules.WIDTH - 6);
        List<Creature.Segment> segments = new ArrayList<>();
        for (int i = 0; i < GameRules.length(difficulty, number); i++) {
            segments.add(new Creature.Segment(nextId++, new Pos(x, GameRules.HEIGHT + 1 + i)));
        }
        creatures.add(new Creature(segments, random.nextInt(2) == 0 ? -1 : 1));
        delay = GameRules.WAVE_DELAY;
        stepTimer = 0;
    }

    /** Puts obstacles on random empty squares, away from the bottom rows. */
    private void scatterObstacles(int count) {
        int rows = GameRules.HEIGHT - 2 - GameRules.LOWEST_START_OBSTACLE;
        for (int tries = 0; count > 0 && tries < 1000; tries++) {
            int x = random.nextInt(GameRules.WIDTH);
            int y = GameRules.LOWEST_START_OBSTACLE + random.nextInt(rows);
            if (field.get(x, y) == 0) {
                field.set(x, y, GameRules.OBSTACLE_HITS);
                count--;
            }
        }
    }

    // ------------------------------------------------------------------ saving

    /** The whole game as one line of text. */
    public String save() {
        if (!started || over) {
            throw new IllegalStateException("Only a running game can be saved");
        }
        StringBuilder b = new StringBuilder("v=1");
        put(b, "difficulty", difficulty.name());
        put(b, "random", random.state());
        put(b, "nextId", nextId);
        put(b, "ship", shipX);
        put(b, "score", score);
        put(b, "wave", wave);
        put(b, "lives", lives);
        put(b, "delay", delay);
        put(b, "step", stepTimer);
        put(b, "field", field.save());
        StringBuilder c = new StringBuilder();
        for (Creature creature : creatures) {
            c.append(c.isEmpty() ? "" : "/").append(creature.direction());
            for (Creature.Segment s : creature.segments()) {
                c.append(',').append(s.id()).append(':').append(s.pos().x()).append(':').append(s.pos().y());
            }
        }
        put(b, "creatures", c);
        put(b, "fallTimer", fallTimer);
        put(b, "fallStep", fallStepTimer);
        put(b, "fallenBefore", fallenBefore);
        StringBuilder f = new StringBuilder();
        for (Falling block : falling) {
            f.append(f.isEmpty() ? "" : "/").append(block.id()).append(':').append(block.pos().x()).append(':').append(block.pos().y());
        }
        put(b, "falling", f);
        put(b, "bonusTimer", bonusTimer);
        put(b, "bonusStep", bonusStepTimer);
        put(b, "bonusBefore", bonusBefore);
        put(b, "bonus", bonus == null ? "" : bonus.id() + ":" + bonus.pos().x() + ":" + bonus.direction());
        return b.toString();
    }

    /** Reads {@link #save()}. Shots in the air are not kept. The game comes back paused. */
    public static SkycrawlerGame load(String data) {
        try {
            Map<String, String> m = new HashMap<>();
            for (String part : data.split(";")) {
                int eq = part.indexOf('=');
                m.put(part.substring(0, eq), part.substring(eq + 1));
            }
            if (!"1".equals(m.get("v"))) {
                throw new IllegalArgumentException("Unknown version " + m.get("v"));
            }
            SkycrawlerGame game = new SkycrawlerGame(Difficulty.valueOf(m.get("difficulty")), Long.parseLong(m.get("random")));
            game.nextId = Integer.parseInt(m.get("nextId"));
            game.shipX = Math.max(0, Math.min(GameRules.WIDTH - 1, Integer.parseInt(m.get("ship"))));
            game.score = Long.parseLong(m.get("score"));
            game.wave = Math.max(1, Integer.parseInt(m.get("wave")));
            game.lives = Math.max(1, Integer.parseInt(m.get("lives")));
            game.delay = Integer.parseInt(m.get("delay"));
            game.stepTimer = Integer.parseInt(m.get("step"));
            game.field = Field.load(GameRules.WIDTH, GameRules.HEIGHT, m.get("field"));
            for (String c : m.get("creatures").split("/")) {
                String[] parts = c.split(",");
                List<Creature.Segment> segments = new ArrayList<>();
                for (int i = 1; i < parts.length; i++) {
                    String[] s = parts[i].split(":");
                    int x = Integer.parseInt(s[1]);
                    if (x < 0 || x >= GameRules.WIDTH) {
                        throw new IllegalArgumentException("Segment off the board");
                    }
                    segments.add(new Creature.Segment(Integer.parseInt(s[0]), new Pos(x, Integer.parseInt(s[2]))));
                }
                game.creatures.add(new Creature(segments, Integer.parseInt(parts[0]) < 0 ? -1 : 1));
            }
            // Games saved by 0.1.0 have none of these.
            game.fallTimer = Integer.parseInt(m.getOrDefault("fallTimer", String.valueOf(GameRules.FALLING_LONGEST_WAIT)));
            game.fallStepTimer = Integer.parseInt(m.getOrDefault("fallStep", "0"));
            game.fallenBefore = Boolean.parseBoolean(m.getOrDefault("fallenBefore", "false"));
            for (String f : m.getOrDefault("falling", "").split("/")) {
                if (!f.isEmpty()) {
                    String[] s = f.split(":");
                    int x = Integer.parseInt(s[1]);
                    if (x < 0 || x >= GameRules.WIDTH) {
                        throw new IllegalArgumentException("Falling block off the board");
                    }
                    game.falling.add(new Falling(Integer.parseInt(s[0]), new Pos(x, Integer.parseInt(s[2]))));
                }
            }
            // Or before 0.3.0, none of these.
            game.bonusTimer = Integer.parseInt(m.getOrDefault("bonusTimer", String.valueOf(GameRules.BONUS_FIRST_WAIT)));
            game.bonusStepTimer = Integer.parseInt(m.getOrDefault("bonusStep", "0"));
            game.bonusBefore = Boolean.parseBoolean(m.getOrDefault("bonusBefore", "false"));
            String flying = m.getOrDefault("bonus", "");
            if (!flying.isEmpty()) {
                String[] s = flying.split(":");
                game.bonus = new Bonus(Integer.parseInt(s[0]), new Pos(Integer.parseInt(s[1]), GameRules.BONUS_ROW),
                        Integer.parseInt(s[2]) < 0 ? -1 : 1);
            }
            game.started = true;
            game.paused = true;
            return game;
        } catch (NullPointerException | IndexOutOfBoundsException e) {
            throw new IllegalArgumentException("Damaged save", e);
        }
    }

    private static void put(StringBuilder b, String key, Object value) {
        b.append(';').append(key).append('=').append(value);
    }

    // ------------------------------------------------------------------ what's going on

    /** Everything that happened since the last call. */
    public List<GameEvent> drainEvents() {
        List<GameEvent> out = List.copyOf(events);
        events.clear();
        return out;
    }

    public Field field() {
        return field;
    }

    public List<Creature> creatures() {
        return List.copyOf(creatures);
    }

    public List<Shot> shots() {
        return List.copyOf(shots);
    }

    /** Blocks on their way down from the sky. */
    public List<Falling> falling() {
        return List.copyOf(falling);
    }

    /** The bonus target crossing above the board, or null. */
    public Bonus bonus() {
        return bonus;
    }

    public int shipX() {
        return shipX;
    }

    public Difficulty difficulty() {
        return difficulty;
    }

    public long score() {
        return score;
    }

    public int wave() {
        return wave;
    }

    public int lives() {
        return lives;
    }

    /** Ticks the creature takes to crawl one square right now. */
    public int stepTicks() {
        return GameRules.stepTicks(difficulty, wave);
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean isOver() {
        return over;
    }
}
