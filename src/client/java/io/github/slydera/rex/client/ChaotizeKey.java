package io.github.slydera.rex.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import io.github.slydera.rex.Chaotization;
import io.github.slydera.rex.ChaotizePayload;
import io.github.slydera.rex.PickaxeBond;

/** The key that sets off Chaotization. */
public final class ChaotizeKey {
	/** All keys of the mod are in this one. */
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(RexClient.id("rex"));
	static final KeyMapping MAPPING = new KeyMapping(
			Chaotization.KEY, InputConstants.Type.KEYBOARD, InputConstants.KEY_X, CATEGORY
	);
	private static boolean wasDown;
	/** Pressed in creative mode, where it may still become the vanilla shortcut that loads or saves a hotbar. */
	private static boolean undecided;

	private ChaotizeKey() {
	}

	static void init() {
		KeyMappingHelper.registerKeyMapping(MAPPING);
		ClientTickEvents.END_CLIENT_TICK.register(ChaotizeKey::tick);
	}

	private static void tick(Minecraft client) {
		boolean clicked = false;

		while (MAPPING.consumeClick()) {
			clicked = true;
		}

		boolean down = MAPPING.isDown();
		// A held key keeps clicking, so only the first click counts
		boolean pressed = clicked && !wasDown;
		wasDown = down;

		if (client.player == null || client.gui.screen() != null || !PickaxeBond.works(client.player, client.player.getMainHandItem())) {
			undecided = false;
			return;
		}

		if (pressed && client.player.hasInfiniteMaterials() && isHotbarActivator(client.options)) {
			undecided = true;
			pressed = false;
		}

		if (undecided) {
			if (isHotbarSlotDown(client.options)) {
				undecided = false;
			} else if (!down) {
				undecided = false;
				pressed = true;
			}
		}

		if (pressed && !client.player.isSpectator() && ClientPlayNetworking.canSend(ChaotizePayload.TYPE)) {
			ClientPlayNetworking.send(new ChaotizePayload());
		}
	}

	private static boolean isHotbarActivator(Options options) {
		return MAPPING.same(options.keyLoadHotbarActivator) || MAPPING.same(options.keySaveHotbarActivator);
	}

	private static boolean isHotbarSlotDown(Options options) {
		for (KeyMapping slot : options.keyHotbarSlots) {
			if (slot.isDown()) {
				return true;
			}
		}

		return false;
	}
}
