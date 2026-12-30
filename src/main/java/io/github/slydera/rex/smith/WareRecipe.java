package io.github.slydera.rex.smith;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;

import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * What a shop needs for something, in the order in which it is shown. For a new one, add it to {@link #ALL}, and set
 * {@code earnable} if it is a {@link Pickaxe}. The menu, the list on the screen and the server all read it from here.
 */
public record WareRecipe(Ware ware, List<Material> materials) {
	/**
	 * @param id     its name in saves
	 * @param name   of the item that the player sees
	 * @param items  all that count as it. The first one is its picture
	 * @param amount as long as nobody changes {@link Settings#RECIPE_AMOUNTS}
	 */
	public record Material(String id, MutableComponent name, List<Item> items, int amount) {
		public MutableComponent displayName() {
			return this.name.copy();
		}

		public ItemStack icon() {
			return new ItemStack(this.items.getFirst());
		}

		public OreTier tier() {
			return OreTier.of(this.items.getFirst());
		}

		/** How many the player needs. */
		public long needed(SettingValues settings) {
			// 1.1 times 5000 is a tiny bit more than 5500 for a computer
			return (long) Math.ceil(this.amount * settings.get(Settings.RECIPE_AMOUNTS) - 1.0E-6);
		}

		/** How many the player has. @param backpack how many of an item are in their backpack */
		public long owned(Inventory inventory, ToLongFunction<Item> backpack) {
			long count = 0;

			for (Item item : this.items) {
				count += backpack.applyAsLong(item);
			}

			for (ItemStack stack : inventory.getNonEquipmentItems()) {
				if (this.takes(stack)) {
					count += stack.getCount();
				}
			}

			return count;
		}

		/** Not renamed ones and the like, as somebody wants to keep those. */
		private boolean takes(ItemStack stack) {
			return Backpack.accepts(stack) && this.items.contains(stack.getItem());
		}
	}

	/**
	 * The Stone Ravager's is from the REx wiki. The Galedrive's is our own: everything is from the Basalt layer, and in such
	 * amounts that whoever mines there with the Stone Ravager has about the same part of each at any time. So an ore that is 1 in
	 * 300 is needed ten times as often as one that is 1 in 3000. Only what is Surreal or Mythic is left to luck.
	 * {@code GearRecipeGameTest} makes sure that new gear is like that too.
	 */
	public static final List<WareRecipe> ALL = List.of(
			new WareRecipe(Pickaxe.STONE_RAVAGER, List.of(
					ore("petrified_wood", 1),
					ore("chalcedony", 2),
					ore("chrysoberyl", 5),
					ore("yvonite", 5),
					ore("druzurite", 65),
					ore("quartz", 950),
					ore("copper", 650),
					rock("basalt", 10_000, Items.SMOOTH_BASALT, Items.BASALT),
					rock("stone", 15_000, Items.STONE, Items.COBBLESTONE))),
			new WareRecipe(Gear.GALEDRIVE, List.of(
					ore("tanzanite", 1),
					ore("bluesteel", 5),
					ore("cobalt", 20),
					ore("turquenite", 35),
					ore("hemimorphite", 375),
					ore("iron", 2_050),
					ore("copper", 2_800),
					rock("basalt", 20_000, Items.SMOOTH_BASALT, Items.BASALT))));

	/** What this shop makes. */
	public static List<WareRecipe> of(Shop shop) {
		return ALL.stream().filter(recipe -> recipe.ware.shop() == shop).toList();
	}

	/** Null if nobody can make it, at least not yet. */
	public static @Nullable WareRecipe of(Ware ware) {
		return ALL.stream().filter(recipe -> recipe.ware == ware).findFirst().orElse(null);
	}

	/** Whether everything is there. */
	public boolean isComplete(SettingValues settings, Inventory inventory, ToLongFunction<Item> backpack) {
		return this.materials.stream().allMatch(material -> material.owned(inventory, backpack) >= material.needed(settings));
	}

	/** Takes everything that it needs, from the backpack first. Only when it {@link #isComplete}. */
	void take(SettingValues settings, Inventory inventory, Backpack backpack) {
		for (Material material : this.materials) {
			long left = material.needed(settings);

			for (Item item : material.items) {
				left -= backpack.remove(item, (int) Math.min(left, Integer.MAX_VALUE));
			}

			for (ItemStack stack : inventory.getNonEquipmentItems()) {
				if (left > 0 && material.takes(stack)) {
					int taken = (int) Math.min(left, stack.getCount());
					stack.shrink(taken);
					left -= taken;
				}
			}
		}

		inventory.setChanged();
	}

	private static Material ore(String id, int amount) {
		Ore ore = Ores.byId(id);

		if (ore == null) {
			throw new IllegalStateException("There is no ore " + id);
		}

		List<Item> items = new ArrayList<>(List.of(ore.block().asItem()));
		Ores.items(ore).stream().filter(item -> !items.contains(item)).forEach(items::add);
		return new Material(id, Component.translatable("smith.rex.material." + id), List.copyOf(items), amount);
	}

	private static Material rock(String id, int amount, Item... items) {
		return new Material(id, Component.translatable("smith.rex.material." + id), List.of(items), amount);
	}
}
