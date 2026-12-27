package io.github.slydera.rex;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.Smith;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Which pickaxes each player has ever had, for the pickaxes menu. A pickaxe stays owned when it is lost or put away. */
public final class OwnedPickaxes {
	private static final int CHECK_TICKS = 10;
	private static final int LONGEST_ID = 64;

	/** The ids. Ones that this version doesn't know are kept. The player's own game is told, and nobody else's. */
	private static final AttachmentType<List<String>> TYPE = AttachmentRegistry.create(RexMod.id("owned_pickaxes"), builder -> builder
			.persistent(Codec.STRING.listOf())
			.copyOnDeath()
			.syncWith(ByteBufCodecs.stringUtf8(LONGEST_ID).apply(ByteBufCodecs.list()).cast(), AttachmentSyncPredicate.targetOnly()));

	private OwnedPickaxes() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.tickCount % CHECK_TICKS == 0) {
					check(player);
				}
			}
		});
	}

	/** Also works in a player's own game. */
	public static boolean has(Player player, Pickaxe pickaxe) {
		return player.getAttachedOrElse(TYPE, List.of()).contains(pickaxe.id);
	}

	/** Whether they can take it out of the pickaxes menu. One that can't be unlocked yet stays locked, even for those who had it. */
	public static boolean isUnlocked(Player player, Pickaxe pickaxe) {
		return pickaxe.unlockable && has(player, pickaxe);
	}

	/** Whether the player has one with them right now that they can use. Somebody else's doesn't count. */
	public static boolean carries(Player player, Pickaxe pickaxe) {
		return player.getInventory().contains(stack -> stack.is(pickaxe.item()) && PickaxeBond.works(player, stack));
	}

	/** Adds what is in the inventory. */
	static void check(ServerPlayer player) {
		for (Pickaxe pickaxe : Pickaxe.values()) {
			if (!has(player, pickaxe) && carries(player, pickaxe)) {
				add(player, pickaxe);
			}
		}
	}

	/** Makes the pickaxe theirs for good, without putting it in their inventory. */
	public static void add(ServerPlayer player, Pickaxe pickaxe) {
		Set<String> owned = new HashSet<>(player.getAttachedOrElse(TYPE, List.of()));

		if (owned.add(pickaxe.id)) {
			player.setAttached(TYPE, owned.stream().sorted().toList());
			Smith.unpin(player, pickaxe);
		}
	}
}
