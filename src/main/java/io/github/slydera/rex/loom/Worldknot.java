package io.github.slydera.rex.loom;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.StreamSupport;

import io.github.slydera.rex.mine.MineWorld;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What the Worldloom needs to weave the way into a world: six threads around a heart. All of it together, with the loom,
 * is about as much work as a first diamond pickaxe. For another world, add its knot here, and its gate to {@link Loom}.
 * The book in the loom lists all of them.
 */
public enum Worldknot {
	NATURA(MineWorld.NATURA, List.of(
			new Thread("pulse", 0xFF4A4A, Items.REDSTONE, 4),
			new Thread("warmth", 0xFFA33A, Items.COPPER_INGOT, 4),
			new Thread("light", 0xFFE24A, Items.TORCH, 8),
			new Thread("life", 0x5BD75B, ItemTags.SAPLINGS, 1),
			new Thread("sky", 0x4AA8FF, Items.DIAMOND, 1),
			new Thread("depth", 0xB45CFF, Items.COBBLED_DEEPSLATE, 8),
			new Thread("way", 0xF4F0FF, Items.COMPASS, 1)));

	/** The threads and the heart, which comes last. */
	public static final int THREADS = 7;
	public static final int HEART = THREADS - 1;

	public final MineWorld world;
	public final List<Thread> threads;

	Worldknot(MineWorld world, List<Thread> threads) {
		this.world = world;
		this.threads = threads;
	}

	/**
	 * One ingredient.
	 *
	 * @param id    of the line in the language file that says where to find it
	 * @param rgb   the colour in which it runs through the loom
	 * @param item  what it is, or an item to show for it if there are several
	 * @param count how many of them
	 * @param all   everything that will do. Tags can change while the game runs, so ask each time
	 */
	public record Thread(String id, int rgb, Predicate<ItemStack> matches, Item item, int count, Supplier<List<Item>> all) {
		private Thread(String id, int rgb, Item item, int count) {
			this(id, rgb, stack -> stack.is(item), item, count, () -> List.of(item));
		}

		private Thread(String id, int rgb, TagKey<Item> tag, int count) {
			this(id, rgb, stack -> stack.is(tag), Items.OAK_SAPLING, count, () -> StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(tag).spliterator(), false).map(Holder::value).toList());
		}

		/** Everything that will do. */
		public List<Item> choices() {
			return this.all.get();
		}
	}
}
