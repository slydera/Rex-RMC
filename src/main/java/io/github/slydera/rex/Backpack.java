package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A player's store of mined blocks: a count for each item, without slots or a limit, like the inventory in REx.
 * Saved with the player and kept on death. The server owns it; the client only sees copies and sends requests.
 */
public final class Backpack {
	private record Entry(Identifier id, long count) {
		private static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
				Identifier.CODEC.fieldOf("id").forGetter(Entry::id),
				Codec.LONG.fieldOf("count").forGetter(Entry::count)
		).apply(i, Entry::new));
	}

	private static final Codec<Backpack> CODEC = RecordCodecBuilder.create(i -> i.group(
			Entry.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Backpack::entries),
			Codec.BOOL.optionalFieldOf("auto_collect", true).forGetter(Backpack::autoCollects),
			Codec.BOOL.optionalFieldOf("hinted", false).forGetter(backpack -> backpack.hinted)
	).apply(i, Backpack::new));

	private static final AttachmentType<Backpack> TYPE = AttachmentRegistry.create(
			RexMod.id("backpack"), builder -> builder.persistent(CODEC).copyOnDeath());

	/** From the item added longest ago to the one added last. */
	private final Map<Item, Long> counts = new LinkedHashMap<>();
	/** Items of mods that are not installed right now, kept for when they come back. */
	private final List<Entry> unknown = new ArrayList<>();
	private boolean autoCollect;
	/** Whether the player has been told where mined blocks go. */
	private boolean hinted;
	/** How much of each item was mined since the client was last told. Zero if only its count changed. */
	private final Map<Item, Integer> changes = new LinkedHashMap<>();
	private boolean settingsChanged;

	private Backpack(List<Entry> entries, boolean autoCollect, boolean hinted) {
		this.autoCollect = autoCollect;
		this.hinted = hinted;

		for (Entry entry : entries) {
			BuiltInRegistries.ITEM.getOptional(entry.id()).ifPresentOrElse(item -> {
				if (entry.count() > 0) {
					this.counts.merge(item, entry.count(), Backpack::addCapped);
				}
			}, () -> this.unknown.add(entry));
		}
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().registerLarge(BackpackPayloads.Update.TYPE, BackpackPayloads.Update.CODEC, 1 << 20);
		PayloadTypeRegistry.serverboundPlay().register(BackpackPayloads.Take.TYPE, BackpackPayloads.Take.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BackpackPayloads.Store.TYPE, BackpackPayloads.Store.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BackpackPayloads.StoreAll.TYPE, BackpackPayloads.StoreAll.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(BackpackPayloads.AutoCollect.TYPE, BackpackPayloads.AutoCollect.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(BackpackPayloads.Take.TYPE, (payload, context) -> {
			if (canUse(context.player())) {
				get(context.player()).take(context.player(), payload.item(), payload.amount());
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(BackpackPayloads.Store.TYPE, (payload, context) -> {
			if (canUse(context.player())) {
				get(context.player()).store(context.player(), payload.slot(), payload.sameItems());
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(BackpackPayloads.StoreAll.TYPE, (payload, context) -> {
			if (canUse(context.player())) {
				get(context.player()).storeAll(context.player());
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(BackpackPayloads.AutoCollect.TYPE,
				(payload, context) -> get(context.player()).setAutoCollect(payload.enabled()));

		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> get(listener.getPlayer()).sendAll(listener.getPlayer()));
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(player -> get(player).sendChanges(player)));
	}

	public static Backpack get(ServerPlayer player) {
		return player.getAttachedOrCreate(TYPE, () -> new Backpack(List.of(), true, false));
	}

	private static boolean canUse(ServerPlayer player) {
		return player.isAlive() && !player.isSpectator();
	}

	/** Only plain stackable items fit, because a backpack keeps nothing but counts. A renamed or filled item stays out. */
	public static boolean accepts(ItemStack stack) {
		return !stack.isEmpty() && stack.getItem().getDefaultMaxStackSize() > 1 && stack.getComponentsPatch().isEmpty();
	}

	/** Whether "Store all" may take it: blocks and ore materials, but not food, arrows and the like. */
	public static boolean isMaterial(ItemStack stack) {
		return accepts(stack) && !stack.has(DataComponents.FOOD) && (stack.getItem() instanceof BlockItem || OreTier.isListed(stack.getItem()));
	}

	public long count(Item item) {
		return this.counts.getOrDefault(item, 0L);
	}

	public boolean autoCollects() {
		return this.autoCollect;
	}

	public void setAutoCollect(boolean enabled) {
		this.autoCollect = enabled;
		this.settingsChanged = true;
	}

	/** Puts mined blocks in, if they fit and the player wants that. The stack is empty afterwards if it went in. */
	boolean collect(ServerPlayer player, ItemStack stack) {
		if (!this.autoCollect || !accepts(stack)) {
			return false;
		}

		if (!this.hinted) {
			this.hinted = true;
			player.sendSystemMessage(Component.translatable("message.rex.backpack.first", Component.keybind("key.rex.backpack")));
		}

		int count = stack.getCount();
		this.add(stack, count);
		return true;
	}

	private void add(ItemStack stack, int mined) {
		this.add(stack.getItem(), stack.getCount(), mined);
		stack.setCount(0);
	}

	/** Puts in plain items out of nowhere. */
	public void add(Item item, long amount) {
		this.add(item, amount, 0);
	}

	private void add(Item item, long amount, int mined) {
		long before = this.count(item);
		// Taken out first, so that the item moves to the end
		this.counts.remove(item);
		this.counts.put(item, addCapped(before, amount));
		this.changes.merge(item, mined, Integer::sum);
	}

	/** Moves up to this many items to the player's inventory, as far as there is room. */
	public int take(ServerPlayer player, Item item, int amount) {
		ItemStack sample = new ItemStack(item);
		int taken = (int) Math.min(Math.min(amount, room(player.getInventory(), sample)), this.count(item));

		if (taken <= 0) {
			return 0;
		}

		this.subtract(item, taken);

		for (int rest = taken; rest > 0; ) {
			ItemStack part = sample.copyWithCount(Math.min(rest, sample.getMaxStackSize()));
			rest -= part.getCount();
			player.getInventory().add(part);
		}

		return taken;
	}

	/** An item in here that passes the test: one with at least this many if there is any, otherwise the one with the most, or null. */
	public @Nullable Item find(Predicate<ItemStack> test, int amount) {
		Item best = null;

		for (Map.Entry<Item, Long> entry : this.counts.entrySet()) {
			if ((best == null || this.count(best) < amount && entry.getValue() > this.count(best)) && test.test(new ItemStack(entry.getKey()))) {
				best = entry.getKey();
			}
		}

		return best;
	}

	/** Takes out up to this many items for something else than the inventory. Returns how many there were. */
	public int remove(Item item, int amount) {
		int removed = (int) Math.min(amount, this.count(item));

		if (removed > 0) {
			this.subtract(item, removed);
		}

		return removed;
	}

	private void subtract(Item item, int amount) {
		long left = this.count(item) - amount;

		if (left > 0) {
			this.counts.put(item, left);
		} else {
			this.counts.remove(item);
		}

		this.changes.merge(item, 0, Integer::sum);
	}

	/** Puts in the stack of a slot, or with it everything like it in the inventory. */
	public void store(ServerPlayer player, int slot, boolean sameItems) {
		Inventory inventory = player.getInventory();
		List<ItemStack> stacks = inventory.getNonEquipmentItems();

		if (slot < 0 || slot >= stacks.size() || !accepts(stacks.get(slot))) {
			return;
		}

		Item item = stacks.get(slot).getItem();

		for (int i = 0; i < stacks.size(); i++) {
			if (i == slot || sameItems && stacks.get(i).is(item)) {
				this.storeSlot(inventory, i);
			}
		}
	}

	/** Puts in all blocks and ore materials of the inventory, except the hotbar. */
	public void storeAll(ServerPlayer player) {
		Inventory inventory = player.getInventory();

		for (int i = Inventory.getSelectionSize(); i < inventory.getNonEquipmentItems().size(); i++) {
			if (isMaterial(inventory.getItem(i))) {
				this.storeSlot(inventory, i);
			}
		}
	}

	private void storeSlot(Inventory inventory, int slot) {
		if (accepts(inventory.getItem(slot))) {
			this.add(inventory.removeItemNoUpdate(slot), 0);
			inventory.setChanged();
		}
	}

	private static int room(Inventory inventory, ItemStack sample) {
		int room = 0;

		for (ItemStack stack : inventory.getNonEquipmentItems()) {
			if (stack.isEmpty()) {
				room += sample.getMaxStackSize();
			} else if (ItemStack.isSameItemSameComponents(stack, sample)) {
				room += Math.max(0, stack.getMaxStackSize() - stack.getCount());
			}
		}

		return room;
	}

	private void sendAll(ServerPlayer player) {
		this.changes.clear();
		this.settingsChanged = false;
		List<BackpackPayloads.Change> all = new ArrayList<>();
		this.counts.forEach((item, count) -> all.add(new BackpackPayloads.Change(item, count, 0)));
		send(player, new BackpackPayloads.Update(true, this.autoCollect, all));
	}

	private void sendChanges(ServerPlayer player) {
		if (this.changes.isEmpty() && !this.settingsChanged) {
			return;
		}

		List<BackpackPayloads.Change> changed = new ArrayList<>();
		this.changes.forEach((item, mined) -> changed.add(new BackpackPayloads.Change(item, this.count(item), mined)));
		this.changes.clear();
		this.settingsChanged = false;
		send(player, new BackpackPayloads.Update(false, this.autoCollect, changed));
	}

	private static void send(ServerPlayer player, BackpackPayloads.Update update) {
		if (ServerPlayNetworking.canSend(player, BackpackPayloads.Update.TYPE)) {
			ServerPlayNetworking.send(player, update);
		}
	}

	private List<Entry> entries() {
		List<Entry> entries = new ArrayList<>(this.unknown);
		this.counts.forEach((item, count) -> entries.add(new Entry(BuiltInRegistries.ITEM.getKey(item), count)));
		return entries;
	}

	private static long addCapped(long a, long b) {
		return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
	}
}
