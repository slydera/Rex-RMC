package io.github.slydera.rex.client.smith;

import java.util.List;
import java.util.TreeSet;

import io.github.slydera.rex.client.ore.Whereabouts;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.smith.WareRecipe.Material;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

/**
 * Sorts materials onto pages, one for each layer of the mine that they need. What is in several layers is on the page of each of
 * them, but doesn't get a page of its own if there is one for any of its layers.
 */
final class LayerPages {
	/** For what is in no layer. These come after all layers. */
	private static final int CAVES = 1000;
	private static final int ELSEWHERE = 1001;
	private static final MineWorld WORLD = MineWorld.NATURA;

	private LayerPages() {
	}

	/** The layers that have a page, from the top. */
	static List<Integer> of(List<Material> materials) {
		TreeSet<Integer> pages = new TreeSet<>();
		materials.stream().map(LayerPages::places).filter(places -> places.size() == 1).forEach(pages::addAll);

		for (Material material : materials) {
			List<Integer> places = places(material);

			if (places.stream().noneMatch(pages::contains)) {
				pages.add(places.getFirst());
			}
		}

		return List.copyOf(pages);
	}

	/** Whether this belongs on the page of this layer. */
	static boolean isOn(int page, Material material) {
		return places(material).contains(page);
	}

	private static List<Integer> places(Material material) {
		Item item = material.items().getFirst();
		List<Integer> layers = Whereabouts.layers(item);
		return layers.isEmpty() ? List.of(Ores.of(item) == null ? ELSEWHERE : CAVES) : layers;
	}

	static Component name(int page) {
		return switch (page) {
			case CAVES -> ShopLook.SMITH.text("pinned.caves");
			case ELSEWHERE -> ShopLook.SMITH.text("pinned.elsewhere");
			default -> RexStyle.translated("where.layer", WORLD.layerName(page));
		};
	}

	/** Of the page's name, without alpha. */
	static int rgb(int page) {
		return (page < WORLD.layers() ? WORLD.layerColor(page) : RexStyle.VIOLET_BRIGHT) & 0xFFFFFF;
	}
}
