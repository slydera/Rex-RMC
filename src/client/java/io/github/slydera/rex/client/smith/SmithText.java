package io.github.slydera.rex.client.smith;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import io.github.slydera.rex.smith.PickaxeRecipe;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.ARGB;

/**
 * What the blacksmith says, from the language file, with the words that matter in colour: {@code {World Tree|tree}} is a word
 * and its colour, {@code {@chalcedony}} the name of a material in the colour of its tier, and {@code {%luck}} how many percent
 * of their luck a player loses with the Stone Ravager, if an operator wants that.
 */
final class SmithText {
	static final int EMBER = 0xFF9A3C;
	private static final Map<String, Integer> COLORS = Map.of("name", 0xFFC45A, "tree", 0x86DB63, "fire", EMBER, "bad", 0xFF6B5E, "rock", 0xB9C3CC);
	private static final Pattern MARK = Pattern.compile("\\{([^{}]+)}");

	private SmithText() {
	}

	/** The Stone Ravager brings luck, unless an operator has changed that. Then there may be other words. */
	static String fitting(String key) {
		return luck() < 1.0 && exists(key + ".unlucky") ? key + ".unlucky" : key;
	}

	/** @param key without {@code talk.rex.smith.} */
	static boolean exists(String key) {
		return Language.getInstance().has("talk.rex.smith." + key);
	}

	/** @param key without {@code talk.rex.smith.} */
	static MutableComponent line(String key) {
		String text = Language.getInstance().getOrDefault("talk.rex.smith." + key);
		MutableComponent line = RexStyle.text("");
		Matcher marks = MARK.matcher(text);
		int end = 0;

		while (marks.find()) {
			line.append(text.substring(end, marks.start())).append(mark(marks.group(1)));
			end = marks.end();
		}

		return line.append(text.substring(end));
	}

	private static Component mark(String mark) {
		if (mark.equals("%luck")) {
			return Component.literal(Math.round((1.0 - luck()) * 100.0) + "%").withColor(COLORS.get("bad"));
		} else if (mark.startsWith("@")) {
			return PickaxeRecipe.ALL.stream().flatMap(recipe -> recipe.materials().stream()).filter(material -> material.id().equals(mark.substring(1))).findFirst()
					.map(material -> material.displayName().withColor(bright(material.tier().rgb)))
					.orElseGet(() -> Component.literal(mark));
		}

		int split = mark.indexOf('|');
		return split < 0 ? Component.literal(mark).withColor(COLORS.get("name"))
				: Component.literal(mark.substring(0, split)).withColor(COLORS.getOrDefault(mark.substring(split + 1), 0xFFFFFF));
	}

	/** An operator can change it. */
	static double luck() {
		return RexSettings.shown().get(Settings.RAVAGER_LUCK);
	}

	/** Dark colours of tiers can't be read on black. */
	private static int bright(int rgb) {
		float light = (0.3F * (rgb >> 16 & 0xFF) + 0.59F * (rgb >> 8 & 0xFF) + 0.11F * (rgb & 0xFF)) / 255.0F;
		return ARGB.srgbLerp(Math.max(0.0F, 0.62F - light) * 0.95F, rgb, 0xFFFFFF) & 0xFFFFFF;
	}
}
