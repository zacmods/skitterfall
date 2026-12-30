package com.zacmods.skitterfall.fabric.block.entity;

import com.zacmods.skitterfall.fabric.network.Popups;
import com.zacmods.skitterfall.core.Rewards;
import com.zacmods.skitterfall.core.SkitterGame;
import com.zacmods.skitterfall.core.Difficulty;
import com.zacmods.skitterfall.core.Field;
import com.zacmods.skitterfall.core.GameEvent;
import com.zacmods.skitterfall.core.GameRules;
import com.zacmods.skitterfall.core.Input;
import com.zacmods.skitterfall.core.HighScores;
import com.zacmods.skitterfall.fabric.Skitterfall;
import com.zacmods.skitterfall.fabric.block.FrameBlock;
import com.zacmods.skitterfall.fabric.block.GameBaseBlock;
import com.zacmods.skitterfall.fabric.block.ModBlocks;
import com.zacmods.skitterfall.fabric.game.BoardGeometry;
import com.zacmods.skitterfall.fabric.game.BoardSettings;
import com.zacmods.skitterfall.fabric.game.FrameStyle;
import com.zacmods.skitterfall.fabric.game.BoardVisuals;
import com.zacmods.skitterfall.fabric.game.LoadedBases;
import com.zacmods.skitterfall.fabric.game.Steering;
import com.zacmods.skitterfall.fabric.network.RemoteControl;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Runs one game of Skitterfall and keeps the world in step with it.
 *
 * <p>The game is always the truth. Obstacles are real Board Cell blocks: a square is set whenever it
 * changes, and once a second every square is checked against the world, so a cell that went missing is
 * put back and a stray block in the playfield is broken (and drops as an item). Everything that moves
 * is drawn by {@link BoardVisuals}.
 */
public class GameBaseBlockEntity extends BlockEntity {
	/** How far away players can be to get messages from this board, and to control it. */
	public static final int RANGE = 64;
	private static final int WORLD_CHECK_INTERVAL = 20;
	private static final int CONTROLLER_CHECK_INTERVAL = 10;
	private static final int STRAY_SWEEP_INTERVAL = 100;
	private static final int CRUMBLE_INTERVAL = 2;
	private static final int COUNTDOWN_TICKS = 60;
	private static final String RESUME_NOTE = "Paused\nAny game key: continue\nSneak + Pause: stop";
	private static final String READY_TEXT = "Ready\n\nLeft-click with\nthe Remote to start";

	@Nullable
	private SkitterGame game;
	/** True while the board stands. Saved. */
	private boolean built;
	private boolean firstTick = true;
	private int worldCheckTimer;
	private int straySweepTimer;
	/** Hits left on the obstacle last drawn in each square, so only changed squares are touched. */
	private final int[] drawn = new int[GameRules.WIDTH * GameRules.HEIGHT];
	/** The last player who used the Remote on this board, while they still hold it. */
	@Nullable
	private UUID controller;
	/** The keys that player is holding, also between games, so holding fire through the countdown works. */
	private final Set<Input> held = EnumSet.noneOf(Input.class);
	private int controllerCheckTimer;
	private final BoardVisuals visuals;
	/** The setup-menu choices. Saved. */
	private BoardSettings settings = BoardSettings.DEFAULT;
	/** After a game ends, the obstacles left, removed a row at a time from the top. */
	@Nullable
	private Field crumbleField;
	private int crumbleTimer;
	/** Set while the board is ready and waiting for the first game key. */
	private boolean ready;
	/** Ticks left in the 3-2-1 countdown, or -1 when not counting down. */
	private int countdown = -1;
	/** This board's best games. Saved. */
	private HighScores highScores = new HighScores();
	/** Who is playing the current game (the player whose key started it), for the high-score table. */
	@Nullable
	private UUID playerId;
	private String playerName = "?";
	/** Set while a game is held (after a reload, or when its area unloaded), waiting for a key to carry on. */
	private boolean resumePending;

