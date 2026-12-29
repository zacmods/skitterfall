package com.zacmods.skitterfall.fabric.game;

import com.zacmods.skitterfall.core.Aim;
import com.zacmods.skitterfall.core.GameRules;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;

/**
 * Where a board stands in the world.
 *
 * <p>The board stands upright one block beyond the Game Base, in the direction the player was
 * facing when placing it. Its bottom frame row is level with the base, and board column 12 is
 * directly behind the base. Board x runs to the player's right ({@code facing.getClockWise()}),
 * board y runs up. The frame has a bottom row and two side columns; the top is open so the
 * creature can drop in from the sky.
 */
public record BoardGeometry(BlockPos base, Direction facing) {

	public int width() {
		return GameRules.WIDTH;
	}

	public int height() {
		return GameRules.HEIGHT;
	}

	/** World position of board square (x, y). x = -1 and x = width are the side frame columns, y = -1 the bottom row. */
	public BlockPos cell(int x, int y) {
		Direction right = facing.getClockWise();
		return base.relative(facing, 1).relative(right, x - width() / 2).above(1 + y);
	}

	/** Every frame block: bottom row (with corners) and the two side columns. */
	public List<BlockPos> frame() {
		List<BlockPos> out = new ArrayList<>();
		for (int x = -1; x <= width(); x++) {
			out.add(cell(x, -1));
		}
		for (int y = 0; y < height(); y++) {
			out.add(cell(-1, y));
			out.add(cell(width(), y));
		}
		return out;
	}

	/** Every square inside the frame. */
	public List<BlockPos> playfield() {
		List<BlockPos> out = new ArrayList<>();
		for (int y = 0; y < height(); y++) {
			for (int x = 0; x < width(); x++) {
				out.add(cell(x, y));
			}
		}
		return out;
	}

	/** Frame plus playfield: the space that must be clear before building. */
	public List<BlockPos> footprint() {
		List<BlockPos> out = new ArrayList<>(frame());
		out.addAll(playfield());
		return out;
	}

	/** The column under the player's crosshair, or empty if they're looking away from the board. */
	public OptionalInt columnUnderCrosshair(ServerPlayer player) {
		Direction right = facing.getClockWise();
		BlockPos corner = cell(0, 0);
		double dx = player.getX() - (corner.getX() + 0.5);
		double dz = player.getZ() - (corner.getZ() + 0.5);
		double alongBoard = dx * right.getStepX() + dz * right.getStepZ() + 0.5;
		double toBoard = -(dx * facing.getStepX() + dz * facing.getStepZ()) - 0.5;
		// Minecraft's yaw: 0 is south (+z), 90 is west (-x).
		double yaw = Math.toRadians(player.getYRot());
		double lookX = -Math.sin(yaw);
		double lookZ = Math.cos(yaw);
		return Aim.column(alongBoard, toBoard,
				lookX * right.getStepX() + lookZ * right.getStepZ(),
				lookX * facing.getStepX() + lookZ * facing.getStepZ(), width());
	}
}
