package io.github.slydera.rex.settings;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import io.github.slydera.rex.RexActions;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.loom.Loom;
import io.github.slydera.rex.loom.Worldknot;
import io.github.slydera.rex.mine.MineAccess;
import io.github.slydera.rex.mine.MineCapacity;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.Ware;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The server's side of the admin panel. It trusts nothing that a player's game says: whoever isn't an operator is ignored,
 * and every value is brought into its limits.
 */
public final class AdminPanel {
	/** What can be done in the panel, next to changing settings. */
	public static final String ABILITY = "ability";
	public static final String CHARGE = "charge";
	public static final String CHAOTIZE = "chaotize";
	public static final String PICKAXE = "pickaxe";
	/** Everything that a shop needs for a pickaxe or for gear. The detail is its id, as for the one above. */
	public static final String MATERIALS = "materials";
	/** The detail is the type and the size, with a slash in between. */
	public static final String CAVE = "cave";
	public static final String RESET_MINE = "reset_mine";
	/** The mine and everything around it. */
	public static final String RESTORE_ISLAND = "restore_island";
	/** Gives the item that opens a world. The detail of these three is the id of the world. */
	public static final String KNOT = "knot";
	public static final String UNLOCK = "unlock";
	public static final String LOCK = "lock";
	/** The detail is the id of the ore. */
	public static final String ORE = "ore";
	public static final String RANDOM_SIZE = "random";

	private static final int REFRESH_TICKS = 20;

	/** Who has the panel open, and whose settings they look at. */
	private static final Map<ServerPlayer, Optional<UUID>> VIEWERS = new HashMap<>();
	/** Who has said yes to the warning since they joined. */
	private static final Set<UUID> ACCEPTED = new HashSet<>();
	private static List<PanelPayloads.Person> online = List.of();

