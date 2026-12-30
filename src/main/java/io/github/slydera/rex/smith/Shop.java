package io.github.slydera.rex.smith;

import java.util.Comparator;
import java.util.function.Supplier;

import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** The places where players have things made. Each has a {@link Shopkeeper}, a {@link ShopRoom} and {@link WareRecipe}s. */
public enum Shop {
	/** Pickaxes. */
	SMITH("smith", () -> BlacksmithEntity.TYPE, () -> Settings.SOUND_SMITH),
	/** What players wear in the gear slot. */
	GEAR("gear", () -> TinkerEntity.TYPE, () -> Settings.SOUND_GEAR);

	/** Its name in saves, and in the keys of its texts. */
	public final String id;
	private final Supplier<EntityType<? extends Shopkeeper>> keeper;
	private final Supplier<Setting> sound;

	Shop(String id, Supplier<EntityType<? extends Shopkeeper>> keeper, Supplier<Setting> sound) {
		this.id = id;
		this.keeper = keeper;
		this.sound = sound;
	}

	/** Registers all shopkeepers, which is only possible while the game starts. */
	static void init() {
		for (Shop shop : values()) {
			shop.keeper();
		}
	}

	public EntityType<? extends Shopkeeper> keeper() {
		return this.keeper.get();
	}

	/** The switch for what one hears there. */
	public Setting sound() {
		return this.sound.get();
	}

	/** The shopkeeper whom the player can talk to from here, or null. Also works in a player's own game. */
	public @Nullable Shopkeeper nearest(Player player) {
		return player.level().getEntitiesOfClass(Shopkeeper.class, player.getBoundingBox().inflate(Smith.REACH),
						keeper -> keeper.shop() == this && keeper.distanceToSqr(player) <= Smith.REACH * Smith.REACH).stream()
				.min(Comparator.comparingDouble(keeper -> keeper.distanceToSqr(player))).orElse(null);
	}

	public static @Nullable Shop byId(String id) {
		for (Shop shop : values()) {
			if (shop.id.equals(id)) {
				return shop;
			}
		}

		return null;
	}
}
