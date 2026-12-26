package io.github.slydera.rex.client.options;

import java.util.Locale;

import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Setting;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

/**
 * Every switch in {@code /rex settings}, in the order in which it is shown. Those with a {@link Setting} are up to the server,
 * which also has to list them in {@code PlayerChoices}. The others only change this game. A new one needs a line here, the
 * texts {@code option.rex.<id>} and {@code option.rex.<id>.about}, and {@link #isOn} where it matters.
 */
public enum Option {
	TUNNEL(Page.GAMEPLAY, Settings.TUNNEL),
	ISLAND_FAST(Page.GAMEPLAY, Settings.ISLAND_FAST),
	ISLAND_JUMPS(Page.GAMEPLAY, Settings.ISLAND_JUMPS),

	SOUND_BLOCKS(Page.SOUNDS),
	SOUND_ABILITIES(Page.SOUNDS, Settings.SOUND_ABILITIES),
	SOUND_EXPERIENCE(Page.SOUNDS),
	SOUND_UNCOVERED(Page.SOUNDS, Settings.SOUND_UNCOVERED),
	SOUND_MINED(Page.SOUNDS, Settings.SOUND_MINED),
	SOUND_CAVES(Page.SOUNDS, Settings.SOUND_CAVES),
	SOUND_JUMP(Page.SOUNDS, Settings.SOUND_JUMP),
	SOUND_RESET(Page.SOUNDS, Settings.RESET_BEEP),
	SOUND_WELCOME(Page.SOUNDS, Settings.SOUND_WELCOME),
	SOUND_GATES(Page.SOUNDS, Settings.SOUND_GATES),
	SOUND_NIGHT_VISION(Page.SOUNDS),
	SOUND_BACKPACK(Page.SOUNDS),

	BLOCK_PARTICLES(Page.VISUALS),
	ORE_EFFECTS(Page.VISUALS),
	PICKUPS(Page.VISUALS),
	BLOCK_NAMES(Page.VISUALS),
	MINE_PANEL(Page.VISUALS),
	CHARGE_CIRCLE(Page.VISUALS),

	CHAT_CAVES(Page.CHAT, Settings.CAVE_MESSAGES),
	CHAT_SURREAL(Page.CHAT, Settings.TELL_SURREAL),
	CHAT_MYTHIC(Page.CHAT, Settings.TELL_MYTHIC);

	public enum Page {
		GAMEPLAY, SOUNDS, VISUALS, CHAT;

		public final String id = this.name().toLowerCase(Locale.ROOT);
	}

	public final String id = this.name().toLowerCase(Locale.ROOT);
	public final Page page;
	/** Null if it only changes this game. */
	public final @Nullable Setting setting;
	/** Only for those without a setting. */
	private boolean on = true;

	Option(Page page) {
		this(page, null);
	}

	Option(Page page, @Nullable Setting setting) {
		this.page = page;
		this.setting = setting;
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
