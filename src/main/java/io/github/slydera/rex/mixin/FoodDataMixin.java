package io.github.slydera.rex.mixin;

import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nobody gets hungry in the mine worlds, and whoever arrives hungry gets enough to run. */
@Mixin(FoodData.class)
abstract class FoodDataMixin {
	/** Four of the ten drumsticks. With three or fewer, players can't sprint. */
	@Unique
	private static final int LEAST_FOOD = 8;

	@Shadow
	private int foodLevel;
	@Shadow
	private float exhaustionLevel;

	@Inject(method = "tick", at = @At("HEAD"))
	private void rex$stayFed(ServerPlayer player, CallbackInfo info) {
		if (MineWorld.of(player.level()) != null && RexSettings.of(player).on(Settings.NO_HUNGER)) {
			this.exhaustionLevel = 0.0F;
			this.foodLevel = Math.max(this.foodLevel, LEAST_FOOD);
		}
	}
}
