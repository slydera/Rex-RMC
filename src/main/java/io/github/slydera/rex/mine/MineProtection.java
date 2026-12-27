package io.github.slydera.rex.mine;

import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.BlockEvents;
import net.fabricmc.fabric.api.event.player.ItemEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the scenery of the mine worlds as it is: only the mine itself can be changed, except in creative mode or while
 * operators allow {@link Settings#DESTRUCTION}. The client asks the same questions as the server, so that blocks don't
 * vanish and come back.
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
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (isProtected(level, player, pos)) {
				return false;
			}

			if (level instanceof ServerLevel serverLevel && !EndlessRock.isOutside(level, player)) {
				EndlessRock.prepare(serverLevel, pos);
			}

			return true;
		});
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
		return !(entity instanceof Player player && player.isCreative())
				&& (isScenery(level, pos) || entity instanceof Player && MineWorld.of(level) != null && EndlessRock.isOutside(level, entity) && !mayDestroy(level));
	}

	/** Outside of the mine unless that may be destroyed, and all of the world while it is being made new. */
	public static boolean isScenery(Level level, BlockPos pos) {
		MineWorld world = MineWorld.of(level);
		return world != null && (!world.blueprint().inMine(pos) && !mayDestroy(level) || MineCapacity.isResetting(level));
	}

	private static boolean mayDestroy(Level level) {
		SettingValues settings = level instanceof ServerLevel serverLevel ? RexSettings.of(serverLevel.getServer()) : RexSettings.shown();
		return settings.on(Settings.DESTRUCTION);
	}
}