	private AdminPanel() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().registerLarge(PanelPayloads.State.TYPE, PanelPayloads.State.CODEC, 1 << 20);
		PayloadTypeRegistry.clientboundPlay().register(PanelPayloads.Warning.TYPE, PanelPayloads.Warning.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PanelPayloads.Accept.TYPE, PanelPayloads.Accept.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PanelPayloads.View.TYPE, PanelPayloads.View.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PanelPayloads.Change.TYPE, PanelPayloads.Change.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PanelPayloads.Reset.TYPE, PanelPayloads.Reset.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PanelPayloads.Act.TYPE, PanelPayloads.Act.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PanelPayloads.Close.TYPE, PanelPayloads.Close.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(PanelPayloads.Accept.TYPE, (payload, context) -> accept(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(PanelPayloads.View.TYPE, (payload, context) -> {
			if (mayUse(context.player())) {
				show(context.player(), payload.target(), false);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(PanelPayloads.Change.TYPE, (payload, context) -> change(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(PanelPayloads.Reset.TYPE, (payload, context) -> reset(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(PanelPayloads.Act.TYPE, (payload, context) -> {
			if (mayUse(context.player())) {
				act(context.player(), payload);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(PanelPayloads.Close.TYPE, (payload, context) -> VIEWERS.remove(context.player()));

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % REFRESH_TICKS == 0 && !VIEWERS.isEmpty()) {
				VIEWERS.keySet().removeIf(viewer -> viewer.hasDisconnected() || server.getPlayerList().getPlayer(viewer.getUUID()) != viewer);

				if (!online(server).equals(online)) {
					refresh(server);
				}
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> ACCEPTED.remove(listener.getPlayer().getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			VIEWERS.clear();
			ACCEPTED.clear();
		});
	}

	public static boolean mayUse(ServerPlayer player) {
		return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(player.createCommandSourceStack());
	}

	/** Also whoever owns a single player world without cheats, as they can turn those on. Nobody else can. */
	public static boolean mayOpen(ServerPlayer player) {
		return mayUse(player) || player.level().getServer().isSingleplayerOwner(player.nameAndId());
	}

	/** Shows a player their own settings, the first time after a warning. Returns false if their game doesn't know the panel. */
	public static boolean open(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, PanelPayloads.State.TYPE)) {
			return false;
		}

		if (mayUse(player) && ACCEPTED.contains(player.getUUID())) {
			show(player, Optional.of(player.getUUID()), true);
		} else {
			ServerPlayNetworking.send(player, new PanelPayloads.Warning(!mayUse(player)));
		}

		return true;
	}

	/** After a yes to the warning: turns cheats on if they are off, tells everybody, and opens the panel. */
	public static void accept(ServerPlayer player) {
		if (!mayOpen(player)) {
			return;
		}

		MinecraftServer server = player.level().getServer();
		boolean enables = !mayUse(player);

		if (enables) {
			server.getWorldData().setAllowCommands(true);
			server.getPlayerList().getPlayers().forEach(server.getPlayerList()::sendPlayerPermissionLevel);
		}

		if (ACCEPTED.add(player.getUUID()) || enables) {
			server.getPlayerList().broadcastSystemMessage(Component.translatable(enables ? "chat.rex.panel.enabled" : "chat.rex.panel.used", player.getDisplayName())
					.withStyle(ChatFormatting.GOLD), false);
		}

		open(player);
	}

	private static void show(ServerPlayer viewer, Optional<UUID> target, boolean open) {
		MinecraftServer server = viewer.level().getServer();
		// Whoever has left is gone from the panel too
		ServerPlayer player = target.map(server.getPlayerList()::getPlayer).orElse(target.isEmpty() ? null : viewer);
		VIEWERS.put(viewer, Optional.ofNullable(player).map(ServerPlayer::getUUID));
		online = online(server);
		ServerPlayNetworking.send(viewer, new PanelPayloads.State(open, VIEWERS.get(viewer), RexSettings.everyone(server),
				player == null ? Map.of() : RexSettings.personal(player), online));
	}

	private static void refresh(MinecraftServer server) {
		Map.copyOf(VIEWERS).forEach((viewer, target) -> {
			if (mayUse(viewer) && ServerPlayNetworking.canSend(viewer, PanelPayloads.State.TYPE)) {
				show(viewer, target, false);
			}
		});
	}

	private static List<PanelPayloads.Person> online(MinecraftServer server) {
		return server.getPlayerList().getPlayers().stream().map(player -> new PanelPayloads.Person(player.getUUID(), player.getGameProfile().name())).toList();
	}

	public static void change(ServerPlayer admin, PanelPayloads.Change change) {
		Setting setting = Settings.byId(change.setting());

		if (setting != null) {
			apply(admin, setting.personal ? change.target() : Optional.empty(), setting + " to " + change.value().map(value -> Double.toString(setting.clamp(value))).orElse("normal"),
					server -> RexSettings.setForEveryone(server, setting, change.value().orElse(null)),
					player -> RexSettings.setFor(player, setting, change.value().orElse(null)));
		}
	}

	public static void reset(ServerPlayer admin, PanelPayloads.Reset reset) {
		Predicate<Setting> which = setting -> {
			Pickaxe pickaxe = Pickaxe.of(setting);
			return reset.page().isEmpty() || setting.page.id.equals(reset.page()) || pickaxe != null && pickaxe.place().equals(reset.page());
		};
		apply(admin, reset.target(), "all settings" + (reset.page().isEmpty() ? "" : " of " + reset.page()) + " to normal",
				server -> RexSettings.resetForEveryone(server, which), player -> RexSettings.resetFor(player, which));
	}

	private static void apply(ServerPlayer admin, Optional<UUID> target, String what, Consumer<MinecraftServer> forEveryone, Consumer<ServerPlayer> forPlayer) {
		if (!mayUse(admin)) {
			return;
		}

		MinecraftServer server = admin.level().getServer();
		ServerPlayer player = target.map(server.getPlayerList()::getPlayer).orElse(null);

		if (target.isEmpty()) {
			forEveryone.accept(server);
		} else if (player != null) {
			forPlayer.accept(player);
		}

		if (target.isEmpty() || player != null) {
			RexMod.LOGGER.info("{} set {} for {}", admin.getGameProfile().name(), what, player == null ? "everyone" : player.getGameProfile().name());
		}

		refresh(server);
	}

	private static void act(ServerPlayer admin, PanelPayloads.Act act) {
		MinecraftServer server = admin.level().getServer();
		List<ServerPlayer> players = act.target().isEmpty() ? List.copyOf(server.getPlayerList().getPlayers())
				: act.target().map(server.getPlayerList()::getPlayer).map(List::of).orElse(List.of());

		switch (act.action()) {
			case RESET_MINE -> MineCapacity.reset(mineOf(admin));
			case RESTORE_ISLAND -> MineCapacity.restore(mineOf(admin));
			case ORE -> {
				Ore ore = Ores.byId(act.detail());

				if (ore != null) {
					ItemStack stack = new ItemStack(ore.block());
					stack.setCount(stack.getMaxStackSize());
					RexActions.give(admin, stack);
				}
			}
			case CAVE -> {
				String[] detail = act.detail().split("/", 2);
				CaveShape.Size size = Arrays.stream(CaveShape.Size.values()).filter(one -> detail.length > 1 && one.id.equals(detail[1])).findFirst().orElse(null);

				// Only one can open at a time
				if (isPlaying(admin) && !RexActions.cave(admin, Caves.byId(detail[0]), size)) {
					admin.sendOverlayMessage(Component.translatable("commands.rex.cave.no_room"));
				}
			}
			default -> players.stream().filter(AdminPanel::isPlaying).forEach(player -> {
				switch (act.action()) {
					case ABILITY -> RexActions.ability(player, act.detail());
					case CHARGE -> RexActions.charge(player);
					case CHAOTIZE -> RexActions.chaotize(player);
					case PICKAXE -> {
						Ware ware = Ware.byId(act.detail());

						if (ware != null && !(ware instanceof Pickaxe pickaxe && !pickaxe.earnable)) {
							RexActions.give(player, ware.stack());
						}
					}
					case MATERIALS -> {
						Ware ware = Ware.byId(act.detail());

						if (ware != null) {
							Smith.giveMaterials(player, ware);
						}
					}
					case KNOT, UNLOCK, LOCK -> {
						MineWorld world = MineWorld.byId(act.detail());

						if (world != null) {
							access(player, world, act.action());
						}
					}
					default -> {
					}
				}
			});
		}
	}

	private static void access(ServerPlayer player, MineWorld world, String action) {
		switch (action) {
			case UNLOCK -> MineAccess.unlock(player, world);
			case LOCK -> MineAccess.lock(player, world);
			default -> Arrays.stream(Worldknot.values()).filter(knot -> knot.world == world).forEach(knot -> RexActions.give(player, new ItemStack(Loom.item(knot))));
		}
	}

	/** The world that they are in, or the first one. */
	private static MineWorld mineOf(ServerPlayer admin) {
		MineWorld here = MineWorld.of(admin.level());
		return here == null ? MineWorld.values()[0] : here;
	}

	private static boolean isPlaying(@Nullable ServerPlayer player) {
		return player != null && player.isAlive() && !player.isSpectator();
	}
}
