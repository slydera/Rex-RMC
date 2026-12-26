package io.github.slydera.rex.mixin.client;

import java.util.ArrayList;
import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.client.mine.NightVision;
import io.github.slydera.rex.client.options.Option;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Brightens dark rock while night vision is on, and keeps amethyst quiet under the feet of players who want no footsteps. */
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

	/** Amethyst also chimes when someone walks on it. {@code SoundManagerMixin} has the footsteps themselves. */
	@Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
	private void rex$leaveOutChime(SoundEvent sound, float volume, float pitch, CallbackInfo info) {
		if (sound == SoundEvents.AMETHYST_BLOCK_CHIME && !Option.SOUND_STEPS.isOn()) {
			info.cancel();
		}
	}
}
