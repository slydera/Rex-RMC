package io.github.slydera.rex;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CaveBuilder;
import io.github.slydera.rex.cave.CaveMessages;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.OreRolls;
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
import org.jspecify.annotations.Nullable;

/**
 * {@code /rex tunnel [on|off]} and {@code /rex cavemessages [on|off]} for everyone, and operator commands to try things without waiting for luck:
 * {@code /rex ability <name>}, {@code /rex charge} and {@code /rex cave <type> [size]}.
 */
final class RexCommand {
	private static final SimpleCommandExceptionType NO_ROOM = new SimpleCommandExceptionType(Component.translatable("commands.rex.cave.no_room"));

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

			LiteralArgumentBuilder<CommandSourceStack> cave = Commands.literal("cave").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
					.then(cave("normal", null));
			Caves.ALL.forEach(type -> cave.then(cave(type.id(), type)));

			dispatcher.register(Commands.literal("rex")
					.then(ability)
					.then(Commands.literal("charge").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(context -> charge(context.getSource())))
					.then(cave)
					.then(Commands.literal("cavemessages")
							.executes(context -> caveMessages(context.getSource(), !CaveMessages.isEnabled(context.getSource().getPlayerOrException())))
							.then(Commands.literal("on").executes(context -> caveMessages(context.getSource(), true)))
							.then(Commands.literal("off").executes(context -> caveMessages(context.getSource(), false))))
					.then(Commands.literal("tunnel")
							.executes(context -> tunnel(context.getSource(), !TunnelMining.isEnabled(context.getSource().getPlayerOrException())))
							.then(Commands.literal("on").executes(context -> tunnel(context.getSource(), true)))
							.then(Commands.literal("off").executes(context -> tunnel(context.getSource(), false)))));
		});
	}

	private static LiteralArgumentBuilder<CommandSourceStack> cave(String id, @Nullable Cave type) {
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(id).executes(context -> openCave(context.getSource(), type, CaveShape.Size.random(OreRolls.RANDOM)));

		for (CaveShape.Size size : CaveShape.Size.values()) {
			command.then(Commands.literal(size.id).executes(context -> openCave(context.getSource(), type, size)));
		}

		return command;
	}

	private static int openCave(CommandSourceStack source, @Nullable Cave type, CaveShape.Size size) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		MineWorld world = MineWorld.of(player.level());

		if (world == null || !CaveBuilder.open(player, world, mineTarget(player), player.getLookAngle(), type, size, PrismConfig.PICKAXE_LUCK)) {
			throw NO_ROOM.create();
		}

		return 1;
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

	private static int caveMessages(CommandSourceStack source, boolean enabled) throws CommandSyntaxException {
		CaveMessages.setEnabled(source.getPlayerOrException(), enabled);
		source.sendSuccess(() -> Component.translatable(enabled ? "commands.rex.cavemessages.on" : "commands.rex.cavemessages.off"), false);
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
