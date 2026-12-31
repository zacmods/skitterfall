package com.zacmods.skycrawler.fabric.game;

import com.mojang.math.Transformation;
import com.zacmods.skycrawler.core.Creature;
import com.zacmods.skycrawler.core.GameEvent;
import com.zacmods.skycrawler.core.Pos;
import com.zacmods.skycrawler.core.SkycrawlerGame;
import com.zacmods.skycrawler.fabric.block.CellMaterial;
import com.zacmods.skycrawler.fabric.mixin.BlockDisplayAccessor;
import com.zacmods.skycrawler.fabric.mixin.DisplayAccessor;
import com.zacmods.skycrawler.fabric.mixin.TextDisplayAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Everything on a board that isn't a Board Cell or Frame block: the creature, falling blocks, the bonus
 * target, the ship and its shots (block display entities), the frame parts of the Glass and Light beams styles, hit flashes, effects
 * and sounds, and the score text.
 *
 * <p>All of it is vanilla entities, particles and sounds sent from the server. Every entity is tagged
 * with this board's position (and its kind), so leftovers from before a reload can be found and removed.
 *
 * <p>The player stands well back, so anything that matters is a display entity or a loud sound:
 * Minecraft doesn't show ordinary particles past 32 blocks, and a sound at volume 1 stops at 16.
 */
public final class BoardVisuals {
	/** Tag on every Skycrawler display entity. */
	public static final String TAG = "skycrawler";
	/** Extra tags by kind, so each kind can be counted or cleared on its own. */
	public static final String CREATURE_TAG = "skycrawler_creature";
	public static final String SHIP_TAG = "skycrawler_ship";
	public static final String SHOT_TAG = "skycrawler_shot";
	public static final String FALLING_TAG = "skycrawler_falling";
	public static final String BONUS_TAG = "skycrawler_bonus";
	public static final String FLASH_TAG = "skycrawler_flash";
	public static final String DECOR_TAG = "skycrawler_decor";

	/** Most ticks a display takes to glide to a new square. More is smoother but trails further behind the real position. */
	private static final int CREATURE_GLIDE = 3;
	private static final int FALLING_GLIDE = 2;
	private static final int BONUS_GLIDE = 3;
	/** Ticks between the bonus target's wings going up and down. */
	private static final int FLAP_TICKS = 5;
	private static final int SHIP_GLIDE = 2;
	private static final int SHOT_GLIDE = 1;
	private static final int FLASH_TICKS = 4;
	private static final float VIEW_RANGE = 3.0f;
	/** Far enough to hear from 60 blocks away. */
	private static final float LOUD = 4.0f;
	/** Width of the Light beams' glass sheath and their bright core, in blocks. */
	private static final float BEAM = 0.84f;
	private static final float BEAM_CORE = 0.34f;

	/** A block display and the block it shows. */
	private static final class Shown {
		final Display.BlockDisplay display;
		BlockState look;

		Shown(Display.BlockDisplay display, BlockState look) {
			this.display = display;
			this.look = look;
		}
	}

	private static final class Flash {
		final Display.BlockDisplay display;
		int ticks = FLASH_TICKS;

		Flash(Display.BlockDisplay display) {
			this.display = display;
		}
	}

	private final String boardTag;
	/** By segment id and shot id, which never change, so each keeps its display as the creature splits. */
	private final Map<Integer, Shown> segments = new HashMap<>();
	private final Map<Integer, Shown> shots = new HashMap<>();
	/** Falling blocks and the bright streak above each, by the block's id. */
	private final Map<Integer, Shown> falling = new HashMap<>();
	private final Map<Integer, Shown> streaks = new HashMap<>();
	/** The bonus target's parts: its body, then its two wings. */
	private final List<Display.BlockDisplay> bonus = new ArrayList<>();
	/** Counts up while the bonus target flies, to time its wings. */
	private int flap;
	private final List<Shown> ship = new ArrayList<>();
	private final List<Flash> flashes = new ArrayList<>();
	private final List<Display.BlockDisplay> frameDecor = new ArrayList<>();
	private String frameDecorKey = "";
	private Display.TextDisplay scoreText;
	private String shownText = "";
	private String idleText = "Skycrawler";
	/** First line while a game runs: who is playing. */
	private String gameHeader;
	/** Extra line under the score, e.g. how to carry on when paused, or a countdown number. */
	private String note;
	private BlockTheme theme = BlockTheme.BUILDER;

