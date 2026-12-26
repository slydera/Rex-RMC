package io.github.slydera.rex.client.panel;

import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Setting.Kind;
import net.minecraft.util.Mth;

/**
 * Where on its slider a value is. What is normal is always in the middle, and more to the right means that more happens:
 * for rarities the numbers get smaller there. The sliders stop at sensible values. Anything else can be typed.
 */
final class Slider {
	private static final double MIDDLE = 0.5;
	/** So close to the middle, it snaps to it. */
	private static final double SNAP = 0.03;
	/** Further left than this, something with a rarity never happens. */
	private static final double NEVER = 0.03;
	private static final double RARITY_RANGE = 100.0;
	private static final double RANGE = 20.0;
	/** From here on, the right half goes up in ever larger steps. */
	private static final double LOGARITHMIC = 4.0;

	private Slider() {
	}

	static double value(Setting setting, double place) {
		if (Math.abs(place - MIDDLE) < SNAP) {
			return setting.normal;
		}

		boolean right = place > MIDDLE;
		// From the middle outwards
		double way = Math.min(1.0, (Math.abs(place - MIDDLE) - SNAP) / (MIDDLE - SNAP));

		if (setting.kind == Kind.RARITY) {
			return place <= NEVER ? 0.0 : round(setting, setting.normal * Math.pow(end(setting, right) / setting.normal, way));
		}

		double end = end(setting, right);
		return round(setting, isLogarithmic(setting, right) ? setting.normal * Math.pow(end / setting.normal, way) : Mth.lerp(way, setting.normal, end));
	}

	static double place(Setting setting, double value) {
		if (value == setting.normal) {
			return MIDDLE;
		}

		if (setting.kind == Kind.RARITY && value <= 0.0) {
			return 0.0;
		}

		boolean right = setting.kind == Kind.RARITY ? value < setting.normal : value > setting.normal;
		double end = end(setting, right);
		double way = end == setting.normal ? 1.0
				: setting.kind == Kind.RARITY || isLogarithmic(setting, right) ? Math.log(value / setting.normal) / Math.log(end / setting.normal)
				: (value - setting.normal) / (end - setting.normal);
		double away = SNAP + Mth.clamp(way, 0.0, 1.0) * (MIDDLE - SNAP);
		return right ? MIDDLE + away : MIDDLE - away;
	}

	private static double end(Setting setting, boolean right) {
		if (setting.kind == Kind.RARITY) {
			return right ? Math.max(1.0, setting.normal / RARITY_RANGE) : Math.min(setting.max, setting.normal * RARITY_RANGE);
		}

		return !right ? setting.min : setting.normal <= 0.0 ? setting.max : Math.min(setting.max, setting.normal * RANGE);
	}

	private static boolean isLogarithmic(Setting setting, boolean right) {
		return right && setting.normal > 0.0 && end(setting, true) / setting.normal > LOGARITHMIC;
	}

	/** To two digits, as nobody wants 1 in 48,317. */
	private static double round(Setting setting, double value) {
		double size = value <= 0.0 ? 1.0 : Math.pow(10.0, Math.floor(Math.log10(value)) - 1.0);
		return setting.clamp(Math.round(value / size) * size);
	}
}
