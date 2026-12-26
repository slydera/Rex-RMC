package io.github.slydera.rex.client.loom;

import io.github.slydera.rex.loom.Loom;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/** The screen of the Worldloom, and what floats and glows around it and the gates. */
public final class LoomClient {
	private LoomClient() {
	}

	public static void init() {
		MenuScreens.register(Loom.MENU, WorldloomScreen::new);
		BlockEntityRenderers.register(Loom.WORLDLOOM_ENTITY, context -> new WorldloomRenderer());
		BlockEntityRenderers.register(Loom.GATE_ENTITY, context -> new WorldGateRenderer());
	}
}
