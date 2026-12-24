package io.github.slydera.rex.mine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
	private static final int MAX_NAMES = 12;
	private static final Style TITLE_FONT = Style.EMPTY.withFont(new FontDescription.Resource(RexMod.id("backpack")));
	private static final int RESET_COLOR = 0xB79BFF;
	/** Players who still see the loading screen and get their welcome after it. */
	private static final Map<UUID, MineWorld> ARRIVING = new HashMap<>();

	private MineTravel() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(MinePayloads.Worlds.TYPE, MinePayloads.Worlds.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.Refresh.TYPE, MinePayloads.Refresh.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.Join.TYPE, MinePayloads.Join.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.Leave.TYPE, MinePayloads.Leave.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.Refresh.TYPE, (payload, context) -> sendWorlds(context.player(), false));
		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.Join.TYPE, (payload, context) -> {
			MineWorld world = MineWorld.byId(payload.world());

			if (world != null) {
				join(context.player(), world);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.Leave.TYPE, (payload, context) -> leave(context.player()));

		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> checkPlace(listener.getPlayer()));
		ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> ARRIVING.remove(listener.getPlayer().getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(MineTravel::tick);
	}

	/** Shows the world selector. Returns false if the player's game doesn't have it. */
	static boolean openSelector(ServerPlayer player) {
		return sendWorlds(player, true);
	}

	/** Takes the player to the world's spawn, also if they are in that world already. */
	public static boolean join(ServerPlayer player, MineWorld world) {
		ServerLevel level = player.level().getServer().getLevel(world.level);

		if (level == null || !canTravel(player)) {
			return false;
		}

		if (MineWorld.of(player.level()) == null) {
			player.setAttached(ORIGIN, new Origin(player.level().dimension(), player.position(), player.getYRot(), player.getXRot()));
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
		ARRIVING.remove(player.getUUID());
		return true;
	}

	private static boolean canTravel(ServerPlayer player) {
		return player.isAlive() && !player.isRemoved() && !player.hasDisconnected() && !player.isChangingDimension();
	}

	/** Takes a player who is in a mine world to its spawn. */
	static void toSpawn(ServerPlayer player) {
		MineWorld world = MineWorld.of(player.level());

		if (world != null && canTravel(player)) {
			toSpawn(player, player.level(), world);
		}
	}

	private static void toSpawn(ServerPlayer player, ServerLevel level, MineWorld world) {
		player.setAttached(BLUEPRINT, world.blueprint().id());
		travel(player, new TeleportTransition(level, world.spawn, Vec3.ZERO, world.spawnYaw, world.spawnPitch, TeleportTransition.DO_NOTHING));
	}

	private static void travel(ServerPlayer player, TeleportTransition transition) {
		if (player.isSleeping()) {
			player.stopSleepInBed(true, true);
		}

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

			if (player.getY() < world.blueprint().minY() + VOID_DEPTH && canTravel(player) && !player.isSpectator() && !player.getAbilities().flying) {
				toSpawn(player, player.level(), world);
			}

			if (player.connection.hasClientLoaded() && ARRIVING.remove(player.getUUID(), world)) {
				welcome(player, world);
			}
		}
	}

	private static void welcome(ServerPlayer player, MineWorld world) {
		title(player, Component.translatable("title.rex.mine.world", world.number), world.displayName(), world.rgb, SoundEvents.AMETHYST_BLOCK_CHIME);
	}

	static void announceReset(ServerPlayer player) {
		title(player, Component.translatable("title.rex.mine.reset"), Component.translatable("title.rex.mine.reset.subtitle"), RESET_COLOR, SoundEvents.BEACON_POWER_SELECT);
	}

	private static void title(ServerPlayer player, Component title, Component subtitle, int subtitleColor, SoundEvent sound) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
		player.connection.send(new ClientboundSetSubtitleTextPacket(Component.empty().withStyle(TITLE_FONT.withColor(subtitleColor)).append(subtitle)));
		player.connection.send(new ClientboundSetTitleTextPacket(title.copy().withStyle(TITLE_FONT)));
		player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS,
				player.getX(), player.getY(), player.getZ(), 1.0F, 0.8F, player.getRandom().nextLong()));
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
				worlds.add(new MinePayloads.WorldInfo(world.id, level.players().size(), names));
			}
		}

		MineWorld current = MineWorld.of(player.level());
		ServerPlayNetworking.send(player, new MinePayloads.Worlds(open, current == null ? "" : current.id, worlds));
		return true;
	}
}