	public BoardVisuals(BlockPos basePos) {
		this.boardTag = "skycrawler_" + basePos.getX() + "_" + basePos.getY() + "_" + basePos.getZ();
	}

	public void setTheme(BlockTheme theme) {
		this.theme = theme;
	}

	public void setGameHeader(String header) {
		this.gameHeader = header;
	}

	public void setNote(String note) {
		this.note = note;
	}

	/** The text shown on a board with no game, e.g. after building it. */
	public void setIdleText(String text) {
		idleText = text;
	}

	// ------------------------------------------------------------------ frame decorations

	/**
	 * Draws the display-entity parts of a frame style. Glass: a glass block over each (invisible)
	 * Frame block. Light beams: in each side column a bright white core inside a light-blue glass
	 * sheath, both always fully lit; the Frame blocks inside give off real light. Rebuilt only when the
	 * style or board changes, or a part went missing.
	 */
	public void updateFrameDecor(ServerLevel level, BoardGeometry geometry, FrameStyle style) {
		String key = style + "/" + geometry.facing() + "/" + geometry.base();
		if (key.equals(frameDecorKey) && frameDecor.stream().noneMatch(Entity::isRemoved)) {
			return;
		}
		discardAll(frameDecor);
		switch (style) {
			case GLASS -> {
				BlockState glass = Blocks.GLASS.defaultBlockState();
				for (BlockPos p : geometry.frame()) {
					frameDecor.add(spawn(level, glass, p, new Vector3f(), new Vector3f(1, 1, 1), DECOR_TAG, false, 0));
				}
			}
			case BEAMS -> {
				BlockState sheath = Blocks.STAINED_GLASS.lightBlue().defaultBlockState();
				BlockState core = Blocks.CONCRETE.white().defaultBlockState();
				float height = geometry.height();
				float pad = (1 - BEAM) / 2;
				float corePad = (1 - BEAM_CORE) / 2;
				for (int x : new int[] {-1, geometry.width()}) {
					BlockPos p = geometry.cell(x, 0);
					frameDecor.add(spawn(level, core, p, new Vector3f(corePad, 0, corePad),
							new Vector3f(BEAM_CORE, height, BEAM_CORE), DECOR_TAG, true, 0));
					frameDecor.add(spawn(level, sheath, p, new Vector3f(pad, 0, pad),
							new Vector3f(BEAM, height, BEAM), DECOR_TAG, true, 0));
				}
			}
			default -> {
			}
		}
		frameDecorKey = key;
	}

	// ------------------------------------------------------------------ events

