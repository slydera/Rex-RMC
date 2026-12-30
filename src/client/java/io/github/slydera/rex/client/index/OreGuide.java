package io.github.slydera.rex.client.index;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.client.backpack.ClientBackpack;
import io.github.slydera.rex.client.ore.OrePicture;
import io.github.slydera.rex.client.ore.Whereabouts;
import io.github.slydera.rex.client.smith.RecipeProgress;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ore;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.smith.PickaxeRecipe;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Everything that the index tells about an ore. It comes from the lists that the game itself goes by, so new ores and new
 * recipes of the blacksmith are in here without any changes.
 *
 * @param where  its layers or its cave, in a few words
 * @param chance how rare it is there
 * @param places every layer and every type of cave that has it
 */
record OreGuide(Ore ore, OrePicture picture, Component name, Component where, Component chance, List<Place> places) {
	/** All ores are in this one, until there are more worlds. */
	static final MineWorld WORLD = MineWorld.NATURA;

	/** @param rgb the colour of the layer or cave */
	record Place(Component name, int rgb, Component chance) {
	}

	/** A recipe that needs the ore. @param made whether the player has the pickaxe already */
	record Use(PickaxeRecipe recipe, RecipeProgress.Line line, boolean made) {
	}

	static List<OreGuide> all(SettingValues settings) {
		return Ores.ALL.stream().map(ore -> of(ore, settings)).toList();
	}

	private static OreGuide of(Ore ore, SettingValues settings) {
		List<Place> places = new ArrayList<>();

		for (int layer : ore.layers()) {
			places.add(new Place(layerName(layer), WORLD.layerColor(layer), RexStyle.styled(Ores.chance(ore, settings))));
		}

		for (Cave cave : Caves.ALL) {
			double listed = cave.rarity(ore, WORLD);

			if (listed > 0.0) {
				places.add(new Place(RexStyle.styled(cave.displayName()), cave.rgb(), RexStyle.styled(Ores.chance(ore, listed, settings))));
			}
		}

		Component where = RexStyle.styled(Whereabouts.of(ore.block().asItem()).place());
		return new OreGuide(ore, new OrePicture(ore), RexStyle.text(ore.name()), where, RexStyle.styled(Ores.chance(ore, settings)), List.copyOf(places));
	}

	static Component layerName(int layer) {
		return RexStyle.translated("where.layer", WORLD.layerName(layer));
	}

	OreTier tier() {
		return this.ore.tier();
	}

	Component tierName() {
		return RexStyle.styled(this.tier().displayName());
	}

	/** What the blacksmith makes of it, in the order of his menu. */
	List<Use> uses(Player player) {
		List<Item> items = Ores.items(this.ore);
		return PickaxeRecipe.ALL.stream()
				.flatMap(recipe -> RecipeProgress.of(player, recipe).lines().stream()
						.filter(line -> line.material().items().stream().anyMatch(items::contains))
						.map(line -> new Use(recipe, line, OwnedPickaxes.has(player, recipe.pickaxe()))))
				.toList();
	}

	/** How many the player has, in the backpack and in the inventory. */
	long owned(Player player) {
		long count = 0;

		for (Item item : Ores.items(this.ore)) {
			count += ClientBackpack.count(item);

			for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
				count += stack.is(item) ? stack.getCount() : 0;
			}
		}

		return count;
	}

	/** Whether somebody who types this could mean it: by its name, tier, layer, cave, or what is made of it. */
	boolean matches(String query) {
		Stream<Component> recipes = PickaxeRecipe.ALL.stream()
				.filter(recipe -> recipe.materials().stream().anyMatch(material -> material.items().contains(this.ore.block().asItem())))
				.map(recipe -> recipe.pickaxe().displayName());
		return Stream.of(Stream.of(this.name), this.places.stream().map(Place::name), recipes).flatMap(names -> names)
				.anyMatch(name -> name.getString().toLowerCase(Locale.ROOT).contains(query))
				// "common" is also in "uncommon"
				|| this.tierName().getString().toLowerCase(Locale.ROOT).startsWith(query);
	}
}
