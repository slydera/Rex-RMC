package io.github.slydera.rex.mine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** Takes players to the mine worlds and back to where they came from. Everybody shares the same worlds. */
public final class MineTravel {
	/** Where a player was before they went to a mine world. */
	private record Origin(ResourceKey<Level> level, Vec3 pos, float yaw, float pitch) {
		private static final Codec<Origin> CODEC = RecordCodecBuilder.create(i -> i.group(
				ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(Origin::level),
				Vec3.CODEC.fieldOf("pos").forGetter(Origin::pos),
				Codec.FLOAT.fieldOf("yaw").forGetter(Origin::yaw),
				Codec.FLOAT.fieldOf("pitch").forGetter(Origin::pitch)
		).apply(i, Origin::new));
	}

	private static final AttachmentType<Origin> ORIGIN = AttachmentRegistry.create(
			RexMod.id("mine_origin"), builder -> builder.persistent(Origin.CODEC).copyOnDeath());
	/** The blueprint of the world that the player last arrived in. If it has changed, they may be inside a wall now. */
	private static final AttachmentType<String> BLUEPRINT = AttachmentRegistry.create(
			RexMod.id("mine_blueprint"), builder -> builder.persistent(Codec.STRING).copyOnDeath());

	/** Below every island. */
	private static final int VOID_DEPTH = 6;
	/** Whoever falls off an island doesn't have to wait until they are past all of it. */
	private static final double LONGEST_FALL = 600.0;
	private static final int MAX_NAMES = 12;
	private static final Style TITLE_FONT = Style.EMPTY.withFont(new FontDescription.Resource(RexMod.id("backpack")));
	private static final int RESET_COLOR = 0xB79BFF;
	/** Players who still see the loading screen and get their welcome after it. */
	private static final Map<UUID, MineWorld> ARRIVING = new HashMap<>();
	/** Players on their first way through a gate, who don't know yet how to get back. */
	private static final Set<UUID> NEW = new HashSet<>();