	public void onEvent(ServerLevel level, BoardGeometry geometry, GameEvent event) {
		switch (event) {
			case GameEvent.WaveStarted started -> play(level, geometry.cell(geometry.width() / 2, geometry.height() - 1),
					SoundEvents.PLAYER_LEVELUP, LOUD, 0.6f);
			case GameEvent.ShotFired fired -> play(level, geometry.cell(fired.at().x(), 0),
					SoundEvents.NOTE_BLOCK_PLING, 2.0f, 2.0f);
			case GameEvent.SegmentHit hit -> {
				BlockPos at = geometry.cell(hit.at().x(), hit.at().y());
				Shown shown = segments.remove(hit.id());
				if (shown != null) {
					burst(level, at, shown.look, 12);
					shown.display.discard();
				}
				flash(level, at, hit.head() ? 2.0f : 1.5f);
				play(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, LOUD, hit.head() ? 0.7f : 1.2f);
			}
			case GameEvent.ObstacleHit hit -> {
				BlockPos at = geometry.cell(hit.at().x(), hit.at().y());
				burst(level, at, theme.obstacle(hit.hitsLeft() + 1).vanillaLook(), 8);
				play(level, at, SoundEvents.STONE.breakSound().orElseThrow().value(), hit.hitsLeft() == 0 ? LOUD : 2.0f, 1.2f);
			}
			case GameEvent.ObstacleCrushed crushed -> {
				BlockPos at = geometry.cell(crushed.at().x(), crushed.at().y());
				burst(level, at, theme.obstacle(3).vanillaLook(), 8);
				play(level, at, SoundEvents.DEEPSLATE.breakSound().orElseThrow().value(), 2.0f, 0.8f);
			}
			case GameEvent.BlockFalling block -> play(level, geometry.cell(block.at().x(), geometry.height() - 1),
					SoundEvents.NOTE_BLOCK_PLING, LOUD, 0.5f);
			case GameEvent.FallingHit hit -> {
				BlockPos at = geometry.cell(hit.at().x(), hit.at().y());
				burst(level, at, theme.obstacle(3).vanillaLook(), 16);
				flash(level, at, 2.0f);
				play(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, LOUD, 0.9f);
				play(level, at, SoundEvents.STONE.breakSound().orElseThrow().value(), LOUD, 0.8f);
			}
			case GameEvent.FallingMissed missed -> {
				BlockPos at = geometry.cell(missed.at().x(), missed.at().y());
				burst(level, at, theme.obstacle(3).vanillaLook(), 16);
				play(level, at, SoundEvents.DEEPSLATE.breakSound().orElseThrow().value(), LOUD, 0.6f);
			}
			case GameEvent.BonusAppeared appeared -> play(level,
					geometry.cell(geometry.width() / 2, geometry.height() - 1), SoundEvents.PLAYER_LEVELUP, LOUD, 1.8f);
			case GameEvent.BonusHit hit -> {
				BlockPos at = geometry.cell(hit.at().x(), hit.at().y());
				burst(level, at, CellMaterial.GOLD_BLOCK.vanillaLook(), 30);
				flash(level, at, 3.0f);
				play(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, LOUD, 1.6f);
				play(level, at, SoundEvents.PLAYER_LEVELUP, LOUD, 1.3f);
			}
			case GameEvent.WaveCleared cleared -> play(level, geometry.cell(geometry.width() / 2, geometry.height() / 2),
					SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, LOUD, 1.2f);
			case GameEvent.LifeLost lost -> {
				BlockPos at = geometry.cell(lost.at().x(), lost.at().y());
				flash(level, at, 5.0f);
				play(level, at, SoundEvents.ANVIL_LAND, LOUD, 0.6f);
			}
			case GameEvent.GameOver over -> play(level, geometry.cell(geometry.width() / 2, 0),
					SoundEvents.BEACON_DEACTIVATE, LOUD, 0.8f);
		}
	}

	// ------------------------------------------------------------------ every tick

	/** Moves everything to where the game says it is. {@code game} is null when no game is running. */
	public void update(ServerLevel level, BoardGeometry geometry, SkycrawlerGame game) {
		tickFlashes();
		if (game == null || game.isOver()) {
			discardGame();
			updateText(level, geometry, idleText);
			return;
		}
		updateCreatures(level, geometry, game);
		updateFalling(level, geometry, game);
		updateBonus(level, geometry, game);
		updateShots(level, geometry, game);
		updateShip(level, geometry, game.shipX());
		updateText(level, geometry, (gameHeader != null && !gameHeader.equals("?") ? gameHeader + "\n" : "")
				+ "Score " + game.score() + "\nWave " + game.wave() + "\nLives " + game.lives()
				+ (note != null ? "\n\n" + note : ""));
	}