	public GameBaseBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.GAME_BASE, pos, state);
		this.visuals = new BoardVisuals(pos);
	}

	// ------------------------------------------------------------------ ticking

	public static void serverTick(Level level, BlockPos pos, BlockState state, GameBaseBlockEntity base) {
		if (level instanceof ServerLevel serverLevel) {
			base.tickServer(serverLevel);
		}
	}

	private void tickServer(ServerLevel level) {
		if (firstTick) {
			firstTick = false;
			LoadedBases.add(this);
		}
		if (--straySweepTimer <= 0) {
			// Display entities saved with the chunk before a reload; they load a little after the base.
			straySweepTimer = STRAY_SWEEP_INTERVAL;
			visuals.sweepStrays(level);
		}
		if (!built) {
			return;
		}
		if (!boardLoaded(level)) {
			// Part of the board's area isn't loaded (it can span three chunks). Touch nothing, and hold
			// the game until the player comes back and presses a key.
			if (game != null && !game.isOver() && !resumePending) {
				holdForResume();
			}
			countdown = -1;
			return;
		}
		BoardGeometry geometry = geometry();
		boolean checkWorld = --worldCheckTimer <= 0;
		if (checkWorld) {
			worldCheckTimer = WORLD_CHECK_INTERVAL;
			drawFrame(level);
		}
		checkController(level);
		tickCountdown(level);

		if (game == null) {
			tickCrumble(level);
			drawPlayfield(level, checkWorld);
			visuals.update(level, geometry, null);
			return;
		}

		steer(level, geometry);
		game.tick();
		boolean over = false;
		for (GameEvent event : game.drainEvents()) {
			visuals.onEvent(level, geometry, event);
			over |= handleEvent(level, event);
		}
		if (over) {
			crumbleField = game.field();
			crumbleTimer = 0;
			game = null;
			resumePending = false;
		}

		drawPlayfield(level, checkWorld);
		visuals.update(level, geometry, game);
		// The game changes every tick: make sure the newest state is what gets saved with the chunk.
		setChanged();
	}

	/**
	 * True when every chunk the board, its sky and its score text use is loaded. The board is wider than
	 * a chunk, so checking its two ends isn't enough.
	 */
	private boolean boardLoaded(ServerLevel level) {
		BoardGeometry g = geometry();
		int last = g.width() + BoardVisuals.TEXT_GAP;
		// From x = -3: the bonus target starts and ends a little outside the frame.
		for (int x = -3; x < last; x += 8) {
			if (!level.isLoaded(g.cell(x, -1))) {
				return false;
			}
		}
		return level.isLoaded(g.cell(last, -1));
	}

	/** Look-to-steer: points the ship at the column under the player's crosshair. */
	private void steer(ServerLevel level, BoardGeometry geometry) {
		if (game == null || controller == null || settings.steering() != Steering.LOOK) {
			return;
		}
		if (level.getPlayerByUUID(controller) instanceof ServerPlayer player && RemoteControl.controls(player, this)) {
			geometry.columnUnderCrosshair(player).ifPresent(game::aim);
		}
	}

	/** Pauses the game until the next game key, which starts a countdown and then carries on. */
	private void holdForResume() {
		if (game != null) {
			game.setPaused(true);
			game.releaseAll();
		}
		resumePending = true;
		countdown = -1;
		visuals.setNote(RESUME_NOTE);
		controller = null;
		held.clear();
	}

	/**
	 * 3, 2, 1, go: a second each, shown on the score text and the action bar, with a note each second.
	 * Used both to start a new game and to carry on with a held (e.g. reloaded) one.
	 */
	private void tickCountdown(ServerLevel level) {
		if (countdown < 0) {
			return;
		}
		BoardGeometry geometry = geometry();
		if (countdown % 20 == 0 && countdown > 0) {
			String number = String.valueOf(countdown / 20);
			if (game == null) {
				visuals.setIdleText(number);
			} else {
				visuals.setNote(number);
			}
			for (ServerPlayer p : playersNearby(level)) {
				Popups.countdown(p, number, false);
			}
			visuals.countdownSound(level, geometry, false);
		}
		if (countdown == 0) {
			countdown = -1;
			for (ServerPlayer p : playersNearby(level)) {
				Popups.countdown(p, "Go!", true);
			}
			visuals.countdownSound(level, geometry, true);
			if (game != null && resumePending) {
				resumePending = false;
				visuals.setNote(null);
				game.setPaused(false);
			} else if (ready) {
				ready = false;
				game = new SkitterGame(settings.difficulty(), level.getRandom().nextLong());
				game.start();
				visuals.setGameHeader(playerName);
				messageNearby(level, Component.literal(playerName + " started a game of Skitterfall ("
						+ BoardSettings.difficultyLabel(settings.difficulty()) + ")."));
			}
			if (game != null) {
				held.forEach(this::pressInGame);
			}
			return;
		}
		countdown--;
	}

	/** Game-over effect: the obstacles break away from the top, one row every couple of ticks. */
	private void tickCrumble(ServerLevel level) {
		if (crumbleField == null || --crumbleTimer > 0) {
			return;
		}
		crumbleTimer = CRUMBLE_INTERVAL;
		BoardGeometry geometry = geometry();
		for (int y = crumbleField.height() - 1; y >= 0; y--) {
			if (crumbleField.isRowEmpty(y)) {
				continue;
			}
			for (int x = 0; x < crumbleField.width(); x++) {
				int hits = crumbleField.get(x, y);
				if (hits > 0) {
					visuals.crumble(level, geometry.cell(x, y), hits);
					crumbleField.set(x, y, 0);
				}
			}
			visuals.crumbleSound(level, geometry.cell(geometry.width() / 2, y));
			return;
		}
		crumbleField = null;
	}

	/** Returns true if the game ended. */
	private boolean handleEvent(ServerLevel level, GameEvent event) {
		switch (event) {
			case GameEvent.WaveStarted started -> popupNearby(level, "Wave " + started.wave());
			case GameEvent.BlockFalling block -> {
				if (block.first()) {
					popupNearby(level, "Look out above!");
				}
			}
			case GameEvent.BonusAppeared appeared -> {
				if (appeared.first()) {
					popupNearby(level, "Bonus target up top!");
				}
			}
			case GameEvent.BonusHit hit -> popupNearby(level, "Bonus! +" + hit.points());
			case GameEvent.LifeLost lost -> {
				if (lost.livesLeft() > 0) {
					popupNearby(level, (lost.cause() == GameEvent.Cause.FALLING_BLOCK ? "Squashed! " : "It landed! ")
							+ lost.livesLeft() + (lost.livesLeft() == 1 ? " life" : " lives") + " left");
				}
			}
			case GameEvent.GameOver over -> {
				String what = over.reason() == GameEvent.Reason.STOPPED ? "stopped" : "game over";
				messageNearby(level, Component.literal("Skitterfall " + what + ": " + playerName + " scored " + over.score()
						+ " (wave " + over.wave() + ")."));
				finishGame(level, over);
				return true;
			}
			default -> {
			}
		}
		return false;
	}

	/** High score table and rewards for a game that just ended. */
	private void finishGame(ServerLevel level, GameEvent.GameOver over) {
		// The game's own difficulty: the setup menu's may have been changed since it started.
		Difficulty difficulty = game != null ? game.difficulty() : settings.difficulty();
		int place = highScores.submit(new HighScores.Entry(playerName, over.score(), over.wave(), difficulty));
		if (place == 1) {
			messageNearby(level, Component.literal("New Skitterfall high score on this board: " + playerName + ", " + over.score() + "!"));
			visuals.celebrate(level, geometry());
		} else if (place > 1) {
			messageNearby(level, Component.literal(playerName + " made #" + place + " on this board's high scores."));
		}
		visuals.setIdleText((over.reason() == GameEvent.Reason.STOPPED ? "Stopped" : "Game over")
				+ "\n" + playerName + "  " + over.score() + "\nWave " + over.wave()
				+ highScoreText());
		payOut(level, Rewards.forGame(over.score(), difficulty));
		setChanged();
	}

	/** Gives the player who started the game what they earned, if they're still nearby. */
	private void payOut(ServerLevel level, Rewards rewards) {
		if (rewards.isEmpty() || playerId == null || !(level.getPlayerByUUID(playerId) instanceof ServerPlayer winner)
				|| winner.blockPosition().distSqr(worldPosition) > (double) RANGE * RANGE) {
			return;
		}
		winner.giveExperiencePoints(rewards.experience());
		if (rewards.emeralds() > 0) {
			ItemStack emeralds = new ItemStack(Items.EMERALD, rewards.emeralds());
			winner.getInventory().add(emeralds);
			if (!emeralds.isEmpty()) {
				// No room for some or all of them: drop those at the player's feet.
				level.addFreshEntity(new ItemEntity(level, winner.getX(), winner.getY(), winner.getZ(), emeralds));
			}
		}
		winner.sendSystemMessage(Component.literal("Skitterfall rewards: " + rewards.experience() + " experience"
				+ (rewards.emeralds() > 0 ? " and " + rewards.emeralds() + (rewards.emeralds() == 1 ? " emerald" : " emeralds") : "")
				+ "."));
	}

	/** The high-score table as display lines, starting with a blank line; empty if there are none. */
	private String highScoreText() {
		if (highScores.isEmpty()) {
			return "";
		}
		StringBuilder b = new StringBuilder("\n\nHigh scores");
		int i = 1;
		for (HighScores.Entry e : highScores.entries()) {
			b.append("\n").append(i++).append(". ").append(e.player()).append("  ").append(e.score());
		}
		return b.toString();
	}

	public HighScores highScores() {
		return highScores;
	}

	// ------------------------------------------------------------------ controls

	/** True while a frame is standing, with or without a game on it. */
	public boolean hasBoard() {
		return built;
	}

	/** Removes the frame and any cells, leaving just the base. */
	public void putAway(ServerLevel level) {
		tearDown(level);
	}

	public boolean isRunning() {
		return game != null && !game.isOver();
	}

	@Nullable
	public SkitterGame game() {
		return game;
	}

	public BoardSettings settings() {
		return settings;
	}

	/**
	 * Takes the setup menu's choices. A new frame style or theme shows straight away; the difficulty is
	 * used by the next game.
	 */
	public void applySettings(BoardSettings newSettings) {
		settings = newSettings;
		visuals.setTheme(newSettings.theme());
		worldCheckTimer = 0;
		setChanged();
	}

	/** Builds the board for the saved settings and waits for the first game key. */
	@Nullable
	public Component prepare(ServerLevel level) {
		return start(level, settings.difficulty());
	}

	@Nullable
	public Component start(ServerLevel level, Difficulty difficulty) {
		if (isRunning()) {
			return Component.literal("A game is already running on this board. Stop it first.");
		}
		if (countdown >= 0) {
			return Component.literal("The game is about to start.");
		}
		if (settings.difficulty() != difficulty) {
			applySettings(settings.withDifficulty(difficulty));
		}
		if (!built) {
			Component problem = checkClear(level, geometry());
			if (problem != null) {
				return problem;
			}
			built = true;
			Arrays.fill(drawn, 0);
			worldCheckTimer = 0;
			drawFrame(level);
		}
		// The board waits for the player to get into position: the first game key starts a countdown.
		crumbleField = null;
		game = null;
		ready = true;
		countdown = -1;
		controller = null;
		held.clear();
		visuals.setIdleText(READY_TEXT + highScoreText());
		setChanged();
		return null;
	}

	/** True while the board is built and waiting for the first game key, or counting down. */
	public boolean isReady() {
		return ready;
	}

	/** True while a game is held, waiting for a key to carry on (e.g. after a reload). */
	public boolean isWaitingToResume() {
		return game != null && resumePending;
	}

	/** True if this base's board (frame or playfield) uses that position. */
	public boolean owns(BlockPos pos) {
		return built && geometry().footprint().contains(pos);
	}

	/** A game key while nothing is moving: starts the 3-2-1 countdown. {@code starter} is who pressed it. */
	private void beginCountdown(@Nullable ServerPlayer starter) {
		if (countdown >= 0) {
			return;
		}
		if (starter != null) {
			controller = starter.getUUID();
		}
		if (ready) {
			playerId = starter == null ? null : starter.getUUID();
			playerName = starter == null ? "?" : starter.getName().getString();
			countdown = COUNTDOWN_TICKS;
		} else if (game != null && resumePending) {
			if (playerId == null && starter != null) {
				playerId = starter.getUUID();
				playerName = starter.getName().getString();
			}
			countdown = COUNTDOWN_TICKS;
		}
	}

	/** Ends a running game, or cancels a board that is ready or counting down. */
	public void stop() {
		if (game != null) {
			game.stop();
			resumePending = false;
			countdown = -1;
			visuals.setNote(null);
		} else if (ready) {
			ready = false;
			countdown = -1;
			visuals.setIdleText("Skitterfall" + highScoreText());
		}
	}

	/** Pause holds the game until a key (or resume); resume carries on after the countdown. */
	public void setPaused(boolean paused) {
		if (game == null || game.isOver()) {
			return;
		}
		if (paused) {
			if (!resumePending) {
				holdForResume();
			}
		} else if (resumePending) {
			beginCountdown(null);
		}
	}

	/**
	 * The Remote's Pause key, from wherever the player is: pauses the game; pressed again (or any
	 * game key) it carries on after the 3-2-1 countdown, so there's time to get back into position.
	 */
	public void remotePause(ServerPlayer player) {
		if (game == null || game.isOver()) {
			Popups.info(player, Component.literal(isReady() ? "Left-click to start." : "No game running."));
			return;
		}
		if (resumePending) {
			beginCountdown(player);
		} else {
			holdForResume();
			Popups.info(player, Component.literal("Paused. Pause or any game key: continue. Sneak + Pause: stop."));
		}
	}

	/** Sneak + the Remote's Pause key: stops a paused game, or cancels a board waiting to start. */
	public void remoteStop(ServerPlayer player) {
		if (game != null && !game.isOver() && !resumePending) {
			Popups.info(player, Component.literal("Pause first, then Sneak + Pause to stop."));
		} else if (game != null || isReady()) {
			stop();
			Popups.info(player, Component.literal("Stopped."));
		}
	}

	/**
	 * A control from a Remote going down or up. Already checked by {@link RemoteControl}: the player
	 * holds a Remote linked to this base and is in range.
	 */
	public void remoteInput(ServerPlayer player, Input input, boolean pressed) {
		if (!pressed) {
			if (player.getUUID().equals(controller)) {
				held.remove(input);
				if (game != null) {
					game.release(input);
				}
			}
			return;
		}
		if (!player.getUUID().equals(controller)) {
			// Someone else picked up the game: forget whatever the last player was holding.
			letGo();
			controller = player.getUUID();
		}
		held.add(input);
		if (game == null || resumePending) {
			beginCountdown(player);
		} else {
			pressInGame(input);
		}
	}

	private void pressInGame(Input input) {
		if (input == Input.FIRE || settings.steering() == Steering.KEYS) {
			game.press(input);
		}
	}

	private void letGo() {
		held.clear();
		if (game != null) {
			game.releaseAll();
		}
	}

	/**
	 * If the player driving the board put the Remote away, walked out of range or left, let go of
	 * every held key so the ship doesn't keep shooting.
	 */
	private void checkController(ServerLevel level) {
		if (controller == null || --controllerCheckTimer > 0) {
			return;
		}
		controllerCheckTimer = CONTROLLER_CHECK_INTERVAL;
		if (!(level.getPlayerByUUID(controller) instanceof ServerPlayer player) || !RemoteControl.controls(player, this)) {
			letGo();
			controller = null;
		}
	}

	/** One tap of fire from a command, which also starts a waiting game; {@code player} is who typed it, if anyone. */
	public void tapFire(@Nullable ServerPlayer player) {
		if (game == null || resumePending) {
			beginCountdown(player);
		} else if (!game.isPaused()) {
			game.press(Input.FIRE);
			game.release(Input.FIRE);
		}
	}

	// ------------------------------------------------------------------ the world

	private BoardGeometry geometry() {
		return new BoardGeometry(worldPosition, getBlockState().getValue(GameBaseBlock.FACING));
	}

	/** The board never overwrites the player's blocks: everything it needs must be air first. */
	@Nullable
	private static Component checkClear(ServerLevel level, BoardGeometry geometry) {
		for (BlockPos p : geometry.footprint()) {
			if (level.isOutsideBuildHeight(p)) {
				return Component.literal("The board doesn't fit under the height limit here.");
			}
			if (!level.getBlockState(p).isAir()) {
				return Component.literal("Something is in the way at " + p.getX() + ", " + p.getY() + ", " + p.getZ()
						+ ". The board needs a clear space " + (geometry.width() + 2) + " wide and "
						+ (geometry.height() + 1) + " tall behind the base.");
			}
		}
		return null;
	}

	private void drawFrame(ServerLevel level) {
		FrameStyle style = settings.frame();
		BoardGeometry geometry = geometry();
		int bottomY = geometry.cell(0, -1).getY();
		for (BlockPos p : geometry.frame()) {
			FrameBlock.Look look = style.lookAt(p.getY() == bottomY);
			BlockState frame = look == null ? null : ModBlocks.FRAME.defaultBlockState().setValue(FrameBlock.LOOK, look);
			boolean wanted = frame != null;
			BlockState current = level.getBlockState(p);
			if (wanted && current != frame) {
				if (!current.isAir() && !current.is(ModBlocks.FRAME)) {
					level.destroyBlock(p, true);
				}
				level.setBlock(p, frame, Block.UPDATE_ALL);
			} else if (!wanted && current.is(ModBlocks.FRAME)) {
				level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
		visuals.updateFrameDecor(level, geometry, style);
	}

	/**
	 * Sets the squares whose obstacle changed; with {@code checkWorld}, compares every square with the
	 * world instead, to put back what's missing and clear out what doesn't belong.
	 */
	private void drawPlayfield(ServerLevel level, boolean checkWorld) {
		BoardGeometry geometry = geometry();
		Field field = game != null ? game.field() : crumbleField;
		for (int y = 0; y < geometry.height(); y++) {
			for (int x = 0; x < geometry.width(); x++) {
				int i = y * geometry.width() + x;
				int hits = field == null ? 0 : field.get(x, y);
				if (!checkWorld && drawn[i] == hits) {
					continue;
				}
				drawn[i] = hits;
				BlockState wanted = hits == 0 ? Blocks.AIR.defaultBlockState()
						: ModBlocks.BOARD_CELL.withMaterial(settings.theme().obstacle(hits));
				setSquare(level, geometry.cell(x, y), wanted, geometry.facing().getOpposite());
			}
		}
	}

	private static void setSquare(ServerLevel level, BlockPos p, BlockState wanted, Direction front) {
		BlockState current = level.getBlockState(p);
		if (current == wanted) {
			return;
		}
		if (!wanted.isAir()) {
			pushOut(level, p, front);
		}
		if (!current.isAir() && !current.is(ModBlocks.BOARD_CELL)) {
			// Something else got into the playfield. Break it so it drops, rather than deleting it.
			level.destroyBlock(p, true);
		}
		level.setBlock(p, wanted, Block.UPDATE_ALL);
	}

	/**
	 * Moves anyone standing where a cell is about to appear to the front of the board (the side the
	 * player faces it from), climbing a block or two if that spot is taken, so nobody gets stuck inside.
	 */
	private static void pushOut(ServerLevel level, BlockPos p, Direction front) {
		for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(p))) {
			BlockPos out = p.relative(front);
			for (int up = 0; up < 3 && !level.getBlockState(out).isAir(); up++) {
				out = out.above();
			}
			entity.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
		}
	}

	/** Removes the frame and every cell, leaving air, and forgets the board. */
	private void tearDown(ServerLevel level) {
		if (built) {
			for (BlockPos p : geometry().footprint()) {
				BlockState current = level.getBlockState(p);
				if (current.is(ModBlocks.BOARD_CELL) || current.is(ModBlocks.FRAME)) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
			}
		}
		built = false;
		game = null;
		resumePending = false;
		ready = false;
		countdown = -1;
		crumbleField = null;
		controller = null;
		held.clear();
		visuals.setNote(null);
		visuals.removeAll();
		visuals.sweepStrays(level);
		setChanged();
	}

	// ------------------------------------------------------------------ messages

	private List<ServerPlayer> playersNearby(ServerLevel level) {
		return level.players().stream()
				.filter(p -> p.blockPosition().distSqr(worldPosition) <= (double) RANGE * RANGE)
				.toList();
	}

	private void popupNearby(ServerLevel level, String text) {
		for (ServerPlayer p : playersNearby(level)) {
			Popups.popup(p, text);
		}
	}

	private void messageNearby(ServerLevel level, Component text) {
		for (ServerPlayer p : playersNearby(level)) {
			p.sendSystemMessage(text);
		}
	}

	// ------------------------------------------------------------------ lifecycle

	/** Breaking the base takes the whole board with it. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level instanceof ServerLevel serverLevel) {
			tearDown(serverLevel);
		}
		super.preRemoveSideEffects(pos, state);
	}

	@Override
	public void setRemoved() {
		LoadedBases.remove(this);
		// Unloading or removed: take the display entities with us rather than leave them saved in the world.
		visuals.removeAll();
		super.setRemoved();
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		output.putBoolean("built", built);
		settings.save(output);
		if (game != null && !game.isOver()) {
			output.putString("game", game.save());
		}
		output.putBoolean("ready", ready);
		output.putString("high_scores", highScores.save());
		if (game != null && !game.isOver()) {
			output.putString("player_name", playerName);
			if (playerId != null) {
				output.putString("player_id", playerId.toString());
			}
		}
		super.saveAdditional(output);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		built = input.getBooleanOr("built", false);
		settings = BoardSettings.load(input);
		visuals.setTheme(settings.theme());
		game = null;
		resumePending = false;
		ready = false;
		highScores = HighScores.load(input.getStringOr("high_scores", ""));
		playerName = input.getStringOr("player_name", "?");
		try {
			String id = input.getStringOr("player_id", "");
			playerId = id.isEmpty() ? null : UUID.fromString(id);
		} catch (IllegalArgumentException e) {
			playerId = null;
		}
		visuals.setGameHeader(playerName);
		String saved = input.getStringOr("game", "");
		if (!saved.isEmpty() && built) {
			try {
				game = SkitterGame.load(saved);
				holdForResume();
			} catch (IllegalArgumentException e) {
				Skitterfall.LOGGER.warn("Couldn't load the Skitterfall game at {}: {}", worldPosition.toShortString(), e.getMessage());
				game = null;
			}
		} else if (input.getBooleanOr("ready", false) && built) {
			ready = true;
			visuals.setIdleText(READY_TEXT + highScoreText());
		} else if (built) {
			visuals.setIdleText("Skitterfall" + highScoreText());
		}
	}
}
