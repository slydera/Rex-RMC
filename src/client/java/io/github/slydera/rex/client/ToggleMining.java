package io.github.slydera.rex.client;

import io.github.slydera.rex.RexItems;
import io.github.slydera.rex.client.options.Option;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * With {@link Option#TOGGLE_MINING}, one click starts mining and the next one stops it. Unlike Minecraft's own toggle for this
 * button it is only for tools, so that a sword doesn't dig after a fight, and the click that stops doesn't mine another block.
 */
public final class ToggleMining {
	/** Further than anyone moves in a tick, so the player was sent somewhere, for example back to the island by a mine reset. */
	private static final double SENT_AWAY = 8.0;

	private static boolean mining;
	/** After the click that stops, until the button is up again. */
	private static boolean letGo;
	private static @Nullable LocalPlayer player;
	private static Vec3 position = Vec3.ZERO;

	private ToggleMining() {
	}

	static void init() {
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			if (mining && !mayGoOn(client)) {
				mining = false;
			}

			player = client.player;
			position = player == null ? Vec3.ZERO : player.position();

			if (!client.options.keyAttack.isDown()) {
				letGo = false;
			}
		});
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
				&& (held.is(RexItems.PRISM_OF_CHAOS) || held.is(ItemTags.MINING_ENCHANTABLE));
	}

	private static boolean mayGoOn(Minecraft client) {
		return client.player != null && client.player == player && client.player.isAlive() && client.gui.screen() == null
				&& client.player.position().distanceToSqr(position) < SENT_AWAY * SENT_AWAY && canMine(client);
	}
}
