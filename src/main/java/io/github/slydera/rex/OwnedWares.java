package io.github.slydera.rex;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.gear.GearSlot;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.Ware;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Which pickaxes and gear each player has ever had, for the menus. They stay owned when they are lost or put away. */
public final class OwnedWares {
	private static final int CHECK_TICKS = 10;
	private static final int LONGEST_ID = 64;

	/** The ids. Ones that this version doesn't know are kept. The player's own game is told, and nobody else's. */
	private static final AttachmentType<List<String>> TYPE = AttachmentRegistry.create(RexMod.id("owned_pickaxes"), builder -> builder
			.persistent(Codec.STRING.listOf())
			.copyOnDeath()
			.syncWith(ByteBufCodecs.stringUtf8(LONGEST_ID).apply(ByteBufCodecs.list()).cast(), AttachmentSyncPredicate.targetOnly()));

	private OwnedWares() {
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

	/** Whether it is unlocked in its menu, so that they can take it out of there. Also works in a player's own game. */
	public static boolean has(Player player, Ware ware) {
		return player.getAttachedOrElse(TYPE, List.of()).contains(ware.id());
	}

	/** Whether the player has one with them right now that they can use. Somebody else's doesn't count. */
	public static boolean carries(Player player, Ware ware) {
		Predicate<ItemStack> isIt = stack -> stack.is(ware.item()) && WareBond.works(player, stack);
		return player.getInventory().contains(isIt) || isIt.test(GearSlot.worn(player));
	}

	/** Adds what is in the inventory. */
	static void check(ServerPlayer player) {
		for (Ware ware : Ware.all()) {
			if (!has(player, ware) && carries(player, ware)) {
				add(player, ware);
			}
		}
	}

	/** Makes it theirs for good, without putting it in their inventory. */
	public static void add(ServerPlayer player, Ware ware) {
		Set<String> owned = new HashSet<>(player.getAttachedOrElse(TYPE, List.of()));

		if (owned.add(ware.id())) {
			player.setAttached(TYPE, owned.stream().sorted().toList());
			Smith.unpin(player, ware);
		}
	}
}
