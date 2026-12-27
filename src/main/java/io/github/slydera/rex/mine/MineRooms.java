package io.github.slydera.rex.mine;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Takes players from the Teleportation Board into the rock of a layer, and clears a small room for them there. */
public final class MineRooms {
	/** What is normal: the admin panel can change it. */
	public static final int SIZE = 3;

	/** Where a player was when the mine was made new. */
	private record Place(String world, BlockPos pos) {
		private static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.STRING.fieldOf("world").forGetter(Place::world), BlockPos.CODEC.fieldOf("pos").forGetter(Place::pos)).apply(i, Place::new));
	}

	private static final AttachmentType<Place> BEFORE_RESET = AttachmentRegistry.create(
			RexMod.id("before_reset"), builder -> builder.persistent(Place.CODEC).copyOnDeath());
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_ON_PLACE;
	/** The rooms are this far from the middle of the island, and further out if there is no solid rock left. */
	private static final double NEAREST = 8.0;
	private static final double FURTHEST = 56.0;
	private static final double FURTHER = 6.0;
	private static final int TRIES = 48;
	/** A little further than {@link TeleportBoard#REACH}, as players go on walking until the server hears of it. */
	private static final double REACH = TeleportBoard.REACH + 6.0;
	private static final int COOLDOWN = 10;
	/** The game time at which each player last pressed a button. */
	private static final Map<ServerPlayer, Long> PRESSED = new WeakHashMap<>();
	/** Whose place is known already, while a mine is being made new. */
	private static final Map<MineWorld, Set<UUID>> REMEMBERED = new EnumMap<>(MineWorld.class);

	private MineRooms() {
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(MinePayloads.PressBoard.TYPE, MinePayloads.PressBoard.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(MinePayloads.PressBoard.TYPE, (payload, context) -> press(context.player(), payload.board(), payload.target()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> REMEMBERED.clear());
	}

	/** Remembers where the player is, before a reset takes them out of the mine. Only once, as they can fall in again while it is being made new. */
	static void remember(ServerPlayer player, MineWorld world) {
		if (REMEMBERED.computeIfAbsent(world, any -> new HashSet<>()).add(player.getUUID())) {
			player.setAttached(BEFORE_RESET, new Place(world.id, player.blockPosition()));
		}
	}

	/** The reset is over, and the next one can remember new places. */
	static void onceReset(MineWorld world) {
		REMEMBERED.remove(world);
	}

	public static boolean canGoBack(ServerPlayer player, MineWorld world) {
		Place place = player.getAttached(BEFORE_RESET);
		return place != null && place.world().equals(world.id);
	}

	/** Returns whether the player was taken into the mine. Trusts nothing that the player's game says. */
	public static boolean press(ServerPlayer player, BlockPos board, int target) {
		ServerLevel level = player.level();
		MineWorld world = MineWorld.of(level);

		if (world == null || target < TeleportBoard.BACK || target >= world.layers() || player.isSpectator() || !MineTravel.canTravel(player)
				|| player.getEyePosition().distanceToSqr(Vec3.atCenterOf(board)) > REACH * REACH || !level.getBlockState(board).is(MineBlocks.TELEPORT_BOARD)) {
			return false;
		}

		Long pressed = PRESSED.get(player);

		if (pressed != null && Math.abs(level.getGameTime() - pressed) < COOLDOWN) {
			return false;
		}

		PRESSED.put(player, level.getGameTime());

		if (MineCapacity.isResetting(level)) {
			player.sendOverlayMessage(Component.translatable("message.rex.board.resetting"));
			return false;
		}

		if (target != TeleportBoard.BACK) {
			toLayer(player, world, target);
			return true;
		}

		if (!canGoBack(player, world)) {
			player.sendOverlayMessage(Component.translatable("message.rex.board.nowhere"));
			return false;
		}

		arrive(player, world, player.getAttached(BEFORE_RESET).pos(), Component.translatable("gui.rex.board.returned"));
		return true;
	}

	/** Takes the player to some place in this layer where nobody has dug yet. */
	public static void toLayer(ServerPlayer player, MineWorld world, int layer) {
		int reach = reach(player);
		arrive(player, world, find(player.level(), world.blueprint(), layer, reach, player.getRandom()), null);
	}

	/** From the middle of the room to its walls. */
	private static int reach(ServerPlayer player) {
		return RexSettings.of(player).whole(Settings.ROOM) / 2;
	}

	/** The middle of the floor of a new room, as close to the middle of the layer as there is solid rock. */
	private static BlockPos find(ServerLevel level, WorldBlueprint blueprint, int layer, int reach, RandomSource random) {
		int middle = blueprint.layerTop() - layer * blueprint.layerHeight() - blueprint.layerHeight() / 2 - reach;
		BlockPos pos = new BlockPos(0, middle, 0);

		for (int i = 0; i < TRIES; i++) {
			double angle = random.nextDouble() * Mth.TWO_PI;
			double distance = Mth.lerp(random.nextDouble(), NEAREST, FURTHEST) + i * FURTHER;
			int up = random.nextInt(blueprint.layerHeight() / 4 + 1) - blueprint.layerHeight() / 8;
			pos = BlockPos.containing(Math.cos(angle) * distance, middle + up, Math.sin(angle) * distance);

			if (isSolid(level, blueprint, pos, reach)) {
				break;
			}
		}

		return pos;
	}

	/** Whether there is nothing but untouched rock where the room and its walls would be. */
	private static boolean isSolid(ServerLevel level, WorldBlueprint blueprint, BlockPos feet, int reach) {
		int around = reach + 1;

		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-around, -1, -around), feet.offset(around, reach * 2 + 1, around))) {
			BlockState state = EndlessRock.blockAt(level.getChunkAt(pos), pos);

			if (!EndlessRock.isUnmade(state) && blueprint.layerOf(state) < 0) {
				return false;
			}
		}

		return true;
	}

	private static void arrive(ServerPlayer player, MineWorld world, BlockPos feet, @Nullable Component title) {
		ServerLevel level = player.level();
		WorldBlueprint blueprint = world.blueprint();
		clear(level, blueprint, feet, reach(player));
		MineTravel.travel(player, new TeleportTransition(level, Vec3.atBottomCenterOf(feet), Vec3.ZERO, player.getYRot(), 0.0F, TeleportTransition.DO_NOTHING));

		int layer = blueprint.layer(feet.getY());
		Component name = Component.translatable("gui.rex.board.layer", world.layerName(layer));
		Component depth = Component.translatable("gui.rex.board.depth", blueprint.layerTop() - feet.getY());
		MineTravel.title(player, title == null ? name : title, title == null ? depth : name, world.layerColor(layer));
		RexSounds.play(player, Settings.SOUND_BOARD, SoundEvents.PLAYER_TELEPORT, 0.6F, 1.2F);
	}

	/**
	 * Makes the room and a floor below it, and rock around it. Only rock goes, so that whatever players have put there is still
	 * there when they come back. What comes to light isn't rolled for ores, or players could go on teleporting instead of mining.
	 */
	private static void clear(ServerLevel level, WorldBlueprint blueprint, BlockPos feet, int reach) {
		int around = reach + 1;
		EndlessRock.surround(level, blueprint, feet, feet.offset(-around, -1, -around), feet.offset(around, reach * 2 + 1, around));

		for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-reach, -1, -reach), feet.offset(reach, reach * 2, reach))) {
			if (!blueprint.inMine(pos)) {
				continue;
			}

			if (pos.getY() < feet.getY()) {
				if (EndlessRock.isOpen(level, pos)) {
					level.setBlock(pos, blueprint.layerRock(blueprint.layer(pos.getY())), QUIETLY);
				}
			} else if (blueprint.layerOf(level.getBlockState(pos)) >= 0) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
			}
		}

		// The player needs some room whatever there is
		for (BlockPos pos : BlockPos.betweenClosed(feet, feet.above())) {
			if (blueprint.inMine(pos) && !(level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty())) {
				level.destroyBlock(pos, true);
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
			}
		}
	}
}
