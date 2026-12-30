package io.github.slydera.rex.client.smith;

import java.util.function.Supplier;

import io.github.slydera.rex.client.ui.DarkButton;
import net.minecraft.network.chat.Component;

/** A button of the blacksmith's menus, lit by his fire. */
final class SmithButton extends DarkButton {
	SmithButton(int x, int y, int width, int height, Supplier<Component> label, Runnable action) {
		super(x, y, width, height, label, action);
		this.accent(SmithStyle.EMBER);
	}
}
