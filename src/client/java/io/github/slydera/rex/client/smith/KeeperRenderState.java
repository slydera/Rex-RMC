package io.github.slydera.rex.client.smith;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;

/** What {@link SmithAct} has decided for one picture. */
final class KeeperRenderState extends LivingEntityRenderState {
	/** {@link LivingEntityRenderState#pose} is Minecraft's own, for sleeping and the like. */
	SmithPose hold = new SmithPose();
	/** How far a braid or a crest swings, in degrees. */
	float braid;
	/** Of the iron, from 0 to 1. */
	float heat;
	/** Of the light at a blow. */
	float flash;
	/** How far the fan on the tinker's workbench has turned. */
	float spin;
	/** Whether there is an anvil or a workbench for it to lie on. */
	boolean hasIron;
	/** 0 if the iron lies on the anvil, 1 if he has lifted it. */
	float inTongs;
	/** How far he has got with holding out {@link #gift}. */
	float giving;
	/** Whether it lies across the hands. */
	boolean giftLies;
	final ItemStackRenderState gift = new ItemStackRenderState();
}
