package io.github.slydera.rex.mine;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What is where on the Teleportation Board beside the mine: a dark screen in a wooden frame, with a button for each layer.
 * All sizes are in blocks, seen from the front: x to the right from the middle of the board, y up from the floor, and z
 * towards whoever looks at it, from the middle of its blocks. The frame around the screen is {@code art/teleport_board/build.py}.
 */
public final class TeleportBoard {
	public static final double SCREEN_WIDTH = 6.0;
	public static final double SCREEN_BOTTOM = 1.0;
	public static final double SCREEN_TOP = 4.7;
	/** The z of the screen. Everything on it is drawn a little in front. */
	public static final double SCREEN_FRONT = 0.125;
	/** The y of the middle of the title. */
	public static final double TITLE_Y = 4.42;
	/** From so far away, players can still press the buttons. */
	public static final double REACH = 9.0;
	/** The {@link Button#target} of the button that goes back to where the player was before the mine was reset. */
	public static final int BACK = -1;

	private static final double MARGIN = 0.14;
	private static final double GAP = 0.1;
	private static final double BACK_TOP = 4.16;
	private static final double BACK_HEIGHT = 0.36;
	private static final int COLUMNS = 4;

	/** @param target the layer from 0, or {@link #BACK} */
	public record Button(int target, double x0, double y0, double x1, double y1) {
		public boolean contains(double x, double y) {
			return x >= this.x0 && x <= this.x1 && y >= this.y0 && y <= this.y1;
		}
	}

	private TeleportBoard() {
	}

	/** Rows of four from the top left, the last one in the middle, below the wide button that goes back. */
	public static List<Button> buttons(int layers) {
		List<Button> buttons = new ArrayList<>();
		double left = -SCREEN_WIDTH / 2.0 + MARGIN;
		buttons.add(new Button(BACK, left, BACK_TOP - BACK_HEIGHT, -left, BACK_TOP));

		int rows = (layers + COLUMNS - 1) / COLUMNS;
		double width = (-2.0 * left - GAP * (COLUMNS - 1)) / COLUMNS;
		double top = BACK_TOP - BACK_HEIGHT - GAP;
		double height = (top - SCREEN_BOTTOM - MARGIN - GAP * (rows - 1)) / rows;

		for (int layer = 0; layer < layers; layer++) {
			int row = layer / COLUMNS;
			int inRow = Math.min(COLUMNS, layers - row * COLUMNS);
			double x = -(inRow * width + (inRow - 1) * GAP) / 2.0 + layer % COLUMNS * (width + GAP);
			double y = top - row * (height + GAP);
			buttons.add(new Button(layer, x, y - height, x + width, y));
		}

		return buttons;
	}

	/** Where the line from one point to another goes through the screen, on the front side, or null. As x and y on the board and 0. */
	public static @Nullable Vec3 hit(BlockPos board, BlockState state, Vec3 from, Vec3 to) {
		Vec3 start = toBoard(board, state, from);
		Vec3 end = toBoard(board, state, to);

		if (start.z <= SCREEN_FRONT || end.z >= SCREEN_FRONT) {
			return null;
		}

		Vec3 hit = start.lerp(end, (start.z - SCREEN_FRONT) / (start.z - end.z));
		return Math.abs(hit.x) <= SCREEN_WIDTH / 2.0 && hit.y >= SCREEN_BOTTOM && hit.y <= SCREEN_TOP ? new Vec3(hit.x, hit.y, 0.0) : null;
	}

	/** From the world to the board's own directions. */
	public static Vec3 toBoard(BlockPos board, BlockState state, Vec3 pos) {
		Direction front = state.getValue(HorizontalDirectionalBlock.FACING);
		Direction right = front.getCounterClockWise();
		Vec3 offset = pos.subtract(Vec3.atBottomCenterOf(board));
		return new Vec3(offset.x * right.getStepX() + offset.z * right.getStepZ(), offset.y, offset.x * front.getStepX() + offset.z * front.getStepZ());
	}
}
