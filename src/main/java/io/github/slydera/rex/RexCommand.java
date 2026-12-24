package io.github.slydera.rex;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /rex tunnel [on|off]} for everyone, and operator commands to try things without waiting for luck:
 * {@code /rex ability <name>} and {@code /rex charge}.
 */
final class RexCommand {
	private RexCommand() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			LiteralArgumentBuilder<CommandSourceStack> ability = Commands.literal("ability").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));

			for (Ability value : Ability.values()) {
				ability.then(Commands.literal(value.id).executes(context -> {
					ServerPlayer player = context.getSource().getPlayerOrException();
					value.start(player, mineTarget(player));
					return 1;
				}));
			}

			ability.then(Commands.literal("prism_beam").executes(context -> {
				ServerPlayer player = context.getSource().getPlayerOrException();
				AbilityManager.add(new PrismBeam(player, player.getLookAngle()));
				return 1;
			}));

			dispatcher.register(Commands.literal("rex")
					.then(ability)
					.then(Commands.literal("charge").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(context -> charge(context.getSource())))
					.then(Commands.literal("tunnel")
							.executes(context -> tunnel(context.getSource(), !TunnelMining.isEnabled(context.getSource().getPlayerOrException())))
							.then(Commands.literal("on").executes(context -> tunnel(context.getSource(), true)))
							.then(Commands.literal("off").executes(context -> tunnel(context.getSource(), false)))));
		});
	}

	/** Mines the block that the player looks at, or picks a spot in the air in front of them. */
	private static BlockPos mineTarget(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
		BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

		if (hit.getType() == HitResult.Type.BLOCK) {
			AbilityManager.mineByAbility(player, hit.getBlockPos(), player.getMainHandItem(), 1.0);
			return hit.getBlockPos();
		}

		return BlockPos.containing(eye.add(player.getLookAngle().scale(3.0)));
	}

	private static int tunnel(CommandSourceStack source, boolean enabled) throws CommandSyntaxException {
		TunnelMining.setEnabled(source.getPlayerOrException(), enabled);
		source.sendSuccess(() -> Component.translatable(enabled ? "commands.rex.tunnel.on" : "commands.rex.tunnel.off"), false);
		return 1;
	}

	private static int charge(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		PrismState state = PrismState.get(player);
		PrismState.set(player, state.withCharge(state.requirement()));
		Chaotization.announceReady(player);
		return 1;
	}
}
