package io.github.slydera.rex;

import java.util.List;

import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Mines a few more blocks with each block mined by hand, so that players can walk straight on. They can turn it off. */
public final class TunnelMining {
	/** The height of a jump, rounded up. */
	private static final int JUMP_HEIGHT = 2;
	/** Looking down more steeply than this, in degrees, is digging a shaft and not a tunnel. */
	private static final float STEEP = 70.0F;

	private TunnelMining() {
	}

	static void init() {
		RexSettings.replace(RexMod.id("tunnel_mining"), Settings.TUNNEL);
	}

	public static boolean isEnabled(ServerPlayer player) {
		return RexSettings.of(player).on(Settings.TUNNEL);
	}

	/** Only for this player. */
	public static void setEnabled(ServerPlayer player, boolean enabled) {
		RexSettings.choose(player, Settings.TUNNEL, enabled);
	}

	/**
	 * Mines the block below the mined one and the two in front of the player, however far away the mined one is. The Stone Ravager
	 * also mines the ones behind those first two. They charge Chaotization like any other, but never roll for abilities. Whoever
	 * mines down only gets the block they aim at.
	 */
	static void mineExtraBlocks(ServerPlayer player, BlockPos mined, ItemStack tool) {
		if (!isEnabled(player)) {
			return;
		}

		int feetLevel = feetLevel(player, mined);

		if (mined.getY() < feetLevel || player.getXRot() > STEEP) {
			return;
		}

		mineAbove(player, mined.below(), feetLevel, tool);

		if (tool.getItem() instanceof StoneRavagerItem) {
			BlockPos behind = mined.relative(through(player, mined));
			mineAbove(player, behind, feetLevel, tool);
			mineAbove(player, behind.below(), feetLevel, tool);
		}

		BlockPos front = inFront(player, feetLevel);
		AbilityManager.mineByAbility(player, front, tool, 1.0);
		AbilityManager.mineByAbility(player, front.above(), tool, 1.0);
	}

	/** Unless it is floor. */
	private static void mineAbove(ServerPlayer player, BlockPos pos, int feetLevel, ItemStack tool) {
		if (pos.getY() >= feetLevel) {
			AbilityManager.mineByAbility(player, pos, tool, 1.0);
		}
	}

	/** The way from the side of the block that the player looks at to the one behind it. Never down, as that would dig a hole. */
	private static Direction through(ServerPlayer player, BlockPos mined) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange() + 2.0));
		BlockHitResult hit = AABB.clip(List.of(new AABB(mined)), eye, end, BlockPos.ZERO);
		// Without a hit, the player has already looked on
		return hit == null || hit.getDirection() == Direction.UP ? player.getDirection() : hit.getDirection().getOpposite();
	}

	/** The block that the player walks into first when going straight ahead. */
	private static BlockPos inFront(ServerPlayer player, int y) {
		double yaw = Math.toRadians(player.getYRot());
		double x = -Math.sin(yaw);
		double z = Math.cos(yaw);
		int blockX = Mth.floor(player.getX());
		int blockZ = Mth.floor(player.getZ());
		// How far it is to the sides of the player's block
		double toX = (x > 0.0 ? blockX + 1 - player.getX() : player.getX() - blockX) / Math.abs(x);
		double toZ = (z > 0.0 ? blockZ + 1 - player.getZ() : player.getZ() - blockZ) / Math.abs(z);
		return toX < toZ ? new BlockPos(blockX + (x > 0.0 ? 1 : -1), y, blockZ) : new BlockPos(blockX, y, blockZ + (z > 0.0 ? 1 : -1));
	}

	/**
	 * The lowest layer of a tunnel at the player's height. What is below it is floor, and stays.
	 *
	 * @param mined is gone already, but was floor if it is below the player. Null if no block was just mined
	 */
	static int feetLevel(ServerPlayer player, @Nullable BlockPos mined) {
		// Half a block up, for floors that are a little lower than a full block
		BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.5, player.getZ());

		if (!player.onGround()) {
			// Jumping doesn't raise the floor
			for (int i = 0; i <= JUMP_HEIGHT; i++) {
				BlockPos floor = feet.below(i + 1);

				if (floor.equals(mined) || !player.level().getBlockState(floor).getCollisionShape(player.level(), floor).isEmpty()) {
					return floor.getY() + 1;
				}
			}
		}

		return feet.getY();
	}
}
