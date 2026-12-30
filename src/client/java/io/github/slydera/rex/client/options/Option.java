package io.github.slydera.rex.client.options;

import java.util.List;
import java.util.Locale;

import io.github.slydera.rex.client.AutoWalk;
import io.github.slydera.rex.client.index.OreIndexKey;
import io.github.slydera.rex.client.smith.PinnedRecipe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * Every switch in {@code /rex settings}, in the order in which it is shown. Those with a {@link Setting} are up to the server,
 * which also has to list them in {@code PlayerChoices}. The others only change this game. A new one needs a line here, the
 * texts {@code option.rex.<id>} and {@code option.rex.<id>.about}, and {@link #isOn} where it matters.
 */
public enum Option {
	ISLAND_FAST(Page.GAMEPLAY, Settings.ISLAND_FAST),
	ISLAND_JUMPS(Page.GAMEPLAY, Settings.ISLAND_JUMPS),
	SMITH_WELCOME(Page.GAMEPLAY),
	GEAR_WELCOME(Page.GAMEPLAY),
	/** Only its key. */
	ORE_INDEX(Page.GAMEPLAY),

	TOGGLE_MINING(Page.MINING, false),
	AUTO_WALK(Page.MINING, false),
	TUNNEL(Page.MINING, Settings.TUNNEL),

	MUSIC(Page.SOUNDS),
	SOUND_BLOCKS(Page.SOUNDS),
	SOUND_STEPS(Page.SOUNDS),
	SOUND_ABILITIES(Page.SOUNDS, Settings.SOUND_ABILITIES),
	SOUND_EXPERIENCE(Page.SOUNDS),
	SOUND_UNCOVERED(Page.SOUNDS, Settings.SOUND_UNCOVERED),
	SOUND_MINED(Page.SOUNDS, Settings.SOUND_MINED),
	SOUND_CAVES(Page.SOUNDS, Settings.SOUND_CAVES),
	SOUND_JUMP(Page.SOUNDS, Settings.SOUND_JUMP),
	SOUND_RESET(Page.SOUNDS, Settings.RESET_BEEP),
	SOUND_WELCOME(Page.SOUNDS, Settings.SOUND_WELCOME),
	SOUND_BOARD(Page.SOUNDS, Settings.SOUND_BOARD),
	SOUND_GATES(Page.SOUNDS, Settings.SOUND_GATES),
	SOUND_SMITH(Page.SOUNDS, Settings.SOUND_SMITH),
	SOUND_GEAR(Page.SOUNDS, Settings.SOUND_GEAR),
	SOUND_NIGHT_VISION(Page.SOUNDS),
	SOUND_BACKPACK(Page.SOUNDS),

	BLOCK_PARTICLES(Page.VISUALS),
	SWING(Page.VISUALS),
	PINNED_RECIPE(Page.VISUALS),
	GEAR_TRAIL(Page.VISUALS),
	ORE_EFFECTS(Page.VISUALS),
	PICKUPS(Page.VISUALS),
	BLOCK_NAMES(Page.VISUALS),
	MINE_PANEL(Page.VISUALS),
	CHARGE_CIRCLE(Page.VISUALS),

	CHAT_CAVES(Page.CHAT, Settings.CAVE_MESSAGES),
	CHAT_SURREAL(Page.CHAT, Settings.TELL_SURREAL),
	CHAT_MYTHIC(Page.CHAT, Settings.TELL_MYTHIC);

	public enum Page {
		GAMEPLAY, MINING, SOUNDS, VISUALS, CHAT;

		public final String id = this.name().toLowerCase(Locale.ROOT);
	}

	public final String id = this.name().toLowerCase(Locale.ROOT);
	public final Page page;
	/** Null if it only changes this game. */
	public final @Nullable Setting setting;
	/** Whether it is on until the player chooses. */
	public final boolean normal;
	/** Only for those without a setting. */
	private boolean on;

	Option(Page page) {
		this(page, true);
	}

	Option(Page page, boolean normal) {
		this(page, null, normal);
	}

	Option(Page page, Setting setting) {
		this(page, setting, true);
	}

	Option(Page page, @Nullable Setting setting, boolean normal) {
		this.page = page;
		this.setting = setting;
		this.normal = normal;
		this.on = normal;
	}

	/** The keys that go with it, which the row also shows and changes. */
	public List<KeyMapping> keys() {
		return switch (this) {
			case ORE_INDEX -> List.of(OreIndexKey.KEY);
			case AUTO_WALK -> List.of(AutoWalk.KEY);
			case PINNED_RECIPE -> List.of(PinnedRecipe.PREVIOUS, PinnedRecipe.NEXT);
			default -> List.of();
		};
	}

	/** Whether there is anything to turn on and off, and not only a key to choose. */
	public boolean hasSwitch() {
		return this != ORE_INDEX;
	}

	/** What holds right now. */
	public boolean isOn() {
		return this.setting == null ? this.on : RexSettings.shown().on(this.setting);
	}

	/** Only shows it. {@link PlayerOptions#choose} also keeps it and tells the server. */
	void show(boolean on) {
		if (this.setting == null) {
			this.on = on;
		} else {
			RexSettings.show(this.setting, on);
		}
	}

	public MutableComponent displayName() {
		return Component.translatable("option.rex." + this.id);
	}

	public MutableComponent about() {
		return Component.translatable("option.rex." + this.id + ".about");
	}
}
