package io.github.slydera.rex.client.smith;

import java.util.function.Supplier;

import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ui.DarkButton;
import io.github.slydera.rex.client.ui.DarkStyle;
import io.github.slydera.rex.client.ui.RexStyle;
import io.github.slydera.rex.smith.Shop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** What the menus of a shop add to {@link DarkStyle}: the orange light of a forge, or the cold one of a turbine. */
enum ShopLook {
	SMITH(Shop.SMITH, 0xFFFF8F33, new DarkStyle.Light(0xFF6A1E, 0xFFA040, 0xFFC46B, 0xFF4A12), Option.SMITH_WELCOME, Option.SOUND_SMITH, SoundEvents.CAMPFIRE_CRACKLE, SoundEvents.FIRECHARGE_USE, 0.0),
	GEAR(Shop.GEAR, 0xFF37E0D2, new DarkStyle.Light(0x12A9B8, 0x4FF0E0, 0xA6FFF2, 0x1477A8), Option.GEAR_WELCOME, Option.SOUND_GEAR, SoundEvents.BREEZE_IDLE_GROUND, SoundEvents.BREEZE_JUMP, 0.24);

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

	/** From the orange of a forge to teal, as a part of the whole circle. */
	private static final float TO_TEAL = 0.405F;

	final Shop shop;
	/** What is chosen, lit or important. */
	final int accent;
	private final DarkStyle.Light light;
	/** For the menu that opens at the door. */
	final Option welcome;
	private final Option sound;
	/** When a player walks in, and when they press Craft. */
	final SoundEvent hello;
	final SoundEvent begin;
	/** How many blocks the face of the shopkeeper is higher than the blacksmith's. */
	final double tall;

	ShopLook(Shop shop, int accent, DarkStyle.Light light, Option welcome, Option sound, SoundEvent hello, SoundEvent begin, double tall) {
		this.shop = shop;
		this.accent = accent;
		this.light = light;
		this.welcome = welcome;
		this.sound = sound;
		this.hello = hello;
		this.begin = begin;
		this.tall = tall;
	}

	static ShopLook of(Shop shop) {
		return shop == Shop.SMITH ? SMITH : GEAR;
	}

	/** The same tone in the colour of this shop. @param forge how it is at the blacksmith's, which may have an alpha */
	int tone(int forge) {
		if (this == SMITH) {
			return forge;
		}

		float red = ARGB.red(forge) / 255.0F;
		float green = ARGB.green(forge) / 255.0F;
		float blue = ARGB.blue(forge) / 255.0F;
		float most = Math.max(red, Math.max(green, blue));
		float range = most - Math.min(red, Math.min(green, blue));

		if (range <= 0.0F) {
			return forge;
		}

		float hue = most == red ? (green - blue) / range : most == green ? 2.0F + (blue - red) / range : 4.0F + (red - green) / range;
		return forge & 0xFF000000 | Mth.hsvToRgb(Mth.positiveModulo(hue / 6.0F + TO_TEAL, 1.0F), range / most, most) & 0xFFFFFF;
	}

	/** With the font of the mod. Whatever a shop has no words of its own for is as at the blacksmith's. @param key without {@code gui.rex.<shop>.} */
	MutableComponent text(String key, Object... args) {
		return RexStyle.translated((Language.getInstance().has("gui.rex." + this.shop.id + "." + key) ? this.shop.id : SMITH.shop.id) + "." + key, args);
	}

	/** The window of a menu. The light at its bottom breathes, and sparks rise from it. */
	void window(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		DarkStyle.window(graphics, x, y, width, height, this.light);
	}

	/** Lit by the light of this shop. */
	DarkButton button(int x, int y, int width, int height, Supplier<Component> label, Runnable action) {
		return new DarkButton(x, y, width, height, label, action).accent(this.accent);
	}

	/** The wide light behind something. */
	int glow() {
		return this.light.glow();
	}

	void play(SoundEvent sound, float pitch, float volume) {
		if (this.sound.isOn()) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
		}
	}

	boolean sounds() {
		return this.sound.isOn();
	}
}
