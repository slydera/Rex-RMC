package io.github.slydera.rex;

import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** Mines a pyramid around the block, one layer per tick from the bottom up. */
public final class PyramidicalRupture extends ActiveEffect {
	private final int height;
	/** Blocks from the middle of the bottom layer to its sides. */
	private final int baseReach;
	/** A little larger than the hole, so its faces don't flicker against the blocks. */
	private final float width;
	private final BlockPos base;
	private final Display.ItemDisplay pyramid;

	PyramidicalRupture(ServerPlayer player, BlockPos origin) {
		super(player);
		this.height = this.settings.whole(Settings.PYRAMID_HEIGHT);
		this.baseReach = this.settings.whole(Settings.PYRAMID_BASE) / 2;
		this.width = this.baseReach * 2 + 1 + 0.1F;
		this.base = origin.below(Math.min(this.height / 2, PrismConfig.PYRAMID_DEPTH));
		this.pyramid = this.spawn("pyramid", 0xB45CFF, Vec3.atBottomCenterOf(this.base), PrismVisuals.scale(this.width, 0.05F, this.width));
		PrismVisuals.sound(this.level, Vec3.atCenterOf(origin), SoundEvents.BEACON_POWER_SELECT, 1.0F, 0.7F);
	}

	/** How far a layer goes from its middle to its sides. The bottom layer is 0, and the top one is a single block. */
	public static int reach(int baseReach, int height, int layer) {
		return height == 1 ? baseReach : Math.round((float) baseReach * (height - 1 - layer) / (height - 1));
	}

	@Override
	protected boolean tick() {
		// Layers start one tick late, since a display can't be animated in the tick in which it appears
		int layer = this.age - 1;

		if (layer == 0) {
			PrismVisuals.animate(this.pyramid, PrismVisuals.scale(this.width, this.height, this.width), this.height);
		}

		if (layer >= 0 && layer < this.height) {
			int reach = reach(this.baseReach, this.height, layer);
			BlockPos middle = this.base.above(layer);

			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, 0, -reach), middle.offset(reach, 0, reach))) {
				this.mine(pos, this.settings.get(Settings.PYRAMID_LUCK));
			}
		} else if (layer == this.height) {
			PrismVisuals.animate(this.pyramid, PrismVisuals.scale(0.0F, this.height, 0.0F), PrismConfig.PYRAMID_FADE_TICKS);
			PrismVisuals.sound(this.level, Vec3.atCenterOf(this.base), SoundEvents.GLASS_BREAK, 0.8F, 0.6F);
		}

		return layer < this.height + PrismConfig.PYRAMID_FADE_TICKS;
	}
}
