package io.github.slydera.rex.smith;

import java.util.List;

import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A blacksmith's house in a mine world. The house itself is part of the island, see {@code art/<world>/smithy.py}.
 *
 * @param smith  where the blacksmith stands
 * @param yaw    where they face
 * @param inside the room, without its doorway. Whoever enters it is welcomed
 */
public record Smithy(MineWorld world, Vec3 smith, float yaw, AABB inside) {
	public static final List<Smithy> ALL = List.of(
			new Smithy(MineWorld.NATURA, new Vec3(-48.5, 67.0, 42.5), 0.0F, new AABB(-54.0, 67.0, 40.0, -43.0, 73.0, 51.0)));
	private static final int CHECK_TICKS = 20;

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % CHECK_TICKS == 0) {
				ALL.forEach(smithy -> smithy.check(server));
			}
		});
	}

	/** The one whose room this is in, or null. */
	public static @Nullable Smithy at(Level level, Vec3 pos) {
		MineWorld world = MineWorld.of(level);
		return world == null ? null : ALL.stream().filter(smithy -> smithy.world == world && smithy.inside.contains(pos)).findFirst().orElse(null);
	}

	/** Blacksmiths are never saved, so that there is always exactly one, in the right place, whatever version the world is from. */
	private void check(MinecraftServer server) {
		ServerLevel level = server.getLevel(this.world.level);

		if (level == null || !level.isPositionEntityTicking(BlockPos.containing(this.smith))) {
			return;
		}

		List<BlacksmithEntity> there = level.getEntitiesOfClass(BlacksmithEntity.class, this.inside.inflate(4.0));

		if (there.isEmpty()) {
			BlacksmithEntity smith = BlacksmithEntity.TYPE.create(level, EntitySpawnReason.STRUCTURE);
			this.place(smith);
			level.addFreshEntity(smith);
			return;
		}

		there.stream().skip(1).forEach(BlacksmithEntity::discard);

		if (there.getFirst().position().distanceToSqr(this.smith) > 0.01) {
			this.place(there.getFirst());
		}
	}

	private void place(BlacksmithEntity smith) {
		smith.snapTo(this.smith, this.yaw, 0.0F);
		smith.setYBodyRot(this.yaw);
		smith.setYHeadRot(this.yaw);
	}
}
