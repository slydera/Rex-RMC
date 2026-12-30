package io.github.slydera.rex.gear;

import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.WareBond;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Sent when the player presses the button of the gear shop's menu that puts their gear on or takes it off.
 *
 * @param id of the gear
 * @param on whether to put it on
 */
public record WearGear(String id, boolean on) implements CustomPacketPayload {
	public static final Type<WearGear> TYPE = new Type<>(RexMod.id("wear_gear"));
	private static final int LONGEST_ID = 64;
	private static final StreamCodec<RegistryFriendlyByteBuf, WearGear> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(LONGEST_ID), WearGear::id,
			ByteBufCodecs.BOOL, WearGear::on,
			WearGear::new);

	@Override
	public Type<WearGear> type() {
		return TYPE;
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> {
			Gear gear = Gear.byId(payload.id());

			if (gear == null) {
				return;
			} else if (payload.on()) {
				wear(context.player(), gear);
			} else {
				takeOff(context.player(), gear);
			}
		});
	}

	/** Also works in a player's own game. */
	public static boolean isWorn(Player player, Gear gear) {
		return WornGear.of(player) == gear;
	}

	/** Whether there is room for what they wear now, if it is something else. Also works in a player's own game. */
	public static boolean canWear(Player player, Gear gear) {
		return isWorn(player, gear) || GearSlot.worn(player).isEmpty() || find(player, gear) != Inventory.NOT_FOUND_INDEX || player.getInventory().getFreeSlot() != Inventory.NOT_FOUND_INDEX;
	}

	/** Puts it on, if it is theirs: the one that they carry, or else a new one, for them alone. */
	public static void wear(ServerPlayer player, Gear gear) {
		if (!player.isAlive() || player.isSpectator() || !OwnedWares.has(player, gear) || isWorn(player, gear) || !canWear(player, gear)) {
			return;
		}

		int carried = find(player, gear);
		ItemStack before = GearSlot.worn(player);
		ItemStack stack = carried == Inventory.NOT_FOUND_INDEX ? WareBond.equipped(player, gear) : player.getInventory().removeItemNoUpdate(carried);
		GearSlot.wear(player, stack);

		if (!before.isEmpty()) {
			player.getInventory().add(before);
		}

		player.inventoryMenu.broadcastChanges();
		WornGear.playEquip(player.level(), player);
	}

	/** Into the inventory. If that is full, it is put away, and they can have it back whenever they like. */
	public static void takeOff(ServerPlayer player, Gear gear) {
		if (!player.isAlive() || !isWorn(player, gear)) {
			return;
		}

		ItemStack stack = GearSlot.worn(player);
		GearSlot.wear(player, ItemStack.EMPTY);
		player.getInventory().add(stack);
		player.inventoryMenu.broadcastChanges();
	}

	private static int find(Player player, Gear gear) {
		Inventory inventory = player.getInventory();

		for (int i = 0; i < inventory.getContainerSize(); i++) {
			if (inventory.getItem(i).is(gear.item()) && WareBond.works(player, inventory.getItem(i))) {
				return i;
			}
		}

		return Inventory.NOT_FOUND_INDEX;
	}
}
