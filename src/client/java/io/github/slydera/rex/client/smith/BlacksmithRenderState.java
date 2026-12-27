package io.github.slydera.rex.client.smith;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** What {@link SmithAct} has decided for one picture. */
final class BlacksmithRenderState extends LivingEntityRenderState {
	/** {@link LivingEntityRenderState#pose} is Minecraft's own, for sleeping and the like. */
	SmithPose hold = new SmithPose();
	/** How far his braid swings, in degrees. */
	float braid;
	/** Of the iron, from 0 to 1. */
	float heat;
	/** Of the light at a blow. */
	float flash;
	/** Whether there is an anvil for it to lie on. */
	boolean hasIron;
	/** 0 if the iron lies on the anvil, 1 if he has lifted it. */
	float inTongs;
	/** How far he has got with holding out {@link #gift}. */
	float giving;
	final ItemStackRenderState gift = new ItemStackRenderState();
}
