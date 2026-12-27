package io.github.slydera.rex.client.pickaxes;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.ChaotizeKey;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Opens the pickaxes menu. */
public final class PickaxesKey {
	public static final KeyMapping KEY = new KeyMapping("key.rex.pickaxes", InputConstants.Type.KEYBOARD, InputConstants.KEY_P, ChaotizeKey.CATEGORY);

	private PickaxesKey() {
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
		// Before Minecraft looks at its own keys
		ClientTickEvents.START_CLIENT_TICK.register(PickaxesKey::tick);
	}

	private static void tick(Minecraft client) {
		boolean pressed = false;

		while (KEY.consumeClick()) {
			pressed = true;
		}

		if (!pressed || client.player == null || client.gui.screen() != null) {
			return;
		}

		KeyMapping social = client.options.keySocialInteractions;

		// Minecraft has P for its list of players, which would open over the menu or say that there is none
		if (KEY.same(social)) {
			while (social.consumeClick()) {
				// Only taken away
			}
		}

		client.gui.setScreen(new PickaxesScreen());
	}
}
