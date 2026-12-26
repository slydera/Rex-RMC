package io.github.slydera.rex.client.backpack;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ui.RexStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** What only the backpack needs on top of {@link RexStyle}: its texts, tiers and icon. */
final class BackpackStyle {
	private static final Identifier ICON = RexMod.id("textures/gui/backpack/icon.png");

	private BackpackStyle() {
	}

	static MutableComponent translated(String key, Object... args) {
		return RexStyle.translated("backpack." + key, args);
	}

	static Component tierName(OreTier tier) {
		return translated("tier." + tier.id);
	}

	/** "Rare, 1 in 2,500", or only the tier of what isn't an ore of the mines. */
	static Component tierAndRarity(BackpackList.Row row) {
		return row.rarity() == null ? tierName(row.tier()) : translated("tier_and_rarity", tierName(row.tier()), row.rarity());
	}

	/** The tier's colour, light enough to read on a dark row. */
	static int textColor(OreTier tier) {
		int color = ARGB.opaque(tier.rgb);
		return tier == OreTier.MASTER || tier == OreTier.TRANSCENDENT || tier == OreTier.UNCOMMON ? ARGB.srgbLerp(0.45F, color, RexStyle.WHITE) : color;
	}

	static void icon(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, ICON, x, y, 0.0F, 0.0F, 16, 16, 16, 16);
	}
}
