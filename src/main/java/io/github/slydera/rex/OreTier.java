package io.github.slydera.rex;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * The rarity tiers of REx: Reincarnated, from common to rare, with the colours of its wiki. Nothing is above
 * Mythic yet, those tiers are for later. Which item is in which tier is set by the item tags {@code rex:tier/<name>}.
 */
public enum OreTier {
	LAYER("layer", 0x8F8F8F),
	/** Also everything without a tag. */
	COMMON("common", 0xC1C1C1),
	UNCOMMON("uncommon", 0xFF2626),
	RARE("rare", 0xFF8001),
	MASTER("master", 0x9A00E6),
	SURREAL("surreal", 0x1DD7A9),
	MYTHIC("mythic", 0xFF00EB),
	EXOTIC("exotic", 0xF6C940),
	EXQUISITE("exquisite", 0x56C365),
	TRANSCENDENT("transcendent", 0x0080FF),
	ENIGMATIC("enigmatic", 0xCDF600);

	private static final OreTier[] RAREST_FIRST = values().clone();

	static {
		for (int i = 0; i < RAREST_FIRST.length; i++) {
			RAREST_FIRST[i] = values()[RAREST_FIRST.length - 1 - i];
		}
	}

	public final String id;
	public final int rgb;
	public final TagKey<Item> tag;

	OreTier(String id, int rgb) {
		this.id = id;
		this.rgb = rgb;
		this.tag = TagKey.create(Registries.ITEM, RexMod.id("tier/" + id));
	}

	public MutableComponent displayName() {
		return Component.translatable("gui.rex.backpack.tier." + this.id);
	}

	/** Whether a tag names the item. The others are common too, but have nothing to do with ores. */
	@SuppressWarnings("deprecation")
	public static boolean isListed(Item item) {
		return of(item) != COMMON || item.builtInRegistryHolder().is(COMMON.tag);
	}

	/** The rarest tier that lists the item. */
	@SuppressWarnings("deprecation")
	public static OreTier of(Item item) {
		for (OreTier tier : RAREST_FIRST) {
			if (item.builtInRegistryHolder().is(tier.tag)) {
				return tier;
			}
		}

		return COMMON;
	}
}
