package io.github.slydera.rex.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.options.OptionsKey;
import io.github.slydera.rex.client.options.OptionsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.client.input.KeyEvent;

/** Opens the settings with their key, changes the key in Minecraft's menu and leaves the narrator's shortcut alone. */
public class OptionsKeyClientGameTest implements FabricClientGameTest {
	/** The letter that the narrator listens to, which is not the key's number. */
	private static final int LETTER_B = 'b';

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			context.waitTicks(20);
			check(context, !isOpen(context), "The settings are open too early");
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitTicks(3);
			check(context, isOpen(context), "B did not open the settings");
			context.takeScreenshot("options_key");
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitTicks(3);
			check(context, !isOpen(context), "B did not close the settings");

			// Letters in the chat are only letters
			context.getInput().pressKey(options -> options.keyChat);
			context.waitTicks(3);
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitTicks(3);
			check(context, !isOpen(context), "B opened the settings from the chat");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);

			// F3+B shows hitboxes and nothing else
			context.getInput().holdKey(options -> options.keyDebugModifier);
			context.getInput().pressKey(InputConstants.KEY_B);
			context.getInput().releaseKey(options -> options.keyDebugModifier);
			context.waitTicks(3);
			check(context, !isOpen(context), "F3+B opened the settings");

			narrator(context);
			menu(context);
		}
	}

	private static void narrator(ClientGameTestContext context) {
		boolean active = context.computeOnClient(c -> c.getNarrator().isActive());
		RexMod.LOGGER.info("[options] The narrator works here: {}", active);
		NarratorStatus before = context.computeOnClient(c -> c.options.narrator().get());
		pressWithShortcut(context);
		NarratorStatus after = context.computeOnClient(c -> c.options.narrator().get());
		check(context, active == (before != after), "The narrator went from " + before + " to " + after);
		check(context, isOpen(context) != active, "The shortcut of the narrator also opened the settings, or nothing at all");
		context.setScreen(() -> null);

		// Without the shortcut, players who sprint with Ctrl can open them
		context.runOnClient(c -> {
			c.options.narrator().set(before);
			c.options.narratorHotkey().set(false);
		});
		pressWithShortcut(context);
		check(context, isOpen(context), "Ctrl kept the settings from opening");
		context.setScreen(() -> null);
		context.runOnClient(c -> c.options.narratorHotkey().set(true));
	}

	private static void pressWithShortcut(ClientGameTestContext context) {
		context.runOnClient(c -> {
			KeyEvent event = new KeyEvent(InputConstants.KEY_B, LETTER_B, InputQuirks.EDIT_SHORTCUT_KEY_MODIFIER);
			c.keyboardHandler.keyPress(c.getWindow().handle(), InputConstants.PRESS, event);
			c.keyboardHandler.keyPress(c.getWindow().handle(), InputConstants.RELEASE, event);
		});
		context.waitTicks(3);
	}

	/** Changes the key like a player does, with a click on its button. */
	private static void menu(ClientGameTestContext context) {
		context.setScreen(() -> new KeyBindsScreen(null, Minecraft.getInstance().options));
		context.waitTicks(3);
		context.runOnClient(c -> list(c).setScrollAmount(list(c).maxScrollAmount()));
		context.waitTicks(3);
		context.takeScreenshot("options_key_menu");
		double[] middle = context.computeOnClient(c -> {
			Button button = button(c);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(button.getX() + button.getWidth() / 2.0) * scale, (button.getY() + button.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(middle[0], middle[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitTicks(2);
		context.takeScreenshot("options_key_changed");
		context.setScreen(() -> null);
		context.waitTicks(3);
		context.getInput().pressKey(InputConstants.KEY_B);
		context.waitTicks(3);
		check(context, !isOpen(context), "B still opens the settings");
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitTicks(3);
		check(context, isOpen(context), "The new key does not open the settings");
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitTicks(3);
		check(context, !isOpen(context), "The new key does not close the settings");
		context.runOnClient(c -> {
			OptionsKey.KEY.setKey(OptionsKey.KEY.getDefaultKey());
			KeyMapping.resetMapping();
			c.options.save();
		});
	}

	private static KeyBindsList list(Minecraft client) {
		return (KeyBindsList) client.gui.screen().children().stream().filter(KeyBindsList.class::isInstance).findFirst().orElseThrow();
	}

	/** The last one with this key, as F3+B shows hitboxes and is in the list as well. */
	private static Button button(Minecraft client) {
		String key = OptionsKey.KEY.getTranslatedKeyMessage().getString();
		return list(client).children().stream().flatMap(entry -> entry.children().stream()).filter(Button.class::isInstance).map(Button.class::cast)
				.filter(button -> button.getMessage().getString().equals(key)).reduce((first, last) -> last).orElseThrow();
	}

	private static boolean isOpen(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.gui.screen() instanceof OptionsScreen);
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("options_key_failed");
			throw new AssertionError(problem);
		}
	}
}
