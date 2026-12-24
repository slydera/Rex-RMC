package io.github.slydera.rex.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Explosions spare the scenery, whoever caused them. */
@Mixin(ServerExplosion.class)
abstract class ServerExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@ModifyReturnValue(method = "calculateExplodedPositions", at = @At("RETURN"))
	private List<BlockPos> rex$spareScenery(List<BlockPos> positions) {
		positions.removeIf(pos -> MineProtection.isScenery(this.level, pos));
		// What is still there after that leaves a hole, which needs walls
		positions.stream().filter(pos -> !this.level.getBlockState(pos).isAir()).toList().forEach(pos -> EndlessRock.prepare(this.level, pos));
		return positions;
	}
}
