package io.github.slydera.rex.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.slydera.rex.mine.IslandMovement;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The speed on the islands would stretch the view, and it would jump each time a player comes to the mine. */
@Mixin(AbstractClientPlayer.class)
abstract class AbstractClientPlayerMixin {
	@ModifyExpressionValue(method = "getFieldOfViewModifier", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
	private double rex$keepView(double speed) {
		return IslandMovement.isFast((AbstractClientPlayer) (Object) this) ? speed / IslandMovement.SPEED : speed;
	}
}
