package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.settings.Pickaxe;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Ties a pickaxe from the pickaxes menu to the player who equipped it. For anybody else it is as good as an empty hand. Each
 * player has only one of each: when they equip it again, the one from before is gone, wherever it is.
 *
 * @param owner  who equipped it
 * @param name   of that player at the time
 * @param number how many of this pickaxe they had equipped by then. Only the last one is any good
 * @param sealed whether somebody else has it, or had it last
 */
public record PickaxeBond(UUID owner, String name, int number, boolean sealed) {
	private static final int LONGEST_NAME = 64;
	private static final Codec<PickaxeBond> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("owner").forGetter(PickaxeBond::owner),
			Codec.STRING.fieldOf("name").forGetter(PickaxeBond::name),
			Codec.INT.fieldOf("number").forGetter(PickaxeBond::number),
			Codec.BOOL.optionalFieldOf("sealed", false).forGetter(PickaxeBond::sealed)
	).apply(instance, PickaxeBond::new));
	private static final StreamCodec<RegistryFriendlyByteBuf, PickaxeBond> STREAM_CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, PickaxeBond::owner,
			ByteBufCodecs.stringUtf8(LONGEST_NAME), PickaxeBond::name,
			ByteBufCodecs.VAR_INT, PickaxeBond::number,
			ByteBufCodecs.BOOL, PickaxeBond::sealed,
			PickaxeBond::new);

	/** Pickaxes without it, such as crafted ones, are for everybody. */
	public static final DataComponentType<PickaxeBond> TYPE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, RexMod.id("bond"),
			DataComponentType.<PickaxeBond>builder().persistent(CODEC).networkSynchronized(STREAM_CODEC).build());

	/** How many of each pickaxe each player has equipped so far. */
	private static final class Numbers extends SavedData {
		private static final SavedDataType<Numbers> TYPE = new SavedDataType<>(RexMod.id("equipped_pickaxes"), Numbers::new,
				Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("numbers").codec().xmap(Numbers::new, numbers -> numbers.numbers), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

		private final Map<String, Integer> numbers;

		private Numbers() {
			this(Map.of());
		}

		private Numbers(Map<String, Integer> numbers) {
			this.numbers = new TreeMap<>(numbers);
		}

		private static Numbers of(MinecraftServer server) {
			return server.overworld().getDataStorage().computeIfAbsent(TYPE);
		}

		private static String key(Pickaxe pickaxe, UUID owner) {
			return owner + "/" + pickaxe.id;
		}

		private int last(Pickaxe pickaxe, UUID owner) {
			return this.numbers.getOrDefault(key(pickaxe, owner), 0);
		}

		private int next(Pickaxe pickaxe, UUID owner) {
			this.setDirty();
			return this.numbers.merge(key(pickaxe, owner), 1, Integer::sum);
		}
	}

	/** What has just been loaded or dropped, to look at once the tick is over. */
	private static final List<Entity> ARRIVED = new ArrayList<>();

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!(entity instanceof Player)) {
				ARRIVED.add(entity);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			List<Entity> arrived = List.copyOf(ARRIVED);
			ARRIVED.clear();
			arrived.forEach(entity -> removeFrom(server, entity));

			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				removeFromMenu(server, player);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ARRIVED.clear());
	}

	/** A new one for this player. The ones from before are gone, or go as soon as somebody comes across them. */
	static ItemStack equipped(ServerPlayer player, Pickaxe pickaxe) {
		MinecraftServer server = player.level().getServer();
		ItemStack stack = pickaxe.stack();
		stack.set(TYPE, new PickaxeBond(player.getUUID(), player.getScoreboardName(), Numbers.of(server).next(pickaxe, player.getUUID()), false));

		for (ServerLevel level : server.getAllLevels()) {
			List<Entity> entities = new ArrayList<>();
			level.getAllEntities().forEach(entities::add);
			entities.forEach(entity -> removeFrom(server, entity));
		}

		return stack;
	}

	/** Whether this is one of the mod's pickaxes, and one that the player can use. Also works in a player's own game. */
	public static boolean works(Player player, ItemStack stack) {
		Pickaxe pickaxe = Pickaxe.of(stack);

		if (pickaxe == null) {
			return false;
		}

		PickaxeBond bond = stack.get(TYPE);
		return bond == null || bond.owner.equals(player.getUUID()) && !(player instanceof ServerPlayer serverPlayer && isOld(serverPlayer.level().getServer(), stack));
	}

	/** Whether it is in the wrong hands. */
	static boolean isSealed(ItemStack stack) {
		PickaxeBond bond = stack.get(TYPE);
		return bond != null && bond.sealed;
	}

	/** Whether its owner has equipped another one since. */
	private static boolean isOld(MinecraftServer server, ItemStack stack) {
		PickaxeBond bond = stack.get(TYPE);
		Pickaxe pickaxe = bond == null ? null : Pickaxe.of(stack);
		return pickaxe != null && bond.number != Numbers.of(server).last(pickaxe, bond.owner);
	}

	/** Every tick, for a pickaxe in an inventory. */
	static void tick(ItemStack stack, ServerLevel level, Entity holder) {
		PickaxeBond bond = stack.get(TYPE);

		if (bond == null || !(holder instanceof Player)) {
			return;
		}

		if (isOld(level.getServer(), stack)) {
			stack.setCount(0);
			return;
		}

		boolean sealed = !bond.owner.equals(holder.getUUID());

		if (sealed != bond.sealed) {
			stack.set(TYPE, new PickaxeBond(bond.owner, bond.name, bond.number, sealed));
			// The longer reach comes with the item, whoever holds it
			ItemAttributeModifiers usual = stack.getItem().components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
			stack.set(DataComponents.ATTRIBUTE_MODIFIERS, sealed ? ItemAttributeModifiers.EMPTY : usual);
		}
	}

	/** On the ground, in a frame, or worn or held by something. Players' inventories take care of themselves. */
	private static void removeFrom(MinecraftServer server, Entity entity) {
		if (entity instanceof ItemEntity item) {
			if (isOld(server, item.getItem())) {
				item.discard();
			}
		} else if (entity instanceof ItemFrame frame) {
			if (isOld(server, frame.getItem())) {
				frame.setItem(ItemStack.EMPTY);
			}
		} else if (entity instanceof LivingEntity living && !(entity instanceof Player)) {
			for (EquipmentSlot slot : EquipmentSlot.VALUES) {
				if (isOld(server, living.getItemBySlot(slot))) {
					living.setItemSlot(slot, ItemStack.EMPTY);
				}
			}
		}
	}

	/** In a chest or the like that the player has open. */
	private static void removeFromMenu(MinecraftServer server, ServerPlayer player) {
		if (isOld(server, player.containerMenu.getCarried())) {
			player.containerMenu.setCarried(ItemStack.EMPTY);
		}

		if (player.containerMenu != player.inventoryMenu) {
			for (Slot slot : player.containerMenu.slots) {
				if (isOld(server, slot.getItem())) {
					slot.set(ItemStack.EMPTY);
				}
			}
		}
	}
}
