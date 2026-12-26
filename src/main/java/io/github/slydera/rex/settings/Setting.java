package io.github.slydera.rex.settings;

import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

/** One number of the mod that operators can change while the game runs. They are all listed in {@link Settings}. */
public final class Setting {
	public enum Kind {
		/** 1 in this many, or never if 0. */
		RARITY,
		/** This many times as much. */
		TIMES,
		NUMBER,
		DECIMAL,
		/** From 0 to 1. */
		PERCENT,
		SECONDS,
		/** 0 or 1. */
		SWITCH;

		public boolean isWhole() {
			return this == RARITY || this == NUMBER || this == SWITCH;
		}
	}

	/** Where the admin panel shows it. */
	public enum Page {
		ABILITIES, ORES, CAVES, MINE;

		public final String id = this.name().toLowerCase(Locale.ROOT);
	}

	/** Its name in saves and in the language file. */
	public final String id;
	public final Page page;
	/** The heading that it is listed under. */
	public final String section;
	public final Kind kind;
	/** What it is as long as nobody changes it. */
	public final double normal;
	public final double min;
	public final double max;
	/** Whether it can differ between players. */
	public final boolean personal;
	/** Its place in {@link Settings#ALL}. */
	final int index;
	private final MutableComponent name;

	Setting(String id, Page page, String section, Kind kind, double normal, double min, double max, boolean personal, int index, MutableComponent name) {
		this.id = id;
		this.page = page;
		this.section = section;
		this.kind = kind;
		this.normal = normal;
		this.min = min;
		this.max = max;
		this.personal = personal;
		this.index = index;
		this.name = name;
	}

	public MutableComponent name() {
		return this.name.copy();
	}

	/** The nearest value that it can have. */
	public double clamp(double value) {
		if (Double.isNaN(value)) {
			return this.normal;
		}

		double clamped = Mth.clamp(value, this.min, this.max);
		// Four digits are more than the panel shows, and hide what is left over from calculating
		return this.kind.isWhole() ? Math.round(clamped) : Math.round(clamped * 10_000.0) / 10_000.0;
	}

	/** For people: "1 in 1,000", "x1.5", "26%" and so on. */
	public Component format(double value) {
		return switch (this.kind) {
			case RARITY -> value <= 0.0 ? Component.translatable("gui.rex.panel.value.never") : Component.translatable("gui.rex.panel.value.rarity", number(value));
			case TIMES -> Component.translatable("gui.rex.panel.value.times", number(value));
			case PERCENT -> Component.translatable("gui.rex.panel.value.percent", number(value * 100.0));
			case SECONDS -> Component.translatable("gui.rex.panel.value.seconds", number(value));
			case SWITCH -> Component.translatable(value > 0.0 ? "gui.rex.panel.value.on" : "gui.rex.panel.value.off");
			case NUMBER, DECIMAL -> Component.literal(number(value));
		};
	}

	/** With as many decimals as it needs, but no more than two. */
	public static String number(double value) {
		String text = String.format(Locale.ROOT, "%,.2f", value);
		return text.endsWith("00") ? text.substring(0, text.length() - 3) : text.endsWith("0") ? text.substring(0, text.length() - 1) : text;
	}

	@Override
	public String toString() {
		return this.id;
	}
}
