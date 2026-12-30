package io.github.slydera.rex.client.smith;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * How a shopkeeper stands. A move describes where his hands are, not how his arms bend: {@link Arm} finds that out. So
 * two moves can be mixed and the hands still go the straight way from one to the other.
 *
 * <p>Places are in units of the model as he stands upright (y down, z towards his back, x to his left), angles in degrees.
 */
final class SmithPose {
	/** Where his upper body turns. */
	static final Vector3f WAIST = new Vector3f(0.0F, 13.0F, 0.0F);
	private static final float TO_RADIANS = (float) (Math.PI / 180.0);

	enum Joint {
		/** The upper body: forward, to his right, to the side, and its whole place. */
		LEAN, TWIST, TILT, SWAY, SINK,
		HEAD_X, HEAD_Y, HEAD_Z,
		/** How much he looks at whoever is there, from 0 to 1. */
		GAZE,
		RIGHT_SHOULDER, LEFT_SHOULDER,
		/** Up, and how grim they look. */
		BROWS, FROWN,
		/** Closed at 1. */
		LIDS,
		/** Open at 1. */
		MOUTH, SMILE,
		EYES_X, EYES_Y,
		/** 1 in the hand, 0 on the belt. */
		HAMMER, TONGS,
		/** 1 for an open hand, 0 for a fist. */
		RIGHT_OPEN, LEFT_OPEN, FINGER
	}

	/** One arm's share of a pose. */
	static final class Hand {
		final Vector3f at = new Vector3f();
		/** Where the elbow points. */
		final Vector3f elbow = new Vector3f();
		final Quaternionf turn = new Quaternionf();
		private final Arm arm;

		private Hand(Arm arm) {
			this.arm = arm;
		}

		Hand at(float x, float y, float z) {
			this.at.set(x, y, z);
			return this;
		}

		Hand elbow(float x, float y, float z) {
			this.elbow.set(x, y, z).normalize();
			return this;
		}

		/** The hand goes on where the forearm ends, but for a bend in the wrist. */
		Hand wrist(float x, float y, float z) {
			this.turn.set(this.arm.reach(this.arm.shoulder, this.at, this.elbow, 0.0F).forearm()).rotateZYX(z * TO_RADIANS, y * TO_RADIANS, x * TO_RADIANS);
			return this;
		}

		/** Turned like this, wherever the arm comes from. */
		Hand turned(float x, float y, float z) {
			this.turn.rotationZYX(z * TO_RADIANS, y * TO_RADIANS, x * TO_RADIANS);
			return this;
		}

		/** What he holds points there. */
		Hand aims(float x, float y, float z) {
			this.turn.rotationTo(new Vector3f(0.0F, 0.0F, -1.0F), new Vector3f(x, y, z).normalize());
			return this;
		}
	}

	private final float[] joints = new float[Joint.values().length];
	final Hand right = new Hand(Arm.RIGHT);
	final Hand left = new Hand(Arm.LEFT);

	float get(Joint joint) {
		return this.joints[joint.ordinal()];
	}

	SmithPose set(Joint joint, float value) {
		this.joints[joint.ordinal()] = value;
		return this;
	}

	SmithPose add(Joint joint, float value) {
		this.joints[joint.ordinal()] += value;
		return this;
	}

	/** Adds a share of another one. All shares together have to be 1. */
	void mix(SmithPose other, float share) {
		for (int i = 0; i < this.joints.length; i++) {
			this.joints[i] += other.joints[i] * share;
		}

		mix(this.right, other.right, share);
		mix(this.left, other.left, share);
	}

	private static void mix(Hand hand, Hand other, float share) {
		hand.at.fma(share, other.at);
		hand.elbow.fma(share, other.elbow);
		// The same turn can be written in two ways that must not cancel each other out
		float sign = hand.turn.dot(other.turn) < 0.0F ? -share : share;
		hand.turn.set(hand.turn.x + other.turn.x * sign, hand.turn.y + other.turn.y * sign, hand.turn.z + other.turn.z * sign, hand.turn.w + other.turn.w * sign);
	}

	/** To add shares to. */
	static SmithPose empty() {
		SmithPose pose = new SmithPose();
		pose.right.turn.set(0.0F, 0.0F, 0.0F, 0.0F);
		pose.left.turn.set(0.0F, 0.0F, 0.0F, 0.0F);
		return pose;
	}

	/** From places on the upright body to where they are with this pose. */
	Matrix4f body() {
		return new Matrix4f()
				.translate(WAIST.x + this.get(Joint.SWAY), WAIST.y + this.get(Joint.SINK), WAIST.z)
				.rotateZYX(this.get(Joint.TILT) * TO_RADIANS, this.get(Joint.TWIST) * TO_RADIANS, this.get(Joint.LEAN) * TO_RADIANS)
				.translate(-WAIST.x, -WAIST.y, -WAIST.z);
	}

	/** Puts a hand where it has to be in the room, however the body leans. Call it when the rest of the body is set. */
	void hold(Hand hand) {
		Matrix4f back = this.body().invert();
		back.transformPosition(hand.at);
		hand.turn.premul(back.getNormalizedRotation(new Quaternionf()));
	}
}
