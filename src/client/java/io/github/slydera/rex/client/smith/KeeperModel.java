package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.client.smith.SmithPose.Joint;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/** Puts the parts of a shopkeeper where a {@link SmithPose} wants them. All have the same ones, but for their faces. */
abstract class KeeperModel extends EntityModel<KeeperRenderState> {
	/** Where the hammer and the tongs hang on the belt of the blacksmith. */
	private static final Matrix4f HAMMER_LOOP = new Matrix4f().translation(-8.0F, 19.6F, 7.0F).rotateX(-42.0F * Mth.DEG_TO_RAD);
	private static final Matrix4f TONGS_LOOP = new Matrix4f().translation(7.6F, 12.0F, 4.2F).rotateX(96.0F * Mth.DEG_TO_RAD);

	private final float shoulders;
	private final ModelPart torso;
	private final ModelPart skirt;
	protected final ModelPart head;
	private final ModelPart rightBrow;
	private final ModelPart leftBrow;
	private final ModelPart rightEye;
	private final ModelPart leftEye;
	private final ModelPart rightLid;
	private final ModelPart leftLid;
	private final Limb right;
	private final Limb left;
	private final ModelPart finger;
	private final ModelPart hammer;
	private final ModelPart tongs;
	protected final ModelPart bar;
	protected final ModelPart flash;

	private record Limb(Arm arm, ModelPart upper, ModelPart forearm, ModelPart hand, ModelPart fist, ModelPart palm) {
		static Limb of(Arm arm, ModelPart torso, String side) {
			ModelPart upper = torso.getChild(side + "_arm");
			ModelPart forearm = upper.getChild(side + "_forearm");
			ModelPart hand = forearm.getChild(side + "_hand");
			return new Limb(arm, upper, forearm, hand, hand.getChild(side + "_fist"), hand.getChild(side + "_palm"));
		}
	}

	/** @param shoulders how wide they are, next to the blacksmith's */
	protected KeeperModel(ModelPart root, float shoulders) {
		super(root);
		this.shoulders = shoulders;
		this.torso = root.getChild("torso");
		this.skirt = root.getChild("hips").getChild("skirt");
		this.head = this.torso.getChild("head");
		this.rightBrow = this.head.getChild("right_brow");
		this.leftBrow = this.head.getChild("left_brow");
		this.rightEye = this.head.getChild("right_eye");
		this.leftEye = this.head.getChild("left_eye");
		this.rightLid = this.head.getChild("right_lid");
		this.leftLid = this.head.getChild("left_lid");
		this.right = Limb.of(Arm.RIGHT, this.torso, "right");
		this.left = Limb.of(Arm.LEFT, this.torso, "left");
		this.finger = this.left.hand.getChild("finger");
		this.hammer = root.getChild("hammer");
		this.tongs = root.getChild("tongs");
		this.bar = root.getChild("bar");
		this.flash = root.getChild("flash");
	}

	@Override
	public void setupAnim(KeeperRenderState state) {
		super.setupAnim(state);
		SmithPose pose = state.hold;
		Matrix4f body = pose.body();
		float lean = pose.get(Joint.LEAN);
		this.torso.x += pose.get(Joint.SWAY);
		this.torso.y += pose.get(Joint.SINK);
		turn(this.torso, lean, pose.get(Joint.TWIST), pose.get(Joint.TILT));
		this.skirt.xRot = (-2.0F - Math.max(lean, 0.0F) * 0.25F + state.braid * 0.15F) * Mth.DEG_TO_RAD;
		this.face(pose);
		this.features(state);

		Matrix4f rightHand = this.bend(this.right, pose.right, pose.get(Joint.RIGHT_SHOULDER), pose.get(Joint.RIGHT_OPEN));
		Matrix4f leftHand = this.bend(this.left, pose.left, pose.get(Joint.LEFT_SHOULDER), pose.get(Joint.LEFT_OPEN));
		this.finger.visible = pose.get(Joint.FINGER) > 0.35F;
		this.finger.yScale = Math.max(pose.get(Joint.FINGER), 0.1F);
		carry(this.hammer, HAMMER_LOOP, body.mul(rightHand, new Matrix4f()), pose.get(Joint.HAMMER));
		Matrix4f tongs = carry(this.tongs, TONGS_LOOP, body.mul(leftHand, new Matrix4f()), pose.get(Joint.TONGS));

		this.bar.visible = state.hasIron;
		this.flash.visible = state.flash > 0.08F;
		this.flash.setPos(Move.ANVIL.x, Move.ANVIL.y - 1.6F, Move.ANVIL.z);
		this.flash.xScale = this.flash.yScale = this.flash.zScale = 0.35F + 0.75F * state.flash;
		this.work(state, tongs);
	}

