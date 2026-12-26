package io.github.slydera.rex.client.options;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.ChaotizeKey;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

/** Opens the settings like {@code /rex settings}, and closes them again. */
public final class OptionsKey {
	public static final KeyMapping KEY = new KeyMapping("key.rex.settings", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, ChaotizeKey.CATEGORY);
	private static boolean usedByNarrator;

	private OptionsKey() {
	}

	static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(OptionsKey::tick);
	}

	/** Ctrl+B switches Minecraft's narrator, and then does nothing else until the next tick. */
	public static void useForNarrator() {
		usedByNarrator = true;
	}

	static boolean closes(KeyEvent event) {
		return KEY.matches(event) && !usedByNarrator;
	}

	private static void tick(Minecraft client) {
		boolean pressed = false;

		while (KEY.consumeClick()) {
			pressed = true;
		}

		if (pressed && !usedByNarrator && client.player != null && client.gui.screen() == null) {
			client.gui.setScreen(new OptionsScreen());
		}

		usedByNarrator = false;
	}
}