	private void updateCreatures(ServerLevel level, BoardGeometry geometry, SkycrawlerGame game) {
		Set<Integer> alive = new HashSet<>();
		int glide = Math.min(CREATURE_GLIDE, game.stepTicks());
		for (Creature creature : game.creatures()) {
			boolean head = true;
			for (Creature.Segment s : creature.segments()) {
				alive.add(s.id());
				BlockState look = theme.segment(s.id(), head).vanillaLook();
				BlockPos at = geometry.cell(s.pos().x(), s.pos().y());
				Shown shown = segments.get(s.id());
				if (shown == null || shown.display.isRemoved()) {
					// A hair bigger than a block, so it never flickers against an obstacle it's passing.
					shown = new Shown(spawn(level, look, at, new Vector3f(-0.02f, -0.02f, -0.02f),
							new Vector3f(1.04f, 1.04f, 1.04f), CREATURE_TAG, true, glide), look);
					segments.put(s.id(), shown);
				} else if (shown.look != look) {
					((BlockDisplayAccessor) shown.display).skycrawler$setBlockState(look);
					shown.look = look;
				}
				moveTo(shown.display, at);
				head = false;
			}
		}
		discardMissing(segments, alive);
	}

	/**
	 * A falling block looks like a fresh obstacle, since that's what it leaves behind, but bigger, lit up
	 * and with a bright streak above it, so it can't be mistaken for one that's standing still.
	 */
	private void updateFalling(ServerLevel level, BoardGeometry geometry, SkycrawlerGame game) {
		Set<Integer> alive = new HashSet<>();
		for (SkycrawlerGame.Falling block : game.falling()) {
			alive.add(block.id());
			BlockPos at = geometry.cell(block.pos().x(), block.pos().y());
			follow(level, falling, block.id(), theme.obstacle(3).vanillaLook(), at,
					new Vector3f(-0.15f, -0.15f, -0.15f), new Vector3f(1.3f, 1.3f, 1.3f));
			follow(level, streaks, block.id(), CellMaterial.SEA_LANTERN.vanillaLook(), at,
					new Vector3f(0.3f, 1.15f, 0.3f), new Vector3f(0.4f, 3.5f, 0.4f));
		}
		discardMissing(falling, alive);
		discardMissing(streaks, alive);
	}

	/** Moves a falling part to a square, making it first if it isn't there or the theme changed. */
	private void follow(ServerLevel level, Map<Integer, Shown> parts, int id, BlockState look, BlockPos at,
			Vector3f offset, Vector3f scale) {
		Shown shown = parts.get(id);
		if (shown == null || shown.display.isRemoved()) {
			shown = new Shown(spawn(level, look, at, offset, scale, FALLING_TAG, true, FALLING_GLIDE), look);
			parts.put(id, shown);
		} else if (shown.look != look) {
			((BlockDisplayAccessor) shown.display).skycrawler$setBlockState(look);
			shown.look = look;
		}
		moveTo(shown.display, at);
	}

