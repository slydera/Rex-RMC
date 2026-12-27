package io.github.slydera.rex.client.mine;

import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.mine.MineBlocks;
import io.github.slydera.rex.mine.MinePayloads;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.TeleportBoard;
import io.github.slydera.rex.mine.TeleportBoardPartBlock;
import io.github.slydera.rex.mine.TeleportBoardBlockEntity;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Which button of the Teleportation Board the player looks at, and what happens when they press it. Both mouse buttons do, with
 * anything in hand and from further away than blocks. Whoever sneaks clicks on the blocks of the board as on any other.
 */
public final class BoardButtons {
	/** What stands in front of the screen but still belongs to the board's blocks. */
	private static final double BLOCKS_FRONT = 0.26;

	/** The closest board, or null if none is in reach. */
	private static @Nullable BlockPos near;
	/** After a press, until the mouse button is up again. The player is in a layer by then, and shouldn't start to mine there. */
	private static boolean attackPressed;
	private static boolean usePressed;
	private static @Nullable Target pressed;
	private static long pressedAt;

	/** @param board where the {@link MineBlocks#TELEPORT_BOARD} is */
	record Target(BlockPos board, TeleportBoard.Button button) {
	}

	private BoardButtons() {
	}

	static void init() {
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			attackPressed &= client.options.keyAttack.isDown();
			usePressed &= client.options.keyUse.isDown();
			near = client.level == null || client.player == null ? null : find(client.level, client.player.getEyePosition());
		});
		LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> {
			Minecraft client = Minecraft.getInstance();
			// The board's own blocks don't look like what they are
			return client.player.isShiftKeyDown() || !(client.level.getBlockState(outline.pos()).getBlock() instanceof TeleportBoardPartBlock) && !isTargeted();
		});
	}

	private static @Nullable BlockPos find(ClientLevel level, Vec3 eye) {
		double closest = Double.MAX_VALUE;
		BlockPos found = null;
		// No board is wider than this from its middle
		double reach = TeleportBoard.REACH + TeleportBoard.SCREEN_WIDTH;

		for (int x = SectionPos.blockToSectionCoord(eye.x - reach); x <= SectionPos.blockToSectionCoord(eye.x + reach); x++) {
			for (int z = SectionPos.blockToSectionCoord(eye.z - reach); z <= SectionPos.blockToSectionCoord(eye.z + reach); z++) {
				for (BlockEntity block : level.getChunk(x, z).getBlockEntities().values()) {
					double distance = block.getBlockPos().distToCenterSqr(eye);

					if (block instanceof TeleportBoardBlockEntity && distance < Math.min(closest, reach * reach)) {
						closest = distance;
						found = block.getBlockPos();
					}
				}
			}
		}

		return found;
	}

	/** Whether the player would press a button now. */
	public static boolean isTargeted() {
		return target(Minecraft.getInstance(), 1.0F) != null;
	}

	static @Nullable Target target(Minecraft client, float partialTick) {
		LocalPlayer player = client.player;

		if (near == null || client.level == null || player == null || !player.isAlive() || player.isSpectator() || player.isShiftKeyDown() || client.gui.screen() != null) {
			return null;
		}

		MineWorld world = MineWorld.of(client.level);
		BlockState state = client.level.getBlockState(near);

		if (world == null || !state.is(MineBlocks.TELEPORT_BOARD) || !ClientPlayNetworking.canSend(MinePayloads.PressBoard.TYPE)) {
			return null;
		}

		Vec3 eye = player.getEyePosition(partialTick);
		Vec3 view = player.getViewVector(partialTick).scale(TeleportBoard.REACH);
		Vec3 hit = TeleportBoard.hit(near, state, eye, eye.add(view));

		if (hit == null) {
			return null;
		}

		for (TeleportBoard.Button button : TeleportBoard.buttons(world.layers())) {
			if (button.contains(hit.x, hit.y)) {
				return isBlocked(client, player, state, eye, view) ? null : new Target(near, button);
			}
		}

		return null;
	}

	/** Whether something is between the player and the screen. Grass and flowers don't count. */
	private static boolean isBlocked(Minecraft client, LocalPlayer player, BlockState state, Vec3 eye, Vec3 view) {
		if (client.hitResult != null && client.hitResult.getType() == HitResult.Type.ENTITY) {
			return true;
		}

		Direction front = state.getValue(HorizontalDirectionalBlock.FACING);
		double before = TeleportBoard.toBoard(near, state, eye).z - BLOCKS_FRONT;
		double part = -before / (view.x * front.getStepX() + view.z * front.getStepZ());
		return before > 0.0 && client.level.clip(new ClipContext(eye, eye.add(view.scale(part)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS;
	}

	/** Called for every click of the attack button. Returns whether it was for the board. */
	public static boolean attack(Minecraft client) {
		// Keys that are held go on clicking
		return attackPressed || (attackPressed = press(client, client.options.keyAttack, client.options.toggleAttack()));
	}

	/** Called for every click of the use button. Returns whether it was for the board. */
	public static boolean use(Minecraft client) {
		return usePressed || (usePressed = press(client, client.options.keyUse, client.options.toggleUse()));
	}

	/** Whether holding the attack button must do nothing. */
	public static boolean stopsAttack() {
		return attackPressed || isTargeted();
	}

	/** Whether holding the use button must do nothing. */
	public static boolean stopsUse() {
		return usePressed || isTargeted();
	}

	private static boolean press(Minecraft client, KeyMapping key, OptionInstance<Boolean> toggles) {
		Target target = target(client, 1.0F);

		if (target == null) {
			return false;
		}

		if (toggles.get() && key.isDown()) {
			// With Minecraft's own toggle, the click has turned the button on for good. This turns it off again
			key.setDown(true);
		}

		pressed = target;
		pressedAt = Util.getMillis();
		client.player.swing(InteractionHand.MAIN_HAND, client.player.getMainHandItem().getInteractAnimation(), false);
		ClientPlayNetworking.send(new MinePayloads.PressBoard(target.board, target.button.target()));

		if (Option.SOUND_BOARD.isOn()) {
			boolean works = target.button.target() != TeleportBoard.BACK || MineHud.canGoBack();
			client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.CHERRY_WOOD_BUTTON_CLICK_ON, works ? 1.0F : 0.7F, 0.8F));
		}

		return true;
	}

	/** How long ago this button was pressed, in milliseconds. */
	static long sincePress(BlockPos board, int target) {
		return pressed != null && pressed.board.equals(board) && pressed.button.target() == target ? Util.getMillis() - pressedAt : Long.MAX_VALUE;
	}
}
