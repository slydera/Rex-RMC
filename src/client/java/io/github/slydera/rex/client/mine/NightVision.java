package io.github.slydera.rex.client.mine;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.ChaotizeKey;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.mine.MineWorld;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

/**
 * Night vision that players switch on with a key and that ends when they leave the mine world. It is not the effect of the
 * potion: that one is darker than the glow of the mines, and obsidian would stay black.
 */
public final class NightVision {
	public static final Identifier POST_EFFECT = RexMod.id("night_vision");
	static final KeyMapping KEY = new KeyMapping("key.rex.night_vision", InputConstants.Type.KEYBOARD, InputConstants.KEY_N, ChaotizeKey.CATEGORY);
	private static boolean on;
	private static long switchedAt = Long.MIN_VALUE / 2;

	private NightVision() {
	}

	static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(NightVision::tick);
	}

	public static boolean isOn() {
		return on;
	}

	/** How long ago the player pressed the key, in milliseconds. */
	static long sinceSwitched() {
		return Util.getMillis() - switchedAt;
	}

	private static void tick(Minecraft client) {
		boolean pressed = false;

		while (KEY.consumeClick()) {
			pressed = true;
		}

		if (client.level == null || MineWorld.of(client.level) == null) {
			on = false;
		} else if (pressed && client.gui.screen() == null) {
			on = !on;
			switchedAt = Util.getMillis();

			if (Option.SOUND_NIGHT_VISION.isOn()) {
				client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, on ? 1.4F : 0.8F));
			}
		}
	}
}
