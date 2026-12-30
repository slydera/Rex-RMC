package io.github.slydera.rex.smith;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** Bram Emberroot, who makes pickaxes at his anvil. */
public final class BlacksmithEntity extends Shopkeeper {
	public static final EntityType<BlacksmithEntity> TYPE = register("blacksmith", BlacksmithEntity::new);

	private BlacksmithEntity(EntityType<? extends BlacksmithEntity> type, Level level) {
		super(type, level);
	}

	@Override
	public Shop shop() {
		return Shop.SMITH;
	}
}