	/** What lies on the anvil or stands on the workbench. */
	protected abstract void work(KeeperRenderState state, Matrix4f tongs);

	/** The colour of what shines on it. White hot after a blow, a dull red when it has been lying there. */
	protected int light(float heat) {
		return ARGB.colorFromFloat(0.55F + 0.45F * heat, 0.8F + 0.2F * heat, 0.22F + 0.78F * heat * heat, heat * heat * heat);
	}

	/** What only this one has. */
	protected abstract void features(KeeperRenderState state);

	private void face(SmithPose pose) {
		turn(this.head, pose.get(Joint.HEAD_X), pose.get(Joint.HEAD_Y), pose.get(Joint.HEAD_Z));

		float brows = pose.get(Joint.BROWS) * 0.9F;
		float frown = pose.get(Joint.FROWN) * Mth.DEG_TO_RAD;
		this.rightBrow.y -= brows;
		this.leftBrow.y -= brows;
		this.rightBrow.zRot = frown;
		this.leftBrow.zRot = -frown;
		float lids = Mth.clamp(pose.get(Joint.LIDS), 0.0F, 1.0F);
		this.rightLid.visible = this.leftLid.visible = lids > 0.05F;
		this.rightLid.yScale = this.leftLid.yScale = lids;
		this.rightEye.x += pose.get(Joint.EYES_X);
		this.leftEye.x += pose.get(Joint.EYES_X);
		this.rightEye.y += pose.get(Joint.EYES_Y);
		this.leftEye.y += pose.get(Joint.EYES_Y);
	}

	/** @return where the hand is on the upright body */
	private Matrix4f bend(Limb limb, SmithPose.Hand hand, float raised, float open) {
		// The moves are made for the blacksmith. On narrow shoulders, the hands are as much closer to the middle
		Vector3f shoulder = new Vector3f(limb.arm.shoulder).mul(this.shoulders, 1.0F, 1.0F);
		Arm.Bent bent = limb.arm.reach(shoulder, new Vector3f(hand.at).mul(this.shoulders, 1.0F, 1.0F), hand.elbow, raised);
		limb.upper.y -= raised;
		turn(limb.upper, bent.upper());
		turn(limb.forearm, bent.upper().invert(new Quaternionf()).mul(bent.forearm()));
		turn(limb.hand, bent.forearm().invert(new Quaternionf()).mul(hand.turn));
		limb.fist.visible = open < 0.5F;
		limb.palm.visible = !limb.fist.visible;
		return new Matrix4f().translationRotate(bent.hand(), hand.turn);
	}

	/** Moves a tool between the belt and the hand. */
	private Matrix4f carry(ModelPart tool, Matrix4f belt, Matrix4f hand, float held) {
		float way = Mth.smoothstep(Mth.clamp(held, 0.0F, 1.0F));
		Vector3f at = belt.getTranslation(new Vector3f()).mul(this.shoulders, 1.0F, 1.0F).lerp(hand.getTranslation(new Vector3f()), way);
		Quaternionf turn = belt.getNormalizedRotation(new Quaternionf()).slerp(hand.getNormalizedRotation(new Quaternionf()), way);
		Matrix4f there = new Matrix4f().translationRotate(at, turn);
		place(tool, there);
		return there;
	}

	protected static void place(ModelPart part, Matrix4f there) {
		Vector3f at = there.getTranslation(new Vector3f());
		part.setPos(at.x, at.y, at.z);
		turn(part, there.getNormalizedRotation(new Quaternionf()));
	}

	private static void turn(ModelPart part, float x, float y, float z) {
		part.setRotation(x * Mth.DEG_TO_RAD, y * Mth.DEG_TO_RAD, z * Mth.DEG_TO_RAD);
	}

	private static void turn(ModelPart part, Quaternionfc turn) {
		Vector3f angles = new Matrix3f().rotation(turn).getEulerAnglesZYX(new Vector3f());
		part.setRotation(angles.x, angles.y, angles.z);
	}

	/** Between the open hands, in units of the model. */
	static Vector3f gift(SmithPose pose) {
		Vector3f middle = new Vector3f(pose.right.at).add(pose.left.at).mul(0.5F);
		return pose.body().transformPosition(middle);
	}
}
