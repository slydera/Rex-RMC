package io.github.slydera.rex.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ui.Popup;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** With {@link Option#AUTO_WALK}, a key makes the player sprint forward until it is pressed again. */
public final class AutoWalk {
	/** Minecraft has the quick actions on G too, but they are empty unless a server or data pack fills them. */
	public static final KeyMapping KEY = new KeyMapping("key.rex.auto_walk", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, ChaotizeKey.CATEGORY);
	private static boolean walking;
	private static boolean wasDown;

	private AutoWalk() {
	}

	static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
	}

	/** Whether Minecraft should think that the keys to walk and to sprint are held. */
	public static boolean isWalking() {
		return walking;
	}

	static void startTick(boolean undisturbed) {
		if (walking && !(undisturbed && Option.AUTO_WALK.isOn())) {
			set(false);
		}
	}

	static void endTick(Minecraft client) {
		boolean clicked = false;

		while (KEY.consumeClick()) {
			clicked = true;
		}

		// A held key keeps clicking, so only the first click counts
		if (clicked && !wasDown && client.player != null && client.player.isAlive() && !client.player.isSpectator() && Option.AUTO_WALK.isOn()) {
			set(!walking);
		}

		wasDown = KEY.isDown();
	}

	private static void set(boolean on) {
		walking = on;
		Popup.show(KEY, on ? "auto_walk.on" : "auto_walk.off", on);
	}
}
