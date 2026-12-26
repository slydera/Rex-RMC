package io.github.slydera.rex.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.mine.IslandMovement;
import io.github.slydera.rex.mine.MineProtection;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What players can and can't do in the mine worlds. */
@Mixin(Player.class)
abstract class PlayerMixin {
	/** Where a bucket, picture or item frame would end up, as opposed to the block that was clicked. */
	@Inject(method = "mayUseItemAt", at = @At("HEAD"), cancellable = true)
	private void rex$protectScenery(BlockPos pos, Direction direction, ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		Player player = (Player) (Object) this;

		if (MineProtection.isProtected(player.level(), player, pos)) {
			info.setReturnValue(false);
		}
	}

	@Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
	private void rex$landSoftly(double fallDistance, float damageModifier, DamageSource source, CallbackInfoReturnable<Boolean> info) {
		if (MineWorld.of(((Player) (Object) this).level()) != null && !((Object) this instanceof ServerPlayer player && !RexSettings.of(player).on(Settings.NO_FALL_DAMAGE))) {
			info.setReturnValue(false);
		}
	}

	/** Without this, players on the islands would be slower while they jump than while they run. */
	@ModifyReturnValue(method = "getFlyingSpeed", at = @At("RETURN"))
	private float rex$jumpAsFastAsRunning(float speed) {
		Player player = (Player) (Object) this;
		return !player.getAbilities().flying && IslandMovement.isFast(player) ? speed * (float) IslandMovement.SPEED : speed;
	}
}
