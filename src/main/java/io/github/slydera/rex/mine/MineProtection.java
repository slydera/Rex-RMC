package io.github.slydera.rex.mine;

import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.BlockEvents;
import net.fabricmc.fabric.api.event.player.ItemEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the scenery of the mine worlds as it is: only the mine itself can be changed, except in creative mode. The client
 * asks the same questions as the server, so that blocks don't vanish and come back.
 */
public final class MineProtection {
	private MineProtection() {
	}

	static void init() {
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			if (!isProtected(level, player, pos)) {
				return InteractionResult.PASS;
			}

			if (level.isClientSide()) {
				player.sendOverlayMessage(Component.translatable("message.rex.mine.protected"));
			}

			return InteractionResult.FAIL;
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !isProtected(level, player, pos));
		// "Pass", so that players can still eat or throw things while they look at the scenery
		BlockEvents.USE_ITEM_ON.register((stack, state, level, pos, player, hand, hit) -> isProtected(level, player, pos) ? InteractionResult.PASS : null);
		BlockEvents.USE_WITHOUT_ITEM.register((state, level, pos, player, hit) -> isProtected(level, player, pos) ? InteractionResult.PASS : null);
		ItemEvents.USE_ON.register(context -> {
			BlockPos clicked = context.getClickedPos();
			Player player = context.getPlayer();
			return isProtected(context.getLevel(), player, clicked) || isProtected(context.getLevel(), player, clicked.relative(context.getClickedFace()))
					? InteractionResult.PASS : null;
		});
	}

	/** Whether this is scenery that whoever wants to change it may not touch. */
	public static boolean isProtected(Level level, @Nullable Entity entity, BlockPos pos) {
		return isScenery(level, pos) && !(entity instanceof Player player && player.isCreative());
	}

	public static boolean isScenery(Level level, BlockPos pos) {
		MineWorld world = MineWorld.of(level);
		return world != null && !world.blueprint().inMine(pos);
	}
}
