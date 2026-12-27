package io.github.slydera.rex.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.client.smith.SmithTalk;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Films the talks with the blacksmith. */
@Mixin(Camera.class)
abstract class CameraMixin implements SmithTalk.Movable {
	@Shadow
	private boolean detached;

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void rex$film(float partialTick, CallbackInfo info) {
		SmithTalk.film((Camera) (Object) this, this, partialTick);
	}

	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float rex$zoom(float fov, float partialTick) {
		return SmithTalk.fov(fov, partialTick);
	}

	@Override
	public void rex$move(Vec3 pos, float yaw, float pitch, boolean body) {
		this.setRotation(yaw, pitch);
		this.setPosition(pos);
		this.detached = body;
	}
}
