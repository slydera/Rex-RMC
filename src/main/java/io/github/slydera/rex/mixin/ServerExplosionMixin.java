package io.github.slydera.rex.mixin;

import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.slydera.rex.mine.EndlessRock;
import io.github.slydera.rex.mine.MineProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Explosions spare the scenery, whoever caused them, unless it may be destroyed. */
@Mixin(ServerExplosion.class)
abstract class ServerExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Shadow
	@Final
	private Vec3 center;

	@ModifyReturnValue(method = "calculateExplodedPositions", at = @At("RETURN"))
	private List<BlockPos> rex$spareScenery(List<BlockPos> positions) {
		positions.removeIf(pos -> MineProtection.isScenery(this.level, pos));

		if (EndlessRock.isInside(this.level, BlockPos.containing(this.center))) {
			// What is still there after that leaves a hole, which needs walls
			positions.stream().filter(pos -> !this.level.getBlockState(pos).isAir()).toList().forEach(pos -> EndlessRock.prepare(this.level, pos));
		}

		return positions;
	}
}
