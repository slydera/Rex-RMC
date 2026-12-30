package io.github.slydera.rex.client.smith;

import java.util.Arrays;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.ChaotizeKey;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.ShopRoom;
import io.github.slydera.rex.smith.Shopkeeper;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.WareRecipe;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Opens the menus of the shops: the welcome when a player walks in, and the recipes. */
public final class SmithMenus {
	/** Works everywhere, so that players can look things up in the mine. */
	public static final KeyMapping KEY = new KeyMapping("key.rex.recipes", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, ChaotizeKey.CATEGORY);
	/** Further than anyone walks in a tick, so the player was sent somewhere. */
	private static final double SENT_AWAY = 4.0;
	/** Who only steps onto the doorstep and back is not welcomed again. */
	private static final double DOORSTEP = 1.5;

	private static @Nullable LocalPlayer player;
	private static Vec3 position = Vec3.ZERO;
	/** The one whose room the player is in, or has hardly left. */
	private static @Nullable ShopRoom visited;
	/** Whose recipes were open last. */
	private static Shop last = Shop.SMITH;

	private SmithMenus() {
	}

	static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean pressed = false;

			while (KEY.consumeClick()) {
				pressed = true;
			}

			if (entered(client.player) && canOpen(client) && ShopLook.of(visited.shop()).welcome.isOn()) {
				client.gui.setScreen(new WelcomeScreen(visited.shop()));
				ShopLook.of(visited.shop()).play(ShopLook.of(visited.shop()).hello, 0.9F, 1.0F);
			} else if (pressed && canOpen(client)) {
				openRecipes();
			}
		});
	}

	/** Whether the player has just walked into a shop. */
	private static boolean entered(@Nullable LocalPlayer now) {
		boolean walked = now != null && now == player && now.position().distanceToSqr(position) < SENT_AWAY * SENT_AWAY;
		player = now;

		if (now == null) {
			visited = null;
			return false;
		}

		position = now.position();

		if (visited != null) {
			if (!visited.inside().inflate(DOORSTEP).contains(position) || now.level().dimension() != visited.world().level) {
				visited = null;
			}

			return false;
		}

		visited = ShopRoom.at(now.level(), position);
		return visited != null && walked;
	}

	private static boolean canOpen(Minecraft client) {
		return client.player != null && client.gui.screen() == null && client.player.isAlive() && !client.player.isSpectator() && !SmithTalk.isRunning();
	}

	/** With the key: those of the shop that the player is in, or else the ones that they looked at last. */
	private static void openRecipes() {
		LocalPlayer player = Minecraft.getInstance().player;
		List<Shop> met = Arrays.stream(Shop.values()).filter(Smith.state(player)::hasMet).toList();
		Shop here = met.stream().filter(shop -> shop.nearest(player) != null).findFirst().orElse(null);
		openRecipes(here != null ? here : met.isEmpty() || met.contains(last) ? last : met.getFirst());
	}

	/** After a talk, from the welcome, or from those of another shop. Those who haven't met the shopkeeper yet don't get them. */
	public static void openRecipes(Shop shop) {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null) {
			return;
		}

		if (Smith.state(client.player).hasMet(shop)) {
			last = shop;
			client.gui.setScreen(new RecipeScreen(WareRecipe.of(shop)));
		} else {
			client.gui.setScreen(null);
			client.gui.hud.setOverlayMessage(Component.translatable("gui.rex.smith.stranger"), false);
		}
	}

	/** Closes the menu, as the talk has the whole screen. */
	static void talk(LocalPlayer player, Shop shop) {
		Shopkeeper keeper = shop.nearest(player);

		if (keeper != null) {
			Minecraft.getInstance().gui.setScreen(null);
			SmithTalk.start(keeper);
		}
	}
}
