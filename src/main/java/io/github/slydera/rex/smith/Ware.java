package io.github.slydera.rex.smith;

import java.util.List;
import java.util.stream.Stream;

import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.settings.Pickaxe;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Something that a {@link Shop} can make, and that a player then has for good. No two have the same id. */
public interface Ware {
	/** Its name in saves. */
	String id();

	Item item();

	/** Who makes it. */
	Shop shop();

	default ItemStack stack() {
		return new ItemStack(this.item());
	}

	default Component displayName() {
		return Component.translatable("item.rex." + this.id());
	}

	static List<Ware> all() {
		return Stream.<Ware>concat(Stream.of(Pickaxe.values()), Stream.of(Gear.values())).toList();
	}

	static @Nullable Ware byId(String id) {
		Pickaxe pickaxe = Pickaxe.byId(id);
		return pickaxe == null ? Gear.byId(id) : pickaxe;
	}

	static @Nullable Ware of(ItemStack stack) {
		Pickaxe pickaxe = Pickaxe.of(stack);
		return pickaxe == null ? Gear.of(stack) : pickaxe;
	}
}
