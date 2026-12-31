package com.zacmods.skycrawler.fabric;

import com.zacmods.skycrawler.core.Creature;
import com.zacmods.skycrawler.core.Difficulty;
import com.zacmods.skycrawler.core.GameRules;
import com.zacmods.skycrawler.core.SkycrawlerGame;
import com.zacmods.skycrawler.fabric.block.FrameBlock;
import com.zacmods.skycrawler.fabric.block.GameBaseBlock;
import com.zacmods.skycrawler.fabric.block.ModBlocks;
import com.zacmods.skycrawler.fabric.block.entity.GameBaseBlockEntity;
import com.zacmods.skycrawler.fabric.game.BlockTheme;
import com.zacmods.skycrawler.fabric.game.BoardGeometry;
import com.zacmods.skycrawler.fabric.game.BoardOwnership;
import com.zacmods.skycrawler.fabric.game.BoardSettings;
import com.zacmods.skycrawler.fabric.game.BoardVisuals;
import com.zacmods.skycrawler.fabric.game.FrameStyle;
import com.zacmods.skycrawler.fabric.game.Steering;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * An end-to-end check that runs only when the environment variable SKYCRAWLER_SMOKE_TEST is set (the
 * GitHub build does this with a real dedicated server for each loader). It places a base, plays until it
 * clears a wave, a block has fallen and the bonus target has flown, and checks the world at each step,
 * then shuts the server down. Never active in normal play.
 */
public final class SmokeTest {
	private static final String PREFIX = "[Skycrawler smoke test] ";
	private static final BlockPos BASE = new BlockPos(8, 200, 8);
	/** A spot no board owns, for the orphan check: inside the forced chunks, outside the footprint. */
	private static final BlockPos ORPHAN = new BlockPos(8, 240, 12);
	/** Longest the automatic player gets to clear wave 1 and see a block fall and the bonus target fly. */
	private static final int PLAY_TICKS = 2400;

	/** 1: play, check everything, then leave a game running and save. 2: check that game came back. */
	private static int phase;
	/** What the test is doing, and for how many ticks it has been doing it. */
	private static int step;
	private static int tick;
	private static boolean finished;
	private static long lastScore;
	/** Whether a falling block has been seen in the air. */
	private static boolean sawFalling;
	/** Whether the bonus target has been seen flying. */
	private static boolean sawBonus;

	private SmokeTest() {
	}

	/**
	 * True if the test should run. The loader then calls {@link #onServerStarted} once the server has
	 * started, and {@link #onTick} at the end of every server tick.
	 */
	public static boolean enable() {
		String env = System.getenv("SKYCRAWLER_SMOKE_TEST");
		if (env == null) {
			return false;
		}
		phase = "2".equals(env) ? 2 : 1;
		Skycrawler.LOGGER.info(PREFIX + "enabled, phase " + phase);
		return true;
	}

	/**
	 * Force-loads the test chunks at startup; ticks then give them time to load fully (entities included)
	 * before placing anything, as they would be with a player standing there.
	 */
	public static void onServerStarted(MinecraftServer server) {
		for (int cx = -2; cx <= 2; cx++) {
			for (int cz = -1; cz <= 1; cz++) {
				server.overworld().setChunkForced(cx, cz, true);
			}
		}
	}

	public static void onTick(MinecraftServer server) {
		if (finished) {
			return;
		}
		tick++;
		try {
			if (phase == 2) {
				afterReload(server);
			} else {
				play(server);
			}
		} catch (Throwable t) {
			Skycrawler.LOGGER.error(PREFIX + "FAIL: step " + step + ", tick " + tick, t);
			finish(server);
		}
	}

	private static void next() {
		step++;
		tick = 0;
	}

