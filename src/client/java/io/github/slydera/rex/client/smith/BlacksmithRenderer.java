package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.smith.BlacksmithEntity;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;

/** Draws the blacksmith. */
final class BlacksmithRenderer {
	private BlacksmithRenderer() {
	}

	static void init() {
		EntityRenderers.register(BlacksmithEntity.TYPE, NoopRenderer::new);
	}
}
