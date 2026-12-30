package io.github.slydera.rex.gear;

import java.util.function.Supplier;

import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Ware;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Everything that players can wear in the gear slot, see {@link GearSlot}. For new gear, add a line here, its item in
 * {@link RexItems}, its recipe in {@link io.github.slydera.rex.smith.WareRecipe}, its look in the client's {@code WornGearLayer}, and its
 * texts: {@code item.rex.<id>} and {@code gear.rex.<id>} with {@code .tier}, {@code .desc}, {@code .about} and {@code .effect}.
 */
public enum Gear implements Ware {
	/** Two small turbines on the back. */
	GALEDRIVE("galedrive", () -> RexItems.GALEDRIVE, () -> Settings.GEAR_SPEED);

	public final String id;
	private final Supplier<Item> item;
	private final Supplier<Setting> speed;

	Gear(String id, Supplier<Item> item, Supplier<Setting> speed) {
		this.id = id;
		this.item = item;
		this.speed = speed;
	}

	@Override
	public String id() {
		return this.id;
	}

	@Override
	public Item item() {
		return this.item.get();
	}

	@Override
	public Shop shop() {
		return Shop.GEAR;
	}

	/** How many times as fast somebody is who wears it. */
	public double speed(SettingValues settings) {
		return settings.get(this.speed.get());
	}

	public static @Nullable Gear byId(String id) {
		for (Gear gear : values()) {
			if (gear.id.equals(id)) {
				return gear;
			}
		}

		return null;
	}

	public static @Nullable Gear of(ItemStack stack) {
		for (Gear gear : values()) {
			if (stack.is(gear.item())) {
				return gear;
			}
		}

		return null;
	}
}
