package com.zacmods.skitterfall.fabric.game;

import com.zacmods.skitterfall.core.Difficulty;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A Game Base's setup-menu choices. Saved with the base. */
public record BoardSettings(Difficulty difficulty, FrameStyle frame, BlockTheme theme, Steering steering) {
	public static final BoardSettings DEFAULT =
			new BoardSettings(Difficulty.NORMAL, FrameStyle.FULL, BlockTheme.BUILDER, Steering.LOOK);

	/** Sent as enum ordinals; anything out of range falls back to the default. */
	public static final StreamCodec<ByteBuf, BoardSettings> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, s -> s.difficulty().ordinal(),
			ByteBufCodecs.VAR_INT, s -> s.frame().ordinal(),
			ByteBufCodecs.VAR_INT, s -> s.theme().ordinal(),
			ByteBufCodecs.VAR_INT, s -> s.steering().ordinal(),
			(d, f, t, st) -> new BoardSettings(
					pick(Difficulty.values(), d, DEFAULT.difficulty()),
					pick(FrameStyle.values(), f, DEFAULT.frame()),
					pick(BlockTheme.values(), t, DEFAULT.theme()),
					pick(Steering.values(), st, DEFAULT.steering()))
	);

	public BoardSettings withDifficulty(Difficulty newDifficulty) {
		return new BoardSettings(newDifficulty, frame, theme, steering);
	}

	public void save(ValueOutput output) {
		output.putString("difficulty", difficulty.name());
		output.putString("frame", frame.name());
		output.putString("theme", theme.name());
		output.putString("steering", steering.name());
	}

	public static BoardSettings load(ValueInput input) {
		return new BoardSettings(
				byName(Difficulty.class, input.getStringOr("difficulty", ""), DEFAULT.difficulty()),
				byName(FrameStyle.class, input.getStringOr("frame", ""), DEFAULT.frame()),
				byName(BlockTheme.class, input.getStringOr("theme", ""), DEFAULT.theme()),
				byName(Steering.class, input.getStringOr("steering", ""), DEFAULT.steering()));
	}

	public static String difficultyLabel(Difficulty d) {
		return d.name().charAt(0) + d.name().substring(1).toLowerCase(Locale.ROOT);
	}

	private static <E> E pick(E[] values, int ordinal, E fallback) {
		return ordinal >= 0 && ordinal < values.length ? values[ordinal] : fallback;
	}

	private static <E extends Enum<E>> E byName(Class<E> type, String name, E fallback) {
		try {
			return Enum.valueOf(type, name);
		} catch (IllegalArgumentException e) {
			return fallback;
		}
	}
}
