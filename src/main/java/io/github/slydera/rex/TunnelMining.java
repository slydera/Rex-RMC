package io.github.slydera.rex;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Mines the block below each block mined by hand, so that a tunnel is high enough to walk through. Players can turn it off. */
public final class TunnelMining {
	/** The height of a jump, rounded up. */
	private static final int JUMP_HEIGHT = 2;
	private static final AttachmentType<Boolean> ENABLED = AttachmentRegistry.create(
			RexMod.id("tunnel_mining"), builder -> builder.persistent(Codec.BOOL).copyOnDeath());

	private TunnelMining() {
	}

	static void init() {
		// Loads the class, which registers the attachment
	}

	public static boolean isEnabled(ServerPlayer player) {
		return player.getAttachedOrElse(ENABLED, true);
	}

	public static void setEnabled(ServerPlayer player, boolean enabled) {
		player.setAttached(ENABLED, enabled);
	}

	/** The extra block charges Chaotization like any other, but never rolls for abilities. */
	static void mineBelow(ServerPlayer player, BlockPos mined, ItemStack tool) {
		BlockPos below = mined.below();

		if (isEnabled(player) && below.getY() >= feetLevel(player)) {
			AbilityManager.mineByAbility(player, below, tool, 1.0);
		}
	}

	/** The lowest layer of a tunnel at the player's height. What is below it is floor, and stays. */
	private static int feetLevel(ServerPlayer player) {
		ServerLevel level = player.level();
		// Half a block up, for floors that are a little lower than a full block
		BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.5, player.getZ());

		if (!player.onGround()) {
			// Jumping doesn't raise the floor
			for (int i = 0; i < JUMP_HEIGHT && level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty(); i++) {
				feet = feet.below();
			}
		}

		return feet.getY();
	}
}
