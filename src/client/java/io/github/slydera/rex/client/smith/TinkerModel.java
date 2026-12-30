package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.client.smith.SmithPose.Joint;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Juno, with her beak, her crest and the small turbine on her workbench. */
final class TinkerModel extends KeeperModel {
	static final float SHOULDERS = 0.72F;

	private final ModelPart beak;
	private final ModelPart jaw;
	private final ModelPart crest;
	private final ModelPart rightPlume;
	private final ModelPart leftPlume;
	private final ModelPart scarf;
	private final ModelPart streamer;
	private final ModelPart tail;
	private final ModelPart fan;

	TinkerModel(ModelPart root) {
		super(root, SHOULDERS);
		ModelPart torso = root.getChild("torso");
		this.beak = this.head.getChild("beak");
		this.jaw = this.head.getChild("jaw");
		this.crest = this.head.getChild("crest");
		this.rightPlume = this.head.getChild("right_side_plume");
		this.leftPlume = this.head.getChild("left_side_plume");
		this.scarf = torso.getChild("scarf_end");
		this.streamer = torso.getChild("streamer");
		this.tail = root.getChild("hips").getChild("tail");
		this.fan = this.bar.getChild("fan");
	}

	@Override
	protected void features(KeeperRenderState state) {
		SmithPose pose = state.hold;
		float mouth = pose.get(Joint.MOUTH);
		this.jaw.xRot = mouth * 17.0F * Mth.DEG_TO_RAD;
		this.beak.xRot = mouth * -4.0F * Mth.DEG_TO_RAD;
		// Birds show what they feel with their crest
		float raised = (pose.get(Joint.BROWS) * 26.0F + mouth * 5.0F - state.braid * 0.8F) * Mth.DEG_TO_RAD;
		this.crest.xRot += raised;
		this.rightPlume.xRot += raised * 0.7F;
		this.leftPlume.xRot += raised * 0.7F;
		float wind = Mth.sin(state.ageInTicks * 0.09F) * 2.5F;
		// Hangs down, however far she leans
		float hang = pose.get(Joint.LEAN);
		this.scarf.xRot = (-6.0F - Math.max(hang, 0.0F) - Math.max(state.braid * 0.6F, 0.0F)) * Mth.DEG_TO_RAD;
		this.scarf.zRot += wind * 0.6F * Mth.DEG_TO_RAD;
		this.streamer.xRot = (Math.max(17.0F - hang + state.braid * 0.7F, 6.0F) + wind) * Mth.DEG_TO_RAD;
		this.tail.xRot = (6.0F + Math.max(hang, 0.0F) * 0.4F + wind * 0.4F) * Mth.DEG_TO_RAD;
	}

	@Override
	protected void work(KeeperRenderState state, Matrix4f tongs) {
		this.bar.setPos(Move.ANVIL.x, Move.ANVIL.y, Move.ANVIL.z);
		this.fan.yRot = state.spin;
		this.flash.y -= 2.5F;
	}

	@Override
	protected int light(float heat) {
		return ARGB.white(0.35F + 0.65F * heat);
	}
}
