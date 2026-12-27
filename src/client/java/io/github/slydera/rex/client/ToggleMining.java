package io.github.slydera.rex.client;

import io.github.slydera.rex.PickaxeBond;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.mixin.client.MinecraftAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;

/**
 * With {@link Option#TOGGLE_MINING}, one click starts mining and the next one stops it. Unlike Minecraft's own toggle for this
 * button it is only for tools, so that a sword doesn't dig after a fight, and the click that stops doesn't mine another block.
 */
public final class ToggleMining {
	private static boolean mining;
	/** After the click that stops, until the button is up again. */
	private static boolean letGo;

	private ToggleMining() {
	}

	static void startTick(Minecraft client, boolean undisturbed) {
		if (mining && !(undisturbed && canMine(client))) {
			mining = false;
		}

		if (mining) {
			// Minecraft wants the button to be pressed again after a screen
			client.missTime = 0;
		}

		if (!client.options.keyAttack.isDown()) {
			letGo = false;
		}
	}

	/** Minecraft itself doesn't mine behind a screen. */
	static void endTick(Minecraft client) {
		if (mining && client.gui.screen() != null && client.gui.overlay() == null && client.player != null && client.level != null && !client.isPaused()) {
			client.missTime = 0;
			((MinecraftAccessor) client).rex$continueAttack(true);
		}
	}

	public static boolean isMining() {
		return mining;
	}

	/** Called for every click of the attack button. Returns whether it is still an attack. */
	public static boolean click(Minecraft client) {
		if (client.hitResult != null && client.hitResult.getType() == HitResult.Type.ENTITY) {
			// Players can defend themselves in between
			return true;
		}

		if (mining) {
			mining = false;
			letGo = true;
			return false;
		}

		mining = canMine(client);
		return true;
	}

	/** Whether Minecraft should think that the button is held. */
	public static boolean holds(boolean down) {
		return mining || down && !letGo;
	}

	private static boolean canMine(Minecraft client) {
		ItemStack held = client.player.getMainHandItem();
		return Option.TOGGLE_MINING.isOn() && !client.options.toggleAttack().get() && !client.player.isSpectator()
				&& (PickaxeBond.works(client.player, held) || held.is(ItemTags.MINING_ENCHANTABLE));
	}
}
