package io.github.slydera.rex.smith;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** Juno Quill, a heron who makes gear at her workbench. */
public final class TinkerEntity extends Shopkeeper {
	public static final EntityType<TinkerEntity> TYPE = register("tinker", TinkerEntity::new);

	private TinkerEntity(EntityType<? extends TinkerEntity> type, Level level) {
		super(type, level);
	}

	@Override
	public Shop shop() {
		return Shop.GEAR;
	}
}
