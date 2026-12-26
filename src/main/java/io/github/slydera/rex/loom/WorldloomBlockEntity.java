package io.github.slydera.rex.loom;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Only there for the floating crystal and its threads. Abilities of pickaxes leave blocks like this one alone. */
public final class WorldloomBlockEntity extends BlockEntity {
	static final int WEAVE_EVENT = 1;
	public static final int WEAVE_TICKS = 50;

	private long wovenAt = Long.MIN_VALUE;

	WorldloomBlockEntity(BlockPos pos, BlockState state) {
		super(Loom.WORLDLOOM_ENTITY, pos, state);
	}

	@Override
	public boolean triggerEvent(int event, int data) {
		if (event != WEAVE_EVENT) {
			return super.triggerEvent(event, data);
		}

		this.wovenAt = this.level.getGameTime();
		return true;
	}

	/** From 0 to 1 while a knot has just been woven, otherwise 1. */
	public float weaving(float partialTick) {
		if (this.level == null || this.wovenAt == Long.MIN_VALUE) {
			return 1.0F;
		}

		return Math.clamp((this.level.getGameTime() - this.wovenAt + partialTick) / WEAVE_TICKS, 0.0F, 1.0F);
	}
}
