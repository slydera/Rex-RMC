package io.github.slydera.rex.client.pickaxes;

import java.util.List;
import java.util.function.Function;

import io.github.slydera.rex.Chaotization;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * What the pickaxes menu says about a pickaxe. Its texts are {@code pickaxe.rex.<id>.about} and {@code pickaxe.rex.<id>.get},
 * and {@code ability.rex.<id>} and {@code ability.rex.<id>.about} for each ability. All numbers come from the settings, so they
 * are what really holds for the player.
 *
 * @param rgb   the colour of the light around it
 * @param luck  its own, which multiplies with that of each ability
 * @param rate  how much more often its abilities go off, or null if none of them needs luck
 */
public record PickaxePage(Pickaxe pickaxe, int rgb, Setting luck, @Nullable Setting rate, List<Power> powers) {
	/**
	 * An ability.
	 *
	 * @param rgb     of the edge of its card
	 * @param when    what sets it off
	 * @param numbers what goes into its description, in this order
	 */
	public record Power(String id, int rgb, When when, Luck luck, AbilityModels.Model model, List<Function<SettingValues, Component>> numbers) {
		public Component displayName() {
			return Component.translatable("ability.rex." + this.id);
		}

		public Component about(SettingValues values) {
			return Component.translatable("ability.rex." + this.id + ".about", this.numbers.stream().map(number -> number.apply(values)).toArray());
		}
	}

	/** What sets an ability off. */
	public sealed interface When {
	}

	/** Each mined block can, with this rarity. */
	public record Mining(Setting rarity) implements When {
	}

	/** Every so many times that another ability goes off. */
	public record Every(Setting times, String key) implements When {
	}

	/** Every single block does. */
	public record Always() implements When {
	}

	/** The player does, once it is charged. */
	public record Key(String key) implements When {
	}

	/** @param best whether it is only that high at best */
	public record Luck(Setting setting, boolean best) {
		static final Luck NONE = new Luck(null, false);
	}

	/** There is no default, so that a new pickaxe can't be forgotten here. */
	public static PickaxePage of(Pickaxe pickaxe) {
		return switch (pickaxe) {
			case PRISM_OF_CHAOS -> new PickaxePage(pickaxe, 0x9B5CFF, Settings.PICKAXE_LUCK, Settings.ABILITY_RATE, List.of(
					new Power("refraction", 0x3BA7FF, new Mining(Settings.REFRACTION_CHANCE), new Luck(Settings.REFRACTION_LUCK, false), AbilityModels.REFRACTION,
							List.of(shown(Settings.REFRACTION_BOUNCES))),
					new Power("shotgun", 0xFF9A2E, new Mining(Settings.SHOTGUN_CHANCE), new Luck(Settings.SHOTGUN_LUCK, false), AbilityModels.SHOTGUN,
							List.of(number(Settings.SHOTGUN_TIME))),
					new Power("prism_beam", 0xFFE93B, new Every(Settings.BEAM_EVERY, "shotguns"), new Luck(Settings.BEAM_LUCK, false), AbilityModels.BEAM,
							List.of(shown(Settings.BEAM_LENGTH))),
					new Power("burst", 0x4BFF5C, new Mining(Settings.BURST_CHANCE), new Luck(Settings.BURST_LUCK, true), AbilityModels.BURST,
							List.of(shown(Settings.BURST_ORBS), number(Settings.BURST_TIME))),
					new Power("pyramid", 0xB45CFF, new Mining(Settings.PYRAMID_CHANCE), new Luck(Settings.PYRAMID_LUCK, false), AbilityModels.PYRAMID,
							List.of(shown(Settings.PYRAMID_HEIGHT), values -> RexStyle.text(Setting.number(values.whole(Settings.PYRAMID_BASE) / 2 * 2 + 1)))),
					new Power("chaotization", 0xFF4BD8, new Key(Chaotization.KEY), Luck.NONE, AbilityModels.CHAOTIZATION,
							List.of(shown(Settings.CHARGE_MIN), shown(Settings.CHARGE_MAX), values -> Component.keybind(Chaotization.KEY), number(Settings.CHAOS_MIN),
									number(Settings.CHAOS_MAX), number(Settings.CHAOS_SPEED), shown(Settings.CHAOS_EXTRA)))));
			case STONE_RAVAGER -> new PickaxePage(pickaxe, 0x6F7FB0, Settings.RAVAGER_LUCK, null, List.of(
					new Power("tunnel", 0x8FA3D8, new Always(), Luck.NONE, AbilityModels.TUNNEL, List.of())));
		};
	}

	/** What operators change how fast the pickaxe is with, or null if they can't. */
	public static @Nullable Setting speed(Pickaxe pickaxe) {
		return switch (pickaxe) {
			case PRISM_OF_CHAOS -> null;
			case STONE_RAVAGER -> Settings.RAVAGER_SPEED;
		};
	}

	/** With its unit, as in the admin panel. */
	private static Function<SettingValues, Component> shown(Setting setting) {
		return values -> setting.format(values.get(setting));
	}

	/** Without it. */
	private static Function<SettingValues, Component> number(Setting setting) {
		return values -> Component.literal(Setting.number(values.get(setting)));
	}

	/** How likely a block that is mined by hand sets this ability off, from 0 to 1. */
	double chance(Mining mining, SettingValues values) {
		return Math.min(1.0, values.chance(mining.rarity) * (this.rate == null ? 1.0 : values.get(this.rate)));
	}

	/** When the ability goes off, as short text. */
	public Component when(When when, SettingValues values) {
		return switch (when) {
			case Mining mining -> {
				double chance = this.chance(mining, values);
				yield chance > 0.0 ? Component.translatable("gui.rex.pickaxes.proc", rarity(chance)) : rarity(chance);
			}
			case Every every -> values.on(every.times())
					? Component.translatable("gui.rex.pickaxes.every." + every.key(), every.times().format(values.get(every.times())))
					: Component.translatable("gui.rex.panel.value.never");
			case Always always -> Component.translatable("gui.rex.pickaxes.always");
			case Key key -> Component.translatable("gui.rex.pickaxes.press", Component.keybind(key.key()));
		};
	}

	private static Component rarity(double chance) {
		if (chance <= 0.0) {
			return Component.translatable("gui.rex.panel.value.never");
		}

		double blocks = 1.0 / chance;
		return Component.translatable("gui.rex.panel.value.rarity", Setting.number(Math.round(blocks * 10.0) / 10.0));
	}
}
