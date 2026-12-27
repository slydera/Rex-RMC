package io.github.slydera.rex.mine;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** {@code /mine join} opens the world selector, {@code /mine join <world>} skips it, {@code /mine leave} goes back, {@code /mine reset}, {@code /mine restore}, {@code /mine unlock} and {@code /mine lock} are for operators. */
final class MineCommand {
	private static final DynamicCommandExceptionType UNKNOWN_WORLD = new DynamicCommandExceptionType(name -> Component.translatable("commands.rex.mine.unknown", name));
	private static final SimpleCommandExceptionType NOT_NOW = new SimpleCommandExceptionType(Component.translatable("commands.rex.mine.not_now"));
	private static final SimpleCommandExceptionType NOT_THERE = new SimpleCommandExceptionType(Component.translatable("commands.rex.mine.not_there"));
	private static final DynamicCommandExceptionType LOCKED = new DynamicCommandExceptionType(name -> Component.translatable("commands.rex.mine.locked", name));

	private MineCommand() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("mine")
				.then(Commands.literal("join")
						.executes(context -> select(context.getSource()))
						.then(Commands.argument("world", StringArgumentType.word())
								.suggests(MineCommand::suggestWorlds)
								.executes(context -> join(context.getSource(), StringArgumentType.getString(context, "world")))))
				.then(Commands.literal("leave").executes(context -> leave(context.getSource())))
				.then(Commands.literal("reset").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(context -> reset(context.getSource(), false)))
				.then(Commands.literal("restore").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(context -> reset(context.getSource(), true)))
				.then(access("unlock", true))
				.then(access("lock", false))));
	}

	/** Opens or locks a world for players, without a gate. */
	private static LiteralArgumentBuilder<CommandSourceStack> access(String name, boolean open) {
		return Commands.literal(name).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.argument("players", EntityArgument.players())
						.executes(context -> access(context.getSource(), EntityArgument.getPlayers(context, "players"), MineWorld.values()[0].id, open))
						.then(Commands.argument("world", StringArgumentType.word())
								.suggests(MineCommand::suggestWorlds)
								.executes(context -> access(context.getSource(), EntityArgument.getPlayers(context, "players"), StringArgumentType.getString(context, "world"), open))));
	}

	private static int access(CommandSourceStack source, Collection<ServerPlayer> players, String name, boolean open) throws CommandSyntaxException {
		MineWorld world = MineWorld.byId(name);

		if (world == null) {
			throw UNKNOWN_WORLD.create(name);
		}

		for (ServerPlayer player : players) {
			if (open) {
				MineAccess.unlock(player, world);
			} else {
				MineAccess.lock(player, world);
			}
		}

		source.sendSuccess(() -> Component.translatable(open ? "commands.rex.mine.unlocked" : "commands.rex.mine.now_locked", world.displayName(), players.size()), true);
		return players.size();
	}

	private static CompletableFuture<Suggestions> suggestWorlds(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
		return SharedSuggestionProvider.suggest(Arrays.stream(MineWorld.values()).map(world -> world.id), builder);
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

		if (MineWorld.of(player.level()) != world && !MineAccess.mayEnter(player, world)) {
			throw LOCKED.create(world.displayName());
		}

		if (!MineTravel.join(player, world)) {
			throw NOT_NOW.create();
		}

		return 1;
	}

	/** @param island whether to put back all of the world, and not only the mine */
	private static int reset(CommandSourceStack source, boolean island) throws CommandSyntaxException {
		MineWorld world = MineWorld.of(source.getLevel());

		if (world == null) {
			throw NOT_THERE.create();
		}

		if (island) {
			MineCapacity.restore(world);
		} else {
			MineCapacity.reset(world);
		}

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
