package io.github.slydera.rex.client.smith;

import java.util.Comparator;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.client.ChaotizeKey;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.smith.BlacksmithEntity;
import io.github.slydera.rex.smith.PickaxeRecipe;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.Smithy;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Opens the menus of the blacksmith: the welcome when a player walks in, and the recipes. */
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
	private static @Nullable Smithy visited;

	private SmithMenus() {
	}

	static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean pressed = false;

			while (KEY.consumeClick()) {
				pressed = true;
			}

			if (entered(client.player) && canOpen(client) && Option.SMITH_WELCOME.isOn()) {
				client.gui.setScreen(new WelcomeScreen());
				SmithStyle.play(SoundEvents.CAMPFIRE_CRACKLE, 0.9F, 1.0F);
			} else if (pressed && canOpen(client)) {
				openRecipes();
			}
		});
	}

	/** Whether the player has just walked into a smithy. */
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

		visited = Smithy.at(now.level(), position);
		return visited != null && walked;
	}

	private static boolean canOpen(Minecraft client) {
		return client.player != null && client.gui.screen() == null && client.player.isAlive() && !client.player.isSpectator() && !SmithTalk.isRunning();
	}

	/** The recipes, after a talk, from the welcome, or with the key. Those who haven't met the blacksmith yet don't get them. */
	public static void openRecipes() {
		Minecraft client = Minecraft.getInstance();

		if (client.player == null) {
			return;
		}

		if (Smith.state(client.player).met()) {
			client.gui.setScreen(new RecipeScreen(PickaxeRecipe.ALL));
		} else {
			client.gui.setScreen(null);
			client.gui.hud.setOverlayMessage(Component.translatable("gui.rex.smith.stranger"), false);
		}
	}

	/** The blacksmith that the player can talk to from here. */
	static @Nullable BlacksmithEntity nearest(LocalPlayer player) {
		return player.level().getEntitiesOfClass(BlacksmithEntity.class, player.getBoundingBox().inflate(Smith.REACH)).stream()
				.min(Comparator.comparingDouble(smith -> smith.distanceToSqr(player))).orElse(null);
	}

	/** Closes the menu, as the talk has the whole screen. */
	static void talk(LocalPlayer player) {
		BlacksmithEntity smith = nearest(player);

		if (smith != null) {
			Minecraft.getInstance().gui.setScreen(null);
			SmithTalk.start(smith);
		}
	}
}
