package io.github.slydera.rex.client.smith;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Bends an arm of a shopkeeper so that its hand is where it should be. */
enum Arm {
	RIGHT(-1.0F), LEFT(1.0F);

	/** From the shoulder to the elbow, and from there to the middle of the hand, as in {@code art/build_blacksmith.py}. */
	static final float UPPER = 5.5F;
	static final float FOREARM = 7.5F;
	private static final float LONGEST = UPPER + FOREARM - 0.05F;
	private static final float SHORTEST = 3.2F;

	final Vector3f shoulder;

	Arm(float side) {
		this.shoulder = new Vector3f(side * 9.0F, 2.0F, 0.0F);
	}

	/** Everything on the upright body: how the two halves of the arm turn, and where the hand ends up. */
	record Bent(Quaternionf upper, Quaternionf forearm, Vector3f hand) {
	}

	/**
	 * @param from   where the shoulder is
	 * @param raised how far the shoulder is pulled up
	 */
	Bent reach(Vector3f from, Vector3f to, Vector3f elbow, float raised) {
		Vector3f shoulder = new Vector3f(from).sub(0.0F, raised, 0.0F);
		Vector3f way = new Vector3f(to).sub(shoulder);
		float far = Math.clamp(way.length(), SHORTEST, LONGEST);
		way.normalize();
		// Where the elbow is: so far along the way, and so far to the side
		float along = (UPPER * UPPER - FOREARM * FOREARM + far * far) / (2.0F * far);
		float aside = (float) Math.sqrt(Math.max(0.0F, UPPER * UPPER - along * along));
		Vector3f side = new Vector3f(elbow).fma(-elbow.dot(way), way).normalize();
		Vector3f upper = new Vector3f(way).mul(along).fma(aside, side);
		Vector3f forearm = new Vector3f(way).mul(far).sub(upper);
		Vector3f hinge = new Vector3f(way).cross(side);
		Vector3f hand = new Vector3f(way).mul(far).add(shoulder);
		return new Bent(along(upper, hinge), along(forearm, hinge), hand);
	}

	/** The turn that points a hanging arm this way. */
	private static Quaternionf along(Vector3f way, Vector3f hinge) {
		Vector3f down = way.normalize(new Vector3f());
		return new Quaternionf().setFromNormalized(new Matrix3f(hinge, down, new Vector3f(hinge).cross(down)));
	}
}
