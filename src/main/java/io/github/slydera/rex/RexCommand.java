package io.github.slydera.rex;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CaveMessages;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.settings.AdminPanel;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * {@code /rex tunnel [on|off]} and {@code /rex cavemessages [on|off]} for everyone, and operator commands to try things without waiting for luck:
 * {@code /rex ability <name>}, {@code /rex charge} and {@code /rex cave <type> [size]}. {@code /rex panel} opens the admin panel,
 * which has all of them and the {@link Settings}.
 */
final class RexCommand {
	private static final SimpleCommandExceptionType NOT_AN_OPERATOR = new SimpleCommandExceptionType(Component.translatable("commands.rex.panel.not_operator"));
	private static final SimpleCommandExceptionType CHEATS_ARE_OFF = new SimpleCommandExceptionType(Component.translatable("commands.rex.panel.no_cheats"));
	private static final SimpleCommandExceptionType NO_MOD = new SimpleCommandExceptionType(Component.translatable("commands.rex.panel.no_mod"));
	private static final SimpleCommandExceptionType NO_ROOM = new SimpleCommandExceptionType(Component.translatable("commands.rex.cave.no_room"));

	private RexCommand() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			LiteralArgumentBuilder<CommandSourceStack> ability = Commands.literal("ability").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));

			for (Ability value : Ability.values()) {
				ability.then(ability(value.id));
			}

			ability.then(ability(RexActions.BEAM));

			LiteralArgumentBuilder<CommandSourceStack> cave = Commands.literal("cave").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
					.then(cave("normal", null));
			Caves.ALL.forEach(type -> cave.then(cave(type.id(), type)));

			dispatcher.register(Commands.literal("rex")
					.then(ability)
					.then(Commands.literal("charge").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(context -> charge(context.getSource())))
					.then(cave)
					// Everyone can see it, so that whoever has no right to it gets to know why
					.then(Commands.literal("panel").executes(context -> openPanel(context.getSource())))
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

	private static LiteralArgumentBuilder<CommandSourceStack> ability(String id) {
		return Commands.literal(id).executes(context -> {
			RexActions.ability(context.getSource().getPlayerOrException(), id);
			return 1;
		});
	}

	private static LiteralArgumentBuilder<CommandSourceStack> cave(String id, @Nullable Cave type) {
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal(id).executes(context -> openCave(context.getSource(), type, null));

		for (CaveShape.Size size : CaveShape.Size.values()) {
			command.then(Commands.literal(size.id).executes(context -> openCave(context.getSource(), type, size)));
		}

		return command;
	}

	private static int openCave(CommandSourceStack source, @Nullable Cave type, CaveShape.@Nullable Size size) throws CommandSyntaxException {
		if (!RexActions.cave(source.getPlayerOrException(), type, size)) {
			throw NO_ROOM.create();
		}

		return 1;
	}

	private static int openPanel(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();

		if (!AdminPanel.mayUse(player)) {
			throw (source.getServer().isSingleplayerOwner(player.nameAndId()) ? CHEATS_ARE_OFF : NOT_AN_OPERATOR).create();
		}

		if (!AdminPanel.open(player)) {
			throw NO_MOD.create();
		}

		return 1;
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
		RexActions.charge(source.getPlayerOrException());
		return 1;
	}
}
