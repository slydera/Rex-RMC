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
 * The room of a shop in a mine world. The house itself is part of the island, see {@code smithy.py} and {@code highlands.py} in
 * {@code art/<world>}.
 *
 * @param keeper where the shopkeeper stands
 * @param yaw    where they face
 * @param inside the room, without its doorway. Whoever enters it is welcomed
 */
public record ShopRoom(Shop shop, MineWorld world, Vec3 keeper, float yaw, AABB inside) {
	public static final List<ShopRoom> ALL = List.of(
			new ShopRoom(Shop.SMITH, MineWorld.NATURA, new Vec3(-48.5, 67.0, 42.5), 0.0F, new AABB(-54.0, 67.0, 40.0, -43.0, 73.0, 51.0)),
			new ShopRoom(Shop.GEAR, MineWorld.NATURA, new Vec3(92.5, 103.0, -68.5), 0.0F, new AABB(84.0, 103.0, -72.0, 101.0, 108.0, -59.0)));
	private static final int CHECK_TICKS = 20;

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % CHECK_TICKS == 0) {
				ALL.forEach(room -> room.check(server));
			}
		});
	}

	/** The one whose room this is in, or null. */
	public static @Nullable ShopRoom at(Level level, Vec3 pos) {
		MineWorld world = MineWorld.of(level);
		return world == null ? null : ALL.stream().filter(room -> room.world == world && room.inside.contains(pos)).findFirst().orElse(null);
	}

	/** Shopkeepers are never saved, so that there is always exactly one, in the right place, whatever version the world is from. */
	private void check(MinecraftServer server) {
		ServerLevel level = server.getLevel(this.world.level);

		if (level == null || !level.isPositionEntityTicking(BlockPos.containing(this.keeper))) {
			return;
		}

		List<Shopkeeper> there = level.getEntitiesOfClass(Shopkeeper.class, this.inside.inflate(4.0), keeper -> keeper.shop() == this.shop);

		if (there.isEmpty()) {
			Shopkeeper keeper = this.shop.keeper().create(level, EntitySpawnReason.STRUCTURE);
			this.place(keeper);
			level.addFreshEntity(keeper);
			return;
		}

		there.stream().skip(1).forEach(Shopkeeper::discard);

		if (there.getFirst().position().distanceToSqr(this.keeper) > 0.01) {
			this.place(there.getFirst());
		}
	}

	private void place(Shopkeeper keeper) {
		keeper.snapTo(this.keeper, this.yaw, 0.0F);
		keeper.setYBodyRot(this.yaw);
		keeper.setYHeadRot(this.yaw);
	}
}