	private MineTravel() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(MinePayloads.Worlds.TYPE, MinePayloads.Worlds.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.Refresh.TYPE, MinePayloads.Refresh.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.Join.TYPE, MinePayloads.Join.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.Leave.TYPE, MinePayloads.Leave.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.Surface.TYPE, MinePayloads.Surface.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.Refresh.TYPE, (payload, context) -> sendWorlds(context.player(), false));
		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.Join.TYPE, (payload, context) -> {
			MineWorld world = MineWorld.byId(payload.world());

			if (world != null) {
				join(context.player(), world);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.Leave.TYPE, (payload, context) -> leave(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.Surface.TYPE, (payload, context) -> toSpawn(context.player()));

		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> checkPlace(listener.getPlayer()));
		ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> {
			ARRIVING.remove(listener.getPlayer().getUUID());
			NEW.remove(listener.getPlayer().getUUID());
		});
		ServerTickEvents.END_SERVER_TICK.register(MineTravel::tick);
	}

	/** Shows the world selector. Returns false if the player's game doesn't have it. */
	static boolean openSelector(ServerPlayer player) {
		return sendWorlds(player, true);
	}

	/** Takes the player to the world's spawn, also if they are in that world already. Returns false if they can't travel now or haven't opened that world. */
	public static boolean join(ServerPlayer player, MineWorld world) {
		return (MineWorld.of(player.level()) == world || MineAccess.mayEnter(player, world))
				&& travelTo(player, world, player.position(), player.getYRot(), player.getXRot());
	}

	/**
	 * Takes a player through a gate, which opens the world for them.
	 *
	 * @param back where they come out again when they leave the world
	 */
	public static boolean enter(ServerPlayer player, MineWorld world, Vec3 back, float backYaw) {
		if (!travelTo(player, world, back, backYaw, 0.0F)) {
			return false;
		}

		if (MineAccess.unlock(player, world)) {
			NEW.add(player.getUUID());
		}

		return true;
	}

	private static boolean travelTo(ServerPlayer player, MineWorld world, Vec3 back, float backYaw, float backPitch) {
		ServerLevel level = player.level().getServer().getLevel(world.level);

		if (level == null || !canTravel(player)) {
			return false;
		}

		if (MineWorld.of(player.level()) == null) {
			player.setAttached(ORIGIN, new Origin(player.level().dimension(), back, backYaw, backPitch));
		}

		toSpawn(player, level, world);
		ARRIVING.put(player.getUUID(), world);
		return true;
	}

	/** Takes the player back to where they were before, or to the world spawn if that isn't known. */
	public static boolean leave(ServerPlayer player) {
		if (MineWorld.of(player.level()) == null || !canTravel(player)) {
			return false;
		}

		Origin origin = player.getAttached(ORIGIN);
		ServerLevel level = origin == null ? null : player.level().getServer().getLevel(origin.level());
		travel(player, level == null
				? TeleportTransition.createDefault(player, TeleportTransition.DO_NOTHING)
				: new TeleportTransition(level, origin.pos(), Vec3.ZERO, origin.yaw(), origin.pitch(), TeleportTransition.DO_NOTHING));
		player.removeAttached(ORIGIN);
		// They may come out next to a gate
		player.setPortalCooldown();
		ARRIVING.remove(player.getUUID());
		return true;
	}

	static boolean canTravel(ServerPlayer player) {
		return player.isAlive() && !player.isRemoved() && !player.hasDisconnected() && !player.isChangingDimension();
	}

	/** Takes a player who is in a mine world to its spawn. Does nothing in other worlds. */
	public static void toSpawn(ServerPlayer player) {
		MineWorld world = MineWorld.of(player.level());

		if (world != null && canTravel(player)) {
			toSpawn(player, player.level(), world);
		}
	}

	private static void toSpawn(ServerPlayer player, ServerLevel level, MineWorld world) {
		player.setAttached(BLUEPRINT, world.blueprint().id());
		MineCapacity.repairArrival(level, world);
		travel(player, new TeleportTransition(level, world.spawn, Vec3.ZERO, world.spawnYaw, world.spawnPitch, TeleportTransition.DO_NOTHING));
	}

	static void travel(ServerPlayer player, TeleportTransition transition) {
		if (player.isSleeping()) {
			player.stopSleepInBed(true, true);
		}

		// So that nobody keeps a loom or a chest open from another world
		player.closeContainer();
		player.ejectPassengers();
		player.stopRiding();
		player.teleport(transition);
		player.setDeltaMovement(Vec3.ZERO);
		player.resetFallDistance();
	}

	/** For players who log in to a mine world: the island may have changed around them. */
	private static void checkPlace(ServerPlayer player) {
		MineWorld world = MineWorld.of(player.level());

		if (world != null && !player.isSpectator()
				&& (!world.blueprint().id().equals(player.getAttached(BLUEPRINT)) || !player.level().noBlockCollision(player, player.getBoundingBox()))) {
			toSpawn(player, player.level(), world);
		}
	}

	private static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			MineWorld world = MineWorld.of(player.level());

			if (world == null) {
				continue;
			}

			boolean isLost = player.getY() < world.blueprint().minY() + VOID_DEPTH || player.fallDistance > LONGEST_FALL && EndlessRock.isOutside(player.level(), player);

			if (isLost && canTravel(player) && !player.isSpectator() && !player.getAbilities().flying) {
				toSpawn(player, player.level(), world);
			}

			if (player.connection.hasClientLoaded()) {
				boolean first = celebrate(player, world);

				if (ARRIVING.remove(player.getUUID(), world)) {
					welcome(player, world, first);
				}
			}
		}
	}

	/**
	 * Gives the player the challenge {@code rex:worlds/<id>} on their first visit, with the sound of a challenge. Not before
	 * their loading screen is gone, as the game stops all sounds when it changes the level. Returns false if they had it already.
	 */
	private static boolean celebrate(ServerPlayer player, MineWorld world) {
		AdvancementHolder advancement = player.level().getServer().getAdvancements().get(RexMod.id("worlds/" + world.id));
		return advancement != null && player.getAdvancements().award(advancement, "done");
	}

	/** @param first whether they hear the sound of the challenge, which would drown the chime */
	private static void welcome(ServerPlayer player, MineWorld world, boolean first) {
		title(player, Component.translatable("title.rex.mine.world", world.number), world.displayName(), world.rgb);

		if (!first) {
			RexSounds.play(player, Settings.SOUND_WELCOME, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.8F);
		}

		if (NEW.remove(player.getUUID())) {
			player.sendOverlayMessage(Component.translatable("message.rex.mine.opened"));
		}
	}

	/** @param island whether it is the whole world that is put back, and not only the mine */
	static void announceReset(ServerPlayer player, boolean island) {
		String key = island ? "title.rex.mine.restore" : "title.rex.mine.reset";
		title(player, Component.translatable(key), Component.translatable(key + ".subtitle"), RESET_COLOR);
		RexSounds.play(player, Settings.RESET_BEEP, SoundEvents.NOTE_BLOCK_BIT.value(), 1.0F, 1.5F);
	}

	static void title(ServerPlayer player, Component title, Component subtitle, int subtitleColor) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
		player.connection.send(new ClientboundSetSubtitleTextPacket(Component.empty().withStyle(TITLE_FONT.withColor(subtitleColor)).append(subtitle)));
		player.connection.send(new ClientboundSetTitleTextPacket(title.copy().withStyle(TITLE_FONT)));
	}

	private static boolean sendWorlds(ServerPlayer player, boolean open) {
		if (!ServerPlayNetworking.canSend(player, MinePayloads.Worlds.TYPE)) {
			return false;
		}

		List<MinePayloads.WorldInfo> worlds = new ArrayList<>();

		for (MineWorld world : MineWorld.values()) {
			ServerLevel level = player.level().getServer().getLevel(world.level);

			if (level != null) {
				List<String> names = level.players().stream().limit(MAX_NAMES).map(other -> other.getGameProfile().name()).toList();
				worlds.add(new MinePayloads.WorldInfo(world.id, !MineAccess.mayEnter(player, world), level.players().size(), names));
			}
		}

		MineWorld current = MineWorld.of(player.level());
		ServerPlayNetworking.send(player, new MinePayloads.Worlds(open, current == null ? "" : current.id, worlds));
		return true;
	}
}
