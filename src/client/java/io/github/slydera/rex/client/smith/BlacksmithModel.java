package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.client.smith.SmithPose.Joint;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Bram, with his beard and the iron on his anvil. */
final class BlacksmithModel extends KeeperModel {
	private final ModelPart beard;
	private final ModelPart braid;
	private final ModelPart rightPlait;
	private final ModelPart leftPlait;
	private final ModelPart rightMoustache;
	private final ModelPart leftMoustache;

	BlacksmithModel(ModelPart root) {
		super(root, 1.0F);
		this.beard = this.head.getChild("beard");
		this.braid = this.beard.getChild("braid");
		this.rightPlait = this.beard.getChild("right_plait");
		this.leftPlait = this.beard.getChild("left_plait");
		this.rightMoustache = this.head.getChild("right_moustache");
		this.leftMoustache = this.head.getChild("left_moustache");
	}

	@Override
	protected void features(KeeperRenderState state) {
		SmithPose pose = state.hold;
		float headX = pose.get(Joint.HEAD_X);
		float mouth = pose.get(Joint.MOUTH);
		// The beard must not go into his chest when he looks down, and hangs down when he looks up
		float free = Math.max(headX, 0.0F) * -0.72F + Math.max(-headX, 0.0F) * 0.45F;
		this.beard.xRot = (free + mouth * 7.0F) * Mth.DEG_TO_RAD;
		this.beard.y += mouth * 1.35F;
		this.beard.z -= Math.max(headX, 0.0F) * 0.03F;
		this.braid.xRot = (free * 0.35F - 4.0F - Math.max(state.braid, -4.0F)) * Mth.DEG_TO_RAD;
		this.rightPlait.xRot = this.leftPlait.xRot = this.braid.xRot * 1.2F;
		float smile = pose.get(Joint.SMILE) * 9.0F * Mth.DEG_TO_RAD;
		this.rightMoustache.zRot += smile;
		this.leftMoustache.zRot -= smile;
		this.rightMoustache.y -= mouth * 0.35F;
		this.leftMoustache.y -= mouth * 0.35F;
	}

	@Override
	protected void work(KeeperRenderState state, Matrix4f tongs) {
		place(this.bar, Move.iron(state.hold, tongs, state.inTongs));
		// Every blow flattens it a little
		this.bar.yScale = 1.0F - 0.22F * Math.min(state.flash, 1.0F);
	}
}
