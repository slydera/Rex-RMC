package io.github.slydera.rex.client.index;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.ChaotizeKey;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** Opens the index of all ores. */
public final class OreIndexKey {
	public static final KeyMapping KEY = new KeyMapping("key.rex.ore_index", InputConstants.Type.KEYBOARD, InputConstants.KEY_M, ChaotizeKey.CATEGORY);

	private OreIndexKey() {
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean pressed = false;

			while (KEY.consumeClick()) {
				pressed = true;
			}

			if (pressed && client.player != null && client.gui.screen() == null) {
				client.gui.setScreen(new OreIndexScreen());
			}
		});
	}
}