	private static void play(MinecraftServer server) {
		ServerLevel level = server.overworld();
		BoardGeometry geometry = new BoardGeometry(BASE, Direction.NORTH);
		switch (step) {
			case 0 -> {
				if (tick == 40) {
					placeBase(level);
					next();
				}
			}
			case 1 -> {
				if (tick == 25) {
					// The same path the setup menu's Start button takes.
					prepare(level, FrameStyle.BEAMS);
					check(base(level).isReady() && !base(level).isRunning(), "board should be ready, not running");
				} else if (tick == 30) {
					int bottomY = geometry.cell(0, -1).getY();
					for (BlockPos p : geometry.frame()) {
						FrameBlock.Look expected = p.getY() == bottomY ? FrameBlock.Look.METAL : FrameBlock.Look.LIGHT;
						check(level.getBlockState(p).is(ModBlocks.FRAME)
								&& level.getBlockState(p).getValue(FrameBlock.LOOK) == expected,
								"Light beams frame wrong at " + p.toShortString());
					}
					check(count(level, BoardVisuals.DECOR_TAG) == 4, "expected 4 beam parts, found " + count(level, BoardVisuals.DECOR_TAG));
					pass("board built with Light beams, waiting for a key");
					applyFrame(level, FrameStyle.GLASS);
				} else if (tick == 35) {
					check(count(level, BoardVisuals.DECOR_TAG) == geometry.frame().size(),
							"expected a glass display on every frame block, found " + count(level, BoardVisuals.DECOR_TAG));
					pass("Glass frame: glass on all three sides");
					applyFrame(level, FrameStyle.FULL);
				} else if (tick == 40) {
					check(count(level, BoardVisuals.DECOR_TAG) == 0, "glass parts were left after switching frame");
					level.setBlock(ORPHAN, ModBlocks.BOARD_CELL.defaultBlockState(), Block.UPDATE_ALL);
					BoardOwnership.removeIfOrphan(level, ORPHAN);
					check(level.getBlockState(ORPHAN).isAir(), "the orphan cell wasn't removed");
					for (BlockPos p : geometry.frame()) {
						check(!BoardOwnership.isOrphan(level, p), "the board's own frame was seen as an orphan at " + p.toShortString());
					}
					pass("orphan cells remove themselves; the board's own blocks stay");
					next();
				}
			}
			case 2 -> {
				if (tick == 20) {
					check(!base(level).isRunning() && count(level, BoardVisuals.CREATURE_TAG) == 0, "started before any key was pressed");
					check(countText(level) == 1, "expected the Ready text, found " + countText(level));
					base(level).tapFire(null); // the first key starts the countdown
				} else if (tick == 50) {
					check(!base(level).isRunning(), "game started before the countdown finished");
				} else if (tick == 90) {
					check(base(level).isRunning(), "game not running after the countdown");
					checkWorldMatches(level, geometry);
					check(game(level).field().count() == Difficulty.EASY.obstacles(), "wrong number of obstacles");
					pass("countdown done: creature, ship, obstacles and score text are showing");
					next();
				}
			}
			case 3 -> {
				// Play: stay under the lowest head and keep shooting, checking the world every tick.
				SkycrawlerGame game = game(level);
				checkWorldMatches(level, geometry);
				sawFalling |= !game.falling().isEmpty();
				sawBonus |= game.bonus() != null;
				if (game.wave() > 1 && sawFalling && game.falling().isEmpty() && sawBonus && game.bonus() == null) {
					pass("cleared wave 1, a block fell and the bonus target flew by wave " + game.wave() + "; score " + game.score()
							+ ", and the world matched the game every tick");
					lastScore = game.score();
					base(level).stop();
					next();
					return;
				}
				check(tick < PLAY_TICKS, "the automatic player couldn't clear wave 1, or nothing fell or flew");
				Creature lowest = game.creatures().get(0);
				for (Creature c : game.creatures()) {
					if (c.head().y() < lowest.head().y()) {
						lowest = c;
					}
				}
				int lead = lowest.head().y() >= GameRules.HEIGHT ? 0
						: lowest.direction() * (lowest.head().y() / GameRules.SHOT_SPEED / game.stepTicks());
				game.aim(lowest.head().x() + lead);
				base(level).tapFire(null);
			}
			case 4 -> {
				if (tick == 80) {
					check(!base(level).isRunning(), "game still running after stop");
					check(countCells(level, geometry) == 0, "cells left after stop: " + countCells(level, geometry));
					check(count(level, BoardVisuals.CREATURE_TAG) + count(level, BoardVisuals.SHIP_TAG)
							+ count(level, BoardVisuals.SHOT_TAG) + count(level, BoardVisuals.FALLING_TAG)
							+ count(level, BoardVisuals.BONUS_TAG) + count(level, BoardVisuals.FLASH_TAG) == 0,
							"displays left after stop");
					check(base(level).highScores().best() == lastScore, "the stopped game isn't on the high-score table");
					pass("stop crumbled the obstacles, removed everything moving and recorded the score");
					level.setBlock(BASE, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				} else if (tick == 85) {
					for (BlockPos p : geometry.footprint()) {
						check(level.getBlockState(p).isAir(), "not air after breaking the base at " + p.toShortString());
					}
					check(count(level, BoardVisuals.TAG) + countText(level) == 0, "display entities left after breaking the base");
					pass("breaking the base removed frame, cells and displays");
					placeBase(level);
					next();
				}
			}
			case 5 -> {
				// Leave a game running for phase 2 to find after the restart.
				if (tick == 5) {
					prepare(level, FrameStyle.FULL);
					base(level).tapFire(null);
				} else if (tick == 140) {
					check(base(level).isRunning(), "second game didn't start");
					checkWorldMatches(level, geometry);
					Skycrawler.LOGGER.info(PREFIX + "PASS phase 1");
					finish(server);
				}
			}
			default -> throw new IllegalStateException("no such step");
		}
	}

	/** Phase 2: the server was stopped mid-game and started again. */
	private static void afterReload(MinecraftServer server) {
		ServerLevel level = server.overworld();
		BoardGeometry geometry = new BoardGeometry(BASE, Direction.NORTH);
		switch (tick) {
			case 60 -> {
				check(base(level).isWaitingToResume(), "the saved game didn't come back waiting for a key");
				for (BlockPos p : geometry.frame()) {
					check(level.getBlockState(p).is(ModBlocks.FRAME), "frame missing after reload at " + p.toShortString());
				}
				base(level).tapFire(null); // any key: countdown, then carry on
			}
			case 90 -> check(base(level).isWaitingToResume(), "resumed before the countdown finished");
			case 160 -> {
				// By now leftover displays from before the restart have been swept too.
				check(!base(level).isWaitingToResume() && base(level).isRunning() && !game(level).isPaused(),
						"the game didn't carry on after the countdown");
				checkWorldMatches(level, geometry);
				pass("after a restart the game is back, and a key and a countdown carry it on");
				Skycrawler.LOGGER.info(PREFIX + "PASS phase 2");
				finish(server);
			}
			default -> {
			}
		}
	}

	/** Every obstacle, segment, shot and ship part in the game is in the world, and nothing else is. */
	private static void checkWorldMatches(ServerLevel level, BoardGeometry geometry) {
		SkycrawlerGame game = game(level);
		for (int y = 0; y < geometry.height(); y++) {
			for (int x = 0; x < geometry.width(); x++) {
				check((game.field().get(x, y) > 0) == level.getBlockState(geometry.cell(x, y)).is(ModBlocks.BOARD_CELL),
						"obstacle out of step at " + x + ", " + y);
			}
		}
		int segments = 0;
		for (Creature c : game.creatures()) {
			segments += c.segments().size();
		}
		check(count(level, BoardVisuals.CREATURE_TAG) == segments, "expected " + segments + " segment displays, found "
				+ count(level, BoardVisuals.CREATURE_TAG));
		check(count(level, BoardVisuals.SHOT_TAG) == game.shots().size(), "expected " + game.shots().size()
				+ " shot displays, found " + count(level, BoardVisuals.SHOT_TAG));
		check(count(level, BoardVisuals.FALLING_TAG) == 2 * game.falling().size(), "expected a block and a streak for each of "
				+ game.falling().size() + " falling, found " + count(level, BoardVisuals.FALLING_TAG));
		check(count(level, BoardVisuals.BONUS_TAG) == (game.bonus() == null ? 0 : 3), "wrong number of bonus target parts: "
				+ count(level, BoardVisuals.BONUS_TAG));
		check(count(level, BoardVisuals.SHIP_TAG) == 2, "expected 2 ship parts, found " + count(level, BoardVisuals.SHIP_TAG));
		check(countText(level) == 1, "expected 1 score text, found " + countText(level));
	}

	private static void placeBase(ServerLevel level) {
		level.setBlock(BASE, ModBlocks.GAME_BASE.defaultBlockState().setValue(GameBaseBlock.FACING, Direction.NORTH),
				Block.UPDATE_ALL);
	}

	private static void applyFrame(ServerLevel level, FrameStyle frame) {
		base(level).applySettings(new BoardSettings(Difficulty.EASY, frame, BlockTheme.WOOL, Steering.KEYS));
	}

	private static void prepare(ServerLevel level, FrameStyle frame) {
		applyFrame(level, frame);
		Component problem = base(level).prepare(level);
		check(problem == null, "start refused: " + (problem == null ? "" : problem.getString()));
	}

	private static GameBaseBlockEntity base(ServerLevel level) {
		if (level.getBlockEntity(BASE) instanceof GameBaseBlockEntity base) {
			return base;
		}
		throw new IllegalStateException("no base block entity at " + BASE.toShortString());
	}

	private static SkycrawlerGame game(ServerLevel level) {
		SkycrawlerGame game = base(level).game();
		if (game == null) {
			throw new IllegalStateException("no game running");
		}
		return game;
	}

	private static int countCells(ServerLevel level, BoardGeometry geometry) {
		int n = 0;
		for (BlockPos p : geometry.playfield()) {
			if (level.getBlockState(p).is(ModBlocks.BOARD_CELL)) {
				n++;
			}
		}
		return n;
	}

	/** Block displays carrying a tag. */
	private static int count(ServerLevel level, String tag) {
		return level.getEntities(EntityTypes.BLOCK_DISPLAY, e -> e.entityTags().contains(tag)).size();
	}

	private static int countText(ServerLevel level) {
		return level.getEntities(EntityTypes.TEXT_DISPLAY, e -> e.entityTags().contains(BoardVisuals.TAG)).size();
	}

	private static void pass(String what) {
		Skycrawler.LOGGER.info(PREFIX + "ok: " + what);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static void finish(MinecraftServer server) {
		finished = true;
		server.halt(false);
	}
}
