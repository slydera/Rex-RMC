package io.github.slydera.rex.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.client.options.Option;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps the player's own arm still if they don't want it to swing. The others still see it. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@ModifyReturnValue(method = "getSwingAnimation", at = @At("RETURN"))
	private float rex$keepStill(float swing) {
		return (Object) this instanceof LocalPlayer && !Option.SWING.isOn() ? 0.0F : swing;
	}
}
