package io.github.slydera.rex;

import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The abilities that a mined block can trigger. */
public enum Ability {
	LIGHT_REFRACTION("refraction", Settings.REFRACTION_CHANCE) {
		@Override
		ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look) {
			return new LightRefraction(player, origin, look);
		}
	},
	COLOR_SHOTGUN("shotgun", Settings.SHOTGUN_CHANCE) {
		@Override
		ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look) {
			PrismState state = PrismState.get(player);
			int activation = state.shotguns() + 1;
			PrismState.set(player, state.withShotguns(activation));
			int beamEvery = RexSettings.of(player).whole(Settings.BEAM_EVERY);
			return beamEvery > 0 && activation % beamEvery == 0 ? new PrismBeam(player, look) : new ColorShotgun(player, look);
		}
	},
	PRISM_BURST("burst", Settings.BURST_CHANCE) {
		@Override
		ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look) {
			return new PrismBurst(player, origin);
		}
	},
	PYRAMIDICAL_RUPTURE("pyramid", Settings.PYRAMID_CHANCE) {
		@Override
		ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look) {
			return new PyramidicalRupture(player, origin);
		}
	};

	/** Name in commands. */
	public final String id;
	/** Triggers for 1 in this many blocks. */
	public final Setting chance;

	Ability(String id, Setting chance) {
		this.id = id;
		this.chance = chance;
	}

	abstract ActiveEffect create(ServerPlayer player, BlockPos origin, Vec3 look);

	/** Starts the ability at a block that was just mined, whatever its chance. It does its first work this tick or the next. */
	public ActiveEffect start(ServerPlayer player, BlockPos origin) {
		return AbilityManager.add(this.create(player, origin.immutable(), player.getLookAngle()));
	}
}
