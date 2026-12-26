package io.github.slydera.rex;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Mines a few more blocks with each block mined by hand, so that players can walk straight on. They can turn it off. */
public final class TunnelMining {
	/** The height of a jump, rounded up. */
	private static final int JUMP_HEIGHT = 2;
	/** Where versions before 0.12.0 kept it. */
	private static final AttachmentType<Boolean> OLD = AttachmentRegistry.create(
			RexMod.id("tunnel_mining"), builder -> builder.persistent(Codec.BOOL).copyOnDeath());

	private TunnelMining() {
	}

	static void init() {
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> {
			Boolean enabled = listener.getPlayer().removeAttached(OLD);

			if (enabled != null) {
				setEnabled(listener.getPlayer(), enabled);
			}
		});
	}

	public static boolean isEnabled(ServerPlayer player) {
		return RexSettings.of(player).on(Settings.TUNNEL);
	}

	/** Only for this player. */
	public static void setEnabled(ServerPlayer player, boolean enabled) {
		boolean isUsual = RexSettings.of(player.level().getServer()).on(Settings.TUNNEL) == enabled;
		RexSettings.setFor(player, Settings.TUNNEL, isUsual ? null : enabled ? 1.0 : 0.0);
	}

	/**
	 * Mines the block below the mined one and the two in front of the player, however far away the mined one is.
	 * They charge Chaotization like any other, but never roll for abilities.
	 */
	static void mineExtraBlocks(ServerPlayer player, BlockPos mined, ItemStack tool) {
		if (!isEnabled(player)) {
			return;
		}

		int feetLevel = feetLevel(player);
		BlockPos below = mined.below();

		if (below.getY() >= feetLevel) {
			AbilityManager.mineByAbility(player, below, tool, 1.0);
		}

		BlockPos front = inFront(player, feetLevel);
		AbilityManager.mineByAbility(player, front, tool, 1.0);
		AbilityManager.mineByAbility(player, front.above(), tool, 1.0);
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

	/** The lowest layer of a tunnel at the player's height. What is below it is floor, and stays. */
	private static int feetLevel(ServerPlayer player) {
		// Half a block up, for floors that are a little lower than a full block
		BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.5, player.getZ());

		if (!player.onGround()) {
			// Jumping doesn't raise the floor
			for (int i = 0; i <= JUMP_HEIGHT; i++) {
				BlockPos floor = feet.below(i + 1);

				if (!player.level().getBlockState(floor).getCollisionShape(player.level(), floor).isEmpty()) {
					return floor.getY() + 1;
				}
			}
		}

		return feet.getY();
	}
}
