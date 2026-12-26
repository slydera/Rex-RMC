package io.github.slydera.rex.mixin.client;

import io.github.slydera.rex.client.options.Option;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Experience and footsteps are heard in several ways, so this is where all of them can be turned off. */
@Mixin(SoundManager.class)
abstract class SoundManagerMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void rex$leaveOutExperience(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> info) {
		if (!Option.SOUND_EXPERIENCE.isOn() && (sound.getIdentifier().equals(SoundEvents.EXPERIENCE_ORB_PICKUP.location())
				|| sound.getIdentifier().equals(SoundEvents.PLAYER_LEVELUP.location()))) {
			info.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
		}
	}

	/** Every kind of block has its own sound for steps. Those of mobs come from other sources. */
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void rex$walkQuietly(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> info) {
		if (!Option.SOUND_STEPS.isOn() && sound.getSource() == SoundSource.PLAYERS && sound.getIdentifier().getPath().endsWith(".step")) {
			info.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
		}
	}
}
