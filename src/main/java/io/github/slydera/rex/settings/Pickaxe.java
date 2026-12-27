package io.github.slydera.rex.settings;

import java.util.List;
import java.util.function.Supplier;

import io.github.slydera.rex.PickaxeBond;
import io.github.slydera.rex.RexActions;
import io.github.slydera.rex.RexItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The pickaxes that one can choose from in the pickaxes menu and in the admin panel, in the order in which they show them. A
 * new one needs a line here, its settings in {@link Settings} with sections of its own, {@code gui.rex.panel.section.<section>}
 * for each of those, and what the menu says about it in {@code PickaxePage}.
 */
public enum Pickaxe {
	PRISM_OF_CHAOS("prism_of_chaos", () -> RexItems.PRISM_OF_CHAOS, () -> Settings.PICKAXE_LUCK, () -> null, false, true,
			List.of("prism", "refraction", "shotgun", "beam", "burst", "pyramid", "chaos"),
			List.of("refraction", "shotgun", RexActions.BEAM, "burst", "pyramid")),
	STONE_RAVAGER("stone_ravager", () -> RexItems.STONE_RAVAGER, () -> Settings.RAVAGER_LUCK, () -> Settings.RAVAGER_MINE_TIME, true, false, List.of("ravager"), List.of());

	public final String id;
	/** Not the item itself, as the settings are needed before there are items. */
	private final Supplier<Item> item;
	/** Its own luck, which multiplies with that of each ability. */
	private final Supplier<Setting> luck;
	private final Supplier<@Nullable Setting> mineTime;
	/** Whether players can unlock it yet. If not, it is locked for everybody in the pickaxes menu, and only in the creative inventory. */
	public final boolean unlockable;
	/** Whether it can be charged for Chaotization. */
	public final boolean charges;
	/** The headings of its settings. No other pickaxe has the same. */
	public final List<String> sections;
	/** What {@link RexActions#ability} knows its abilities as. */
	public final List<String> abilities;

	Pickaxe(String id, Supplier<Item> item, Supplier<Setting> luck, Supplier<@Nullable Setting> mineTime, boolean unlockable, boolean charges, List<String> sections, List<String> abilities) {
		this.id = id;
		this.item = item;
		this.luck = luck;
		this.mineTime = mineTime;
		this.unlockable = unlockable;
		this.charges = charges;
		this.sections = sections;
		this.abilities = abilities;
	}

	public Item item() {
		return this.item.get();
	}

	public ItemStack stack() {
		return new ItemStack(this.item());
	}

	public Component displayName() {
		return Component.translatable("item.rex." + this.id);
	}

	/** How long it takes from one block to the next in the mine worlds, or null if it mines as fast as the game can. */
	public @Nullable Setting mineTime() {
		return this.mineTime.get();
	}

	/** What the panel asks to reset for this pickaxe alone. */
	public String place() {
		return Setting.Page.ABILITIES.id + "/" + this.id;
	}

	public static @Nullable Pickaxe byId(String id) {
		for (Pickaxe pickaxe : values()) {
			if (pickaxe.id.equals(id)) {
				return pickaxe;
			}
		}

		return null;
	}

	public static @Nullable Pickaxe of(ItemStack stack) {
		for (Pickaxe pickaxe : values()) {
			if (stack.is(pickaxe.item())) {
				return pickaxe;
			}
		}

		return null;
	}

	/** Whether they hold one that can be charged for Chaotization, and that works for them. Also works in a player's own game. */
	public static boolean holdsCharging(Player player) {
		Pickaxe pickaxe = of(player.getMainHandItem());
		return pickaxe != null && pickaxe.charges && PickaxeBond.works(player, player.getMainHandItem());
	}

	/** The luck of what a player mines with: 1 for everything that isn't one of the mod's pickaxes, or isn't theirs. */
	public static double luck(ServerPlayer player, ItemStack tool) {
		Pickaxe pickaxe = PickaxeBond.works(player, tool) ? of(tool) : null;
		return pickaxe == null ? 1.0 : RexSettings.of(player).get(pickaxe.luck.get());
	}

	/** The one that a setting belongs to, or null if it holds for all of them or for something else. */
	public static @Nullable Pickaxe of(Setting setting) {
		if (setting.page == Setting.Page.ABILITIES) {
			for (Pickaxe pickaxe : values()) {
				if (pickaxe.sections.contains(setting.section)) {
					return pickaxe;
				}
			}
		}

		return null;
	}
}
