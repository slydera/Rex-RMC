package io.github.slydera.rex;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The abilities that a mined block can trigger. */
public enum Ability {
	LIGHT_REFRACTION("refraction", PrismConfig.REFRACTION_CHANCE) {
		@Override
		ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look) {
			return new LightRefraction(player, origin, look);
		}
	},
	COLOR_SHOTGUN("shotgun", PrismConfig.SHOTGUN_CHANCE) {
		@Override
		ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look) {
			PrismState state = PrismState.get(player);
			int activation = state.shotguns() + 1;
			PrismState.set(player, state.withShotguns(activation));
			return activation % PrismConfig.PRISM_BEAM_EVERY == 0 ? new PrismBeam(player, look) : new ColorShotgun(player, look);
		}
	},
	PRISM_BURST("burst", PrismConfig.BURST_CHANCE) {
		@Override
		ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look) {
			return new PrismBurst(player, origin);
		}
	},
	PYRAMIDICAL_RUPTURE("pyramid", PrismConfig.PYRAMID_CHANCE) {
		@Override
		ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look) {
			return new PyramidicalRupture(player, origin);
		}
	};

	/** Name in commands. */
	public final String id;
	/** Triggers for 1 in this many blocks. */
	public final int chance;

	Ability(String id, int chance) {
		this.id = id;
		this.chance = chance;
	}

	abstract ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look);

	/** Starts the ability at a block that was just mined, whatever its chance. It does its first work this tick or the next. */
	public ActiveEffect start(ServerPlayer player, BlockPos origin) {
		return AbilityManager.add(this.create(player, origin.immutable(), player.getLookAngle()));
	}
}
