package io.github.slydera.rex.client.backpack;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.BackpackPayloads;
import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** Connects the backpack to the game: its key, its button in the inventory, the pickup feed and the server's updates. */
public final class BackpackClient {
	/** Not B, as Ctrl+B turns on the narrator and Ctrl is held to sprint. */
	public static final KeyMapping KEY = new KeyMapping("key.rex.backpack", InputConstants.KEY_V, KeyMapping.Category.INVENTORY);

	private BackpackClient() {
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (KEY.consumeClick()) {
				if (client.player != null && client.gui.screen() == null && !client.player.isSpectator()) {
					client.gui.setScreen(new BackpackScreen(false));
				}
			}
		});

		ClientPlayNetworking.registerGlobalReceiver(BackpackPayloads.Update.TYPE, (update, context) -> {
			ClientBackpack.update(update);
			BackpackFeed.add(update);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			ClientBackpack.clear();
			BackpackFeed.clear();
		}));

		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, RexMod.id("backpack_feed"), new BackpackFeed());

		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof InventoryScreen || screen instanceof CraftingScreen) {
				// The recipe book button follows the inventory when the book opens, so this one stays next to it
				Screens.getWidgets(screen).stream().filter(ImageButton.class::isInstance).findFirst()
						.ifPresent(recipeBook -> Screens.getWidgets(screen).add(new BackpackButton(recipeBook, screen instanceof InventoryScreen)));
			}
		});
	}
}
