package io.github.slydera.rex.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.options.Option;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.sounds.SoundEvent;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The sound of the first visit to a mine world is that of its challenge, and goes with the switch for the arrival. */
@Mixin(AdvancementToast.class)
abstract class AdvancementToastMixin {
	@Shadow
	@Final
	private AdvancementHolder advancement;

	@ModifyReturnValue(method = "getSoundEvent", at = @At("RETURN"))
	private @Nullable SoundEvent rex$arriveQuietly(@Nullable SoundEvent sound) {
		boolean arrival = this.advancement.id().getNamespace().equals(RexMod.MOD_ID) && this.advancement.id().getPath().startsWith("worlds/");
		return arrival && !Option.SOUND_WELCOME.isOn() ? null : sound;
	}
}