	/** The bonus target: a golden moth three squares across. It looks the same in every theme, so it's always known. */
	private void updateBonus(ServerLevel level, BoardGeometry geometry, SkycrawlerGame game) {
		SkycrawlerGame.Bonus target = game.bonus();
		if (target == null) {
			discardAll(bonus);
			return;
		}
		BlockPos at = geometry.cell(target.pos().x(), target.pos().y());
		boolean alongX = geometry.facing().getClockWise().getAxis() == Direction.Axis.X;
		if (bonus.size() != 3 || bonus.stream().anyMatch(Entity::isRemoved)) {
			discardAll(bonus);
			flap = 0;
			BlockState body = CellMaterial.GOLD_BLOCK.vanillaLook();
			BlockState wing = CellMaterial.WHITE_WOOL.vanillaLook();
			bonus.add(spawn(level, body, at, new Vector3f(0, 0, 0), new Vector3f(1, 1, 1), BONUS_TAG, true, BONUS_GLIDE));
			for (int side : new int[] {-1, 1}) {
				bonus.add(spawn(level, wing, at, wingOffset(side, alongX, true), wingSize(alongX), BONUS_TAG, true, BONUS_GLIDE));
			}
		} else if (!game.isPaused() && ++flap % FLAP_TICKS == 0) {
			boolean up = flap / FLAP_TICKS % 2 == 0;
			for (int i = 0; i < 2; i++) {
				((DisplayAccessor) bonus.get(1 + i)).skycrawler$setTransformation(new Transformation(
						wingOffset(i == 0 ? -1 : 1, alongX, up), new Quaternionf(), wingSize(alongX), new Quaternionf()));
			}
		}
		for (Display.BlockDisplay part : bonus) {
			moveTo(part, at);
		}
	}

	private static Vector3f wingSize(boolean alongX) {
		return new Vector3f(alongX ? 1.2f : 0.8f, 0.25f, alongX ? 0.8f : 1.2f);
	}

	/** Where a wing sits next to the body; {@code side} is -1 or 1 along the board. */
	private static Vector3f wingOffset(int side, boolean alongX, boolean up) {
		float along = side < 0 ? -1.15f : 0.95f;
		return new Vector3f(alongX ? along : 0.1f, up ? 0.8f : 0.1f, alongX ? 0.1f : along);
	}

	private void updateShots(ServerLevel level, BoardGeometry geometry, SkycrawlerGame game) {
		Set<Integer> alive = new HashSet<>();
		BlockState look = CellMaterial.SEA_LANTERN.vanillaLook();
		for (SkycrawlerGame.Shot shot : game.shots()) {
			alive.add(shot.id());
			Pos p = shot.pos();
			BlockPos at = geometry.cell(p.x(), p.y());
			Shown shown = shots.get(shot.id());
			if (shown == null || shown.display.isRemoved()) {
				shown = new Shown(spawn(level, look, at, new Vector3f(0.35f, 0, 0.35f),
						new Vector3f(0.3f, 1.2f, 0.3f), SHOT_TAG, true, SHOT_GLIDE), look);
				shots.put(shot.id(), shown);
			}
			moveTo(shown.display, at);
		}
		discardMissing(shots, alive);
	}

	/** The ship: a wide hull with a barrel in the middle, a little deeper than the board so it stands out. */
	private void updateShip(ServerLevel level, BoardGeometry geometry, int x) {
		BlockPos at = geometry.cell(x, 0);
		BlockState look = theme.ship().vanillaLook();
		if (ship.size() != 2 || ship.stream().anyMatch(s -> s.display.isRemoved() || s.look != look)) {
			discardShip();
			boolean alongX = geometry.facing().getClockWise().getAxis() == Direction.Axis.X;
			float wide = 1.8f;
			float deep = 1.2f;
			float w = alongX ? wide : deep;
			float d = alongX ? deep : wide;
			ship.add(new Shown(spawn(level, look, at, new Vector3f((1 - w) / 2, 0, (1 - d) / 2),
					new Vector3f(w, 0.5f, d), SHIP_TAG, true, SHIP_GLIDE), look));
			ship.add(new Shown(spawn(level, look, at, new Vector3f(0.25f, 0.4f, 0.25f),
					new Vector3f(0.5f, 0.6f, 0.5f), SHIP_TAG, true, SHIP_GLIDE), look));
		}
		for (Shown part : ship) {
			moveTo(part.display, at);
		}
	}

	private void flash(ServerLevel level, BlockPos at, float size) {
		float offset = (1 - size) / 2;
		flashes.add(new Flash(spawn(level, CellMaterial.SEA_LANTERN.vanillaLook(), at,
				new Vector3f(offset, offset, offset), new Vector3f(size, size, size), FLASH_TAG, true, 0)));
	}

