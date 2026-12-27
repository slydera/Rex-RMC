package io.github.slydera.rex.client.mine;

import io.github.slydera.rex.RexMod;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/**
 * The font of the Teleportation Board: the one of our screens, but drawn ahead at several sizes. The one that fits best how
 * large the letters are on the player's screen keeps them crisp up close and calm from afar.
 */
public final class BoardFont {
	private static final Identifier FOLDER = RexMod.id("board/");
	/** From {@code assets/rex/font/board}: how many pixels the letters have for each of their {@link #SIZE}. */
	private static final int[] SHARPNESS = {2, 4, 8};
	/** The height of a line in the font's own measure, and where the middle of its capital letters is. */
	static final float SIZE = 9.0F;
	static final float MIDDLE = 3.85F;

	private BoardFont() {
	}

	/** Whether the texture of letters with this name is ours. */
	public static boolean owns(String texture) {
		return texture.startsWith(FOLDER.toString());
	}

	/** @param pixels how high a line is on the screen */
	static Component styled(String text, float pixels, boolean italic) {
		int sharpness = SHARPNESS[0];

		for (int i = 1; i < SHARPNESS.length && sharpness * SIZE < pixels * 0.9F; i++) {
			sharpness = SHARPNESS[i];
		}

		return Component.literal(text).withStyle(Style.EMPTY.withFont(new FontDescription.Resource(FOLDER.withSuffix(String.valueOf(sharpness)))).withItalic(italic));
	}
}
