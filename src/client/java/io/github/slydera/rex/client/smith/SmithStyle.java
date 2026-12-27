package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;

/** What the blacksmith's menus add to {@link DarkStyle}: the orange light of a forge. */
final class SmithStyle {
	static final int EMBER = 0xFFFF8F33;
	private static final DarkStyle.Light FORGE = new DarkStyle.Light(0xFF6A1E, 0xFFA040, 0xFFC46B, 0xFF4A12);

	/** Small pictures, a letter for each pixel. */
	static final String[] PIN = {
			".#####.",
			"..###..",
			"..###..",
			"..###..",
			".#####.",
			"#######",
			"...#...",
			"...#...",
			"...#..."};
	static final String[] LOCK = {
			"..###..",
			".#...#.",
			".#...#.",
			"#######",
			"###.###",
			"###.###",
			"#######"};

	private SmithStyle() {
	}

	/** With the font of the mod. @param key without {@code gui.rex.smith.} */
	static MutableComponent text(String key, Object... args) {
		return RexStyle.translated("smith." + key, args);
	}

	/** The window of a menu. The light at its bottom breathes, and sparks rise from it. */
	static void window(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		DarkStyle.window(graphics, x, y, width, height, FORGE);
	}

	static void play(SoundEvent sound, float pitch, float volume) {
		if (Option.SOUND_SMITH.isOn()) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
		}
	}
}
