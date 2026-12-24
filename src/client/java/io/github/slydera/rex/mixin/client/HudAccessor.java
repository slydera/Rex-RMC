package io.github.slydera.rex.mixin.client;

import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Which texts are above the hotbar right now, so that ours can make room for them. */
@Mixin(Hud.class)
public interface HudAccessor {
	@Accessor("overlayMessageTime")
	int rex$overlayMessageTime();

	@Accessor("toolHighlightTimer")
	int rex$toolHighlightTimer();
}
