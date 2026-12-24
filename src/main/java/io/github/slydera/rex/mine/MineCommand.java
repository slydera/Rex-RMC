package io.github.slydera.rex.mine;

import java.util.Arrays;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** {@code /mine join} opens the world selector, {@code /mine join <world>} skips it, {@code /mine leave} goes back, {@code /mine reset} is for operators. */
final class MineCommand {
	private static final DynamicCommandExceptionType UNKNOWN_WORLD = new DynamicCommandExceptionType(name -> Component.translatable("commands.rex.mine.unknown", name));
	private static final SimpleCommandExceptionType NOT_NOW = new SimpleCommandExceptionType(Component.translatable("commands.rex.mine.not_now"));
	private static final SimpleCommandExceptionType NOT_THERE = new SimpleCommandExceptionType(Component.translatable("commands.rex.mine.not_there"));

	private MineCommand() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("mine")
				.then(Commands.literal("join")
						.executes(context -> select(context.getSource()))
						.then(Commands.argument("world", StringArgumentType.word())
								.suggests((context, builder) -> SharedSuggestionProvider.suggest(Arrays.stream(MineWorld.values()).map(world -> world.id), builder))
								.executes(context -> join(context.getSource(), StringArgumentType.getString(context, "world")))))
				.then(Commands.literal("leave").executes(context -> leave(context.getSource())))
				.then(Commands.literal("reset").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(context -> reset(context.getSource())))));
	}

	private static int select(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		return MineTravel.openSelector(player) ? 1 : join(source, MineWorld.values()[0].id);
	}

	private static int join(CommandSourceStack source, String name) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		MineWorld world = MineWorld.byId(name);

		if (world == null) {
			throw UNKNOWN_WORLD.create(name);
		}

		if (!MineTravel.join(player, world)) {
			throw NOT_NOW.create();
		}

		return 1;
	}

	/** As if the mine was full. */
	private static int reset(CommandSourceStack source) throws CommandSyntaxException {
		MineWorld world = MineWorld.of(source.getLevel());

		if (world == null) {
			throw NOT_THERE.create();
		}

		MineCapacity.setFilled(source.getLevel(), world, 1.0);
		return 1;
	}

	private static int leave(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();

		if (MineWorld.of(player.level()) == null) {
			throw NOT_THERE.create();
		}

		if (!MineTravel.leave(player)) {
			throw NOT_NOW.create();
		}

		return 1;
	}
}
