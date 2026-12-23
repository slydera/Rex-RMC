package io.github.slydera.rex;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.phys.Vec3;

/** Mines a pyramid around the block, one layer per tick from the bottom up. */
public final class PyramidicalRupture extends ActiveEffect {
	private static final int HEIGHT = PrismConfig.PYRAMID_HEIGHT;
	/** A little larger than the hole, so its faces don't flicker against the blocks. */
	private static final float WIDTH = HEIGHT * 2 - 1 + 0.1F;

	private final BlockPos base;
	private final Display.ItemDisplay pyramid;

	PyramidicalRupture(ServerPlayer player, BlockPos origin) {
		super(player);
		this.base = origin.below(HEIGHT / 2);
		this.pyramid = this.spawn("pyramid", 0xB45CFF, Vec3.atBottomCenterOf(this.base), PrismVisuals.scale(WIDTH, 0.05F, WIDTH));
		PrismVisuals.sound(this.level, Vec3.atCenterOf(origin), SoundEvents.BEACON_POWER_SELECT, 1.0F, 0.7F);
	}

	@Override
	protected boolean tick() {
		// Layers start one tick late, since a display can't be animated in the tick in which it appears
		int layer = this.age - 1;

		if (layer == 0) {
			PrismVisuals.animate(this.pyramid, PrismVisuals.scale(WIDTH, HEIGHT, WIDTH), HEIGHT);
		}

		if (layer >= 0 && layer < HEIGHT) {
			int reach = HEIGHT - 1 - layer;
			BlockPos middle = this.base.above(layer);

			for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, 0, -reach), middle.offset(reach, 0, reach))) {
				this.mine(pos, PrismConfig.PYRAMID_LUCK);
			}
		} else if (layer == HEIGHT) {
			PrismVisuals.animate(this.pyramid, PrismVisuals.scale(0.0F, HEIGHT, 0.0F), PrismConfig.PYRAMID_FADE_TICKS);
			PrismVisuals.sound(this.level, Vec3.atCenterOf(this.base), SoundEvents.GLASS_BREAK, 0.8F, 0.6F);
		}

		return layer < HEIGHT + PrismConfig.PYRAMID_FADE_TICKS;
	}
}
