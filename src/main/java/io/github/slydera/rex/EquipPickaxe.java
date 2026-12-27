package io.github.slydera.rex;

import io.github.slydera.rex.settings.Pickaxe;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

/**
 * Sent when the player presses the button of the pickaxes menu that gives them a pickaxe.
 *
 * @param id of the pickaxe
 */
public record EquipPickaxe(String id) implements CustomPacketPayload {
	public static final Type<EquipPickaxe> TYPE = new Type<>(RexMod.id("equip_pickaxe"));
	private static final int LONGEST_ID = 64;
	private static final StreamCodec<RegistryFriendlyByteBuf, EquipPickaxe> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(LONGEST_ID), EquipPickaxe::id, EquipPickaxe::new);

	/** Whether a player can equip a pickaxe right now, or why not. */
	public enum Answer {
		YES("yes"),
		/** Nobody gets a second one. */
		CARRIED("carried"),
		/** They have never had it. */
		LOCKED("locked"),
		/** Nobody can unlock it yet. */
		NEEDS_CHEATS("needs_cheats"),
		NO_ROOM("no_room");

		public final String id;

		Answer(String id) {
			this.id = id;
		}
	}

	@Override
	public Type<EquipPickaxe> type() {
		return TYPE;
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> equip(context.player(), payload.id()));
	}

	/** Also works in a player's own game. */
	public static Answer ask(Player player, Pickaxe pickaxe) {
		if (OwnedPickaxes.carries(player, pickaxe)) {
			return Answer.CARRIED;
		} else if (pickaxe.unlockable && !OwnedPickaxes.has(player, pickaxe)) {
			return Answer.LOCKED;
		} else if (!pickaxe.unlockable && !player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
			return Answer.NEEDS_CHEATS;
		}

		return player.getInventory().getFreeSlot() == Inventory.NOT_FOUND_INDEX ? Answer.NO_ROOM : Answer.YES;
	}

	/** Puts the pickaxe into the player's hand, if they may have it, for them alone. What was there moves over when the hotbar is full. */
	public static void equip(ServerPlayer player, String id) {
		Pickaxe pickaxe = Pickaxe.byId(id);

		if (pickaxe == null || !player.isAlive() || ask(player, pickaxe) != Answer.YES) {
			return;
		}

		player.getInventory().addAndPickItem(PickaxeBond.equipped(player, pickaxe));
		player.connection.send(new ClientboundSetHeldSlotPacket(player.getInventory().getSelectedSlot()));
		player.inventoryMenu.broadcastChanges();
		OwnedPickaxes.check(player);
	}
}
