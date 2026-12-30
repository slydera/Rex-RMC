package io.github.slydera.rex.client.smith;

import java.util.List;

import io.github.slydera.rex.client.backpack.ClientBackpack;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.smith.PickaxeRecipe;
import net.minecraft.world.entity.player.Player;

/** How much of a recipe the player has together right now, in the backpack and in the inventory. */
public record RecipeProgress(PickaxeRecipe recipe, List<Line> lines) {
	public record Line(PickaxeRecipe.Material material, long owned, long needed) {
		public boolean isComplete() {
			return this.owned >= this.needed;
		}

		/** From 0 to 1. */
		public float part() {
			return this.isComplete() ? 1.0F : (float) this.owned / this.needed;
		}
	}

	public static RecipeProgress of(Player player, PickaxeRecipe recipe) {
		SettingValues settings = RexSettings.shown();
		return new RecipeProgress(recipe, recipe.materials().stream()
				.map(material -> new Line(material, material.owned(player.getInventory(), ClientBackpack::count), material.needed(settings))).toList());
	}

	int done() {
		return (int) this.lines.stream().filter(Line::isComplete).count();
	}

	boolean isComplete() {
		return this.done() == this.lines.size();
	}
}