	private void tickFlashes() {
		flashes.removeIf(f -> {
			if (--f.ticks > 0) {
				return false;
			}
			f.display.discard();
			return true;
		});
	}

	/** A new high score: a burst of totem sparkles and fireworks over the board, and a fanfare. */
	public void celebrate(ServerLevel level, BoardGeometry geometry) {
		BlockPos top = geometry.cell(geometry.width() / 2, geometry.height() / 2);
		level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, top.getX() + 0.5, top.getY() + 1.0, top.getZ() + 0.5,
				160, 5.0, 4.0, 5.0, 0.4);
		level.sendParticles(ParticleTypes.FIREWORK, top.getX() + 0.5, top.getY() + 3.0, top.getZ() + 0.5,
				100, 6.0, 3.0, 6.0, 0.15);
		play(level, top, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, LOUD, 1.0f);
	}

	// ------------------------------------------------------------------ cleanup

	private void discardShip() {
		for (Shown part : ship) {
			part.display.discard();
		}
		ship.clear();
	}

	private void discardGame() {
		discardMissing(segments, Set.of());
		discardMissing(shots, Set.of());
		discardMissing(falling, Set.of());
		discardMissing(streaks, Set.of());
		discardAll(bonus);
		discardShip();
	}

	private static void discardMissing(Map<Integer, Shown> shown, Set<Integer> keep) {
		shown.entrySet().removeIf(e -> {
			if (keep.contains(e.getKey())) {
				return false;
			}
			e.getValue().display.discard();
			return true;
		});
	}

	private static void discardAll(List<Display.BlockDisplay> displays) {
		for (Display.BlockDisplay d : displays) {
			d.discard();
		}
		displays.clear();
	}

	/** Removes every entity this board made. */
	public void removeAll() {
		discardGame();
		for (Flash f : flashes) {
			f.display.discard();
		}
		flashes.clear();
		discardAll(frameDecor);
		frameDecorKey = "";
		if (scoreText != null) {
			scoreText.discard();
			scoreText = null;
		}
		shownText = "";
	}

	/** Removes Skycrawler entities for this board that this object doesn't own, e.g. left over from a reload. */
	public void sweepStrays(ServerLevel level) {
		// If the score text went missing from the world without being removed, forget it so it's remade.
		if (scoreText != null && level.getEntity(scoreText.getUUID()) == null) {
			scoreText = null;
			shownText = "";
		}
		Set<Entity> owned = new HashSet<>(frameDecor);
		owned.addAll(bonus);
		segments.values().forEach(s -> owned.add(s.display));
		shots.values().forEach(s -> owned.add(s.display));
		falling.values().forEach(s -> owned.add(s.display));
		streaks.values().forEach(s -> owned.add(s.display));
		ship.forEach(s -> owned.add(s.display));
		flashes.forEach(f -> owned.add(f.display));
		if (scoreText != null) {
			owned.add(scoreText);
		}
		List<Entity> strays = new ArrayList<>();
		level.getEntities(EntityTypes.BLOCK_DISPLAY, e -> e.entityTags().contains(boardTag) && !owned.contains(e), strays);
		level.getEntities(EntityTypes.TEXT_DISPLAY, e -> e.entityTags().contains(boardTag) && !owned.contains(e), strays);
		for (Entity e : strays) {
			e.discard();
		}
	}

	/** Bursts an obstacle that is being taken away (used by the game-over crumble). */
	public void crumble(ServerLevel level, BlockPos pos, int hitsLeft) {
		burst(level, pos, theme.obstacle(hitsLeft).vanillaLook(), 6);
	}

	public void crumbleSound(ServerLevel level, BlockPos pos) {
		play(level, pos, SoundEvents.DEEPSLATE.breakSound().orElseThrow().value(), 2.0f, 1.0f);
	}

	/** A note for each countdown number, and a higher one for "go". */
	public void countdownSound(ServerLevel level, BoardGeometry geometry, boolean go) {
		play(level, geometry.cell(geometry.width() / 2, geometry.height() / 2), SoundEvents.NOTE_BLOCK_PLING,
				LOUD, go ? 2.0f : 1.0f);
	}

	// ------------------------------------------------------------------ helpers

	private static void moveTo(Display.BlockDisplay d, BlockPos p) {
		double x = p.getX();
		double y = p.getY();
		double z = p.getZ();
		if (d.getX() != x || d.getY() != y || d.getZ() != z) {
			d.setPos(x, y, z);
		}
	}

	/**
	 * A block display at a square's corner, resized and shifted within it.
	 *
	 * @param fullBright always fully lit, so moving things can be seen at night
	 * @param glide      ticks it takes to slide to a new position; 0 for things that never move
	 */
	private Display.BlockDisplay spawn(ServerLevel level, BlockState look, BlockPos at, Vector3f offset,
			Vector3f scale, String kindTag, boolean fullBright, int glide) {
		Display.BlockDisplay d = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level);
		((BlockDisplayAccessor) d).skycrawler$setBlockState(look);
		DisplayAccessor display = (DisplayAccessor) d;
		display.skycrawler$setTransformation(new Transformation(offset, new Quaternionf(), scale, new Quaternionf()));
		if (fullBright) {
			display.skycrawler$setBrightnessOverride(Brightness.FULL_BRIGHT);
		}
		if (glide > 0) {
			display.skycrawler$setPosRotInterpolationDuration(glide);
		}
		display.skycrawler$setViewRange(VIEW_RANGE);
		d.setPos(at.getX(), at.getY(), at.getZ());
		d.addTag(TAG);
		d.addTag(kindTag);
		d.addTag(boardTag);
		level.addFreshEntity(d);
		return d;
	}

	/** Score text beside the frame, on the player's right, always turned to face the viewer. */
	private void updateText(ServerLevel level, BoardGeometry geometry, String text) {
		if (scoreText == null || scoreText.isRemoved()) {
			BlockPos p = geometry.cell(geometry.width() + TEXT_GAP, geometry.height() / 2 - 4);
			Display.TextDisplay d = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level);
			DisplayAccessor display = (DisplayAccessor) d;
			display.skycrawler$setBillboardConstraints(Display.BillboardConstraints.CENTER);
			display.skycrawler$setViewRange(VIEW_RANGE);
			display.skycrawler$setTransformation(new Transformation(
					new Vector3f(), new Quaternionf(), new Vector3f(3.5f, 3.5f, 3.5f), new Quaternionf()));
			((TextDisplayAccessor) d).skycrawler$setLineWidth(200);
			((TextDisplayAccessor) d).skycrawler$setBackgroundColor(0x80000000);
			d.setPos(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
			d.addTag(TAG);
			d.addTag(boardTag);
			level.addFreshEntity(d);
			scoreText = d;
			shownText = "";
		}
		if (!text.equals(shownText)) {
			((TextDisplayAccessor) scoreText).skycrawler$setText(Component.literal(text));
			shownText = text;
		}
	}

	/** Blocks between the board's right edge and the middle of the score text. */
	public static final int TEXT_GAP = 7;

	private static void burst(ServerLevel level, BlockPos pos, BlockState look, int count) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, look),
				pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, count, 0.3, 0.3, 0.3, 0.1);
	}

	private static void play(ServerLevel level, BlockPos pos, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, pos, sound, SoundSource.BLOCKS, volume, pitch);
	}

	/** Some vanilla sounds come wrapped in a holder: the note block ones, and since 26.4 many more. */
	private static void play(ServerLevel level, BlockPos pos, Holder<SoundEvent> sound, float volume, float pitch) {
		play(level, pos, sound.value(), volume, pitch);
	}
}
