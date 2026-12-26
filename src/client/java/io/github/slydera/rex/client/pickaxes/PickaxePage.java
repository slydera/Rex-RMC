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

/**
 * What the pickaxes menu says about a pickaxe. Its texts are {@code pickaxe.rex.<id>.about} and {@code pickaxe.rex.<id>.get},
 * and {@code ability.rex.<id>} and {@code ability.rex.<id>.about} for each ability. All numbers come from the settings, so they
 * are what really holds for the player.
 *
 * @param rgb   the colour of the light around it
 * @param luck  its own, which multiplies with that of each ability
 * @param rate  how much more often its abilities go off
 * @param reach how far it mines, compared with other tools
 */
record PickaxePage(Pickaxe pickaxe, int rgb, Setting luck, Setting rate, Setting reach, List<Power> powers) {
	/**
	 * An ability.
	 *
	 * @param rgb     of the edge of its card
	 * @param when    what sets it off
	 * @param numbers what goes into its description, in this order
	 */
	record Power(String id, int rgb, When when, Luck luck, AbilityModels.Model model, List<Function<SettingValues, Component>> numbers) {
		Component displayName() {
			return Component.translatable("ability.rex." + this.id);
		}

		Component about(SettingValues values) {
			return Component.translatable("ability.rex." + this.id + ".about", this.numbers.stream().map(number -> number.apply(values)).toArray());
		}
	}

	/** What sets an ability off. */
	sealed interface When {
	}

	/** Each mined block can, with this rarity. */
	record Mining(Setting rarity) implements When {
	}

	/** Every so many times that another ability goes off. */
	record Every(Setting times, String key) implements When {
	}

	/** The player does, once it is charged. */
	record Key(String key) implements When {
	}

	/** @param best whether it is only that high at best */
	record Luck(Setting setting, boolean best) {
		static final Luck NONE = new Luck(null, false);
	}

	/** There is no default, so that a new pickaxe can't be forgotten here. */
	static PickaxePage of(Pickaxe pickaxe) {
		return switch (pickaxe) {
			case PRISM_OF_CHAOS -> new PickaxePage(pickaxe, 0x9B5CFF, Settings.PICKAXE_LUCK, Settings.ABILITY_RATE, Settings.PICKAXE_REACH, List.of(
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
		return Math.min(1.0, values.chance(mining.rarity) * values.get(this.rate));
	}

	/** The same for any of them. Each ability has its own chance, so several can go off at once. */
	double chance(SettingValues values) {
		double none = 1.0;

		for (Power power : this.powers) {
			if (power.when instanceof Mining mining) {
				none *= 1.0 - this.chance(mining, values);
			}
		}

		return 1.0 - none;
	}
}
