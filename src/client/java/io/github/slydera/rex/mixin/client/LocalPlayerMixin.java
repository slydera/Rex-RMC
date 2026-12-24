package io.github.slydera.rex.mixin.client;

import java.util.ArrayList;
import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.client.mine.NightVision;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Brightens dark rock while night vision is on. */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
	@ModifyReturnValue(method = "getActivePostEffects", at = @At("RETURN"))
	private List<Identifier> rex$addNightVision(List<Identifier> effects) {
		if (!NightVision.isOn()) {
			return effects;
		}

		List<Identifier> all = new ArrayList<>(effects);
		all.add(NightVision.POST_EFFECT);
		return all;
	}
}
