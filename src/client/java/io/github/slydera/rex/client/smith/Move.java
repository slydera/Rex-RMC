package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.client.smith.SmithPose.Hand;
import io.github.slydera.rex.client.smith.SmithPose.Joint;
import io.github.slydera.rex.smith.Shopkeeper;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * What a shopkeeper can do. There are more than {@link Shopkeeper.Gesture}s, as they stop working when somebody comes
 * close. {@link SmithAct} mixes them.
 */
enum Move {
	HAMMER {
		@Override
		void pose(SmithPose pose, Moment now) {
			hammer(pose, Hammering.WORK, now);
		}
	},
	/** The hammer on his shoulder, the other hand at his belt. */
	REST {
		@Override
		void pose(SmithPose pose, Moment now) {
			stand(pose, now);
			float shift = Mth.sin(now.age * 0.035F);
			pose.set(Joint.SWAY, shift * 0.25F).set(Joint.TILT, shift * 1.2F).add(Joint.HEAD_Z, -shift * 1.5F).add(Joint.SMILE, 0.4F).set(Joint.BROWS, 0.25F);
		}
	},
	LISTEN {
		@Override
		void pose(SmithPose pose, Moment now) {
			stand(pose, now);
			// A nod now and then
			float nod = now.age % 74.0F;
			float down = nod < 16.0F ? Mth.sin(nod / 16.0F * Mth.TWO_PI * 1.5F) * (1.0F - nod / 16.0F) : 0.0F;
			pose.set(Joint.LEAN, 3.0F).set(Joint.TILT, -1.5F);
			pose.add(Joint.HEAD_X, 2.0F + Math.max(down, -0.3F) * 9.0F).set(Joint.HEAD_Z, 6.0F + Mth.sin(now.age * 0.05F) * 1.5F).set(Joint.BROWS, 0.3F).set(Joint.SMILE, 0.3F);
		}
	},
	TALK {
		@Override
		void pose(SmithPose pose, Moment now) {
			stand(pose, now);
			speak(pose, now, 1.0F);
			float a = Mth.sin(now.age * 0.21F);
			float b = Mth.sin(now.age * 0.13F + 1.3F);
			pose.set(Joint.LEFT_OPEN, 1.0F);
			pose.left.at(9.4F + b * 1.2F, 7.4F - Math.max(a, -0.4F) * 1.9F, -7.6F - a * 0.6F).elbow(0.55F, 1.0F, 0.35F).turned(-80.0F + a * 14.0F, -38.0F + b * 12.0F, 0.0F);
			pose.set(Joint.TWIST, -4.0F + b * 2.5F).set(Joint.LEAN, 2.0F + a * 1.2F);
		}
	},
	EXPLAIN {
		@Override
		void pose(SmithPose pose, Moment now) {
			stand(pose, now);
			speak(pose, now, 1.2F);
			float a = Mth.sin(now.age * 0.19F);
			float b = Mth.sin(now.age * 0.19F + 2.0F);
			pose.set(Joint.HAMMER, 0.0F).set(Joint.RIGHT_OPEN, 1.0F).set(Joint.LEFT_OPEN, 1.0F);
			pose.right.at(-10.6F - b * 1.2F, 6.8F - a * 1.8F, -7.4F + b * 0.5F).elbow(-0.4F, 1.0F, 0.5F).turned(-82.0F + a * 12.0F, 48.0F + b * 10.0F, 0.0F);
			pose.left.at(10.6F + a * 1.2F, 6.8F - b * 1.8F, -7.4F + a * 0.5F).elbow(0.4F, 1.0F, 0.5F).turned(-82.0F + b * 12.0F, -48.0F - a * 10.0F, 0.0F);
			pose.set(Joint.LEAN, 4.0F).set(Joint.TWIST, (a - b) * 1.6F).set(Joint.BROWS, 0.45F + a * 0.2F);
			pose.set(Joint.RIGHT_SHOULDER, 0.3F).set(Joint.LEFT_SHOULDER, 0.3F);
		}
	},
	LAUGH {
		@Override
		void pose(SmithPose pose, Moment now) {
			stand(pose, now);
			// Bursts that get shorter, and start again
			float burst = now.since % 34.0F;
			float strength = 1.0F - 0.55F * burst / 34.0F;
			float shake = Mth.sin(now.since * 1.45F) * strength;
			pose.set(Joint.LEAN, -7.0F + shake * 1.6F).set(Joint.SINK, -shake * 0.25F);
			pose.set(Joint.HEAD_X, -17.0F + shake * 4.0F).set(Joint.HEAD_Z, Mth.sin(now.since * 0.2F) * 4.0F).set(Joint.GAZE, 0.5F);
			pose.set(Joint.RIGHT_SHOULDER, 0.5F + shake * 0.7F).set(Joint.LEFT_SHOULDER, 0.5F + shake * 0.7F);
			pose.set(Joint.MOUTH, 1.15F + shake * 0.3F).set(Joint.LIDS, 0.72F).set(Joint.BROWS, 0.7F).set(Joint.FROWN, -8.0F).set(Joint.SMILE, 1.0F);
			// His hand on his belly
			pose.left.at(2.8F, 9.2F + shake * 0.3F, -7.6F).elbow(1.0F, 0.5F, 0.4F).turned(0.0F, 180.0F, -68.0F);
			pose.set(Joint.LEFT_OPEN, 1.0F);
		}
	},
	THINK {
		@Override
		void pose(SmithPose pose, Moment now) {
			stand(pose, now);
			// He strokes his beard
			float stroke = Mth.sin(now.age * 0.16F);
			pose.left.at(2.6F, 3.4F + stroke * 0.9F, -8.0F - stroke * 0.3F).elbow(0.8F, 1.0F, -0.1F).turned(-150.0F, 0.0F, 24.0F);
			pose.right.at(-10.2F, 13.0F, -2.6F).elbow(-0.8F, -0.1F, 1.0F).aims(-0.12F, 1.0F, -0.35F);
			pose.set(Joint.GAZE, 0.15F).set(Joint.HEAD_X, -5.0F + stroke).set(Joint.HEAD_Y, 14.0F).set(Joint.HEAD_Z, -7.0F);
			pose.set(Joint.EYES_X, -0.5F).set(Joint.EYES_Y, -0.25F).set(Joint.BROWS, 0.35F).set(Joint.FROWN, 9.0F).set(Joint.LIDS, 0.15F);
			pose.set(Joint.TWIST, 5.0F).set(Joint.LEAN, 1.0F);
		}
	},
	POINT {
		@Override
		void pose(SmithPose pose, Moment now) {
			stand(pose, now);
			// Out, a little too far, and back
			float out = 1.0F - 0.12F * Mth.cos(Math.min(now.since, 14.0F) / 14.0F * Mth.PI * 2.5F) * (1.0F - Math.min(now.since, 14.0F) / 14.0F);
			float bob = Mth.sin(now.age * 0.3F) * 0.25F;
			float yaw = Mth.clamp(now.lookY, -50.0F, 50.0F) * Mth.DEG_TO_RAD;
			float pitch = Mth.clamp(now.lookX, -40.0F, 40.0F) * Mth.DEG_TO_RAD;
			pose.set(Joint.TWIST, 12.0F).set(Joint.LEAN, 7.0F).set(Joint.HEAD_Y, -9.0F).add(Joint.HEAD_X, 1.0F).set(Joint.HEAD_Z, 3.0F);
			speak(pose, now, 0.8F);
			pose.set(Joint.FROWN, 10.0F).set(Joint.BROWS, 0.1F).set(Joint.SMILE, 0.8F).set(Joint.FINGER, 1.0F).set(Joint.LIDS, 0.12F);
			Vector3f way = new Vector3f(-Mth.sin(yaw) * Mth.cos(pitch), Mth.sin(pitch), -Mth.cos(yaw) * Mth.cos(pitch));
			// In front of the shoulder, on the line from there to them
			pose.left.at(6.2F, 3.0F + bob, 0.0F).elbow(0.7F, 1.0F, 0.2F).at.fma(11.0F * out, way);
			pose.left.turn.rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), way);
			pose.hold(pose.left);
		}
	},
	FORGE {
		@Override
		void pose(SmithPose pose, Moment now) {
			hammer(pose, Hammering.FORGE, now);
			pose.set(Joint.FROWN, 14.0F).set(Joint.BROWS, -0.25F);
		}
	},
	/** The tinker's work: her wrench on what stands on the workbench. */
	TINKER {
		@Override
		void pose(SmithPose pose, Moment now) {
			wrench(pose, Hammering.TINKER, now);
		}
	},
	BUILD {
		@Override
		void pose(SmithPose pose, Moment now) {
			wrench(pose, Hammering.BUILD, now);
			pose.set(Joint.FROWN, 10.0F).set(Joint.BROWS, 0.4F).set(Joint.LIDS, 0.1F);
		}
	},
	GIVE {
		@Override
		void pose(SmithPose pose, Moment now) {
			stand(pose, now);
			float lift = Mth.sin(now.age * 0.09F) * 0.3F;
			pose.set(Joint.HAMMER, 0.0F).set(Joint.RIGHT_OPEN, 1.0F).set(Joint.LEFT_OPEN, 1.0F);
			pose.right.at(-4.2F, 6.4F + lift, -10.2F).elbow(-0.7F, 1.0F, 0.2F).turned(-84.0F, -10.0F, 0.0F);
			pose.left.at(4.2F, 6.4F + lift, -10.2F).elbow(0.7F, 1.0F, 0.2F).turned(-84.0F, 10.0F, 0.0F);
			pose.set(Joint.LEAN, 7.0F).set(Joint.HEAD_X, 3.0F).set(Joint.HEAD_Z, 4.0F).set(Joint.BROWS, 0.6F).set(Joint.FROWN, -6.0F).set(Joint.SMILE, 1.0F);
		}
	};

	/** The top of the anvil in front of him, which is one block away and one block high. */
	static final Vector3f ANVIL = new Vector3f(0.0F, 24.0F - 16.0F / SmithAct.SCALE, -16.0F / SmithAct.SCALE);
	/** How high the iron on it is. */
	private static final float IRON = 1.5F;
	/** From where he holds the hammer to the middle of its head, and from there to the end of it. */
	private static final float HANDLE = 10.5F;
	private static final float HAMMER_HEAD = 3.75F;
	/** How high what the tinker works on is, and how far its bolts are from the hand with the wrench. */
	private static final float PIECE = 4.0F;
	private static final float WRENCH = 7.5F;

	/**
	 * @param age   counts all the time, for what never stands still
	 * @param since how long he has been doing this
	 * @param lookX down to whom he looks, in degrees
	 * @param lookY to his right
	 */
	record Moment(float age, float since, float lookX, float lookY) {
	}

	abstract void pose(SmithPose pose, Moment now);

	/** What most of them start from. */
	private static void stand(SmithPose pose, Moment now) {
		float breath = Mth.sin(now.age * 0.085F);
		pose.set(Joint.GAZE, 1.0F).set(Joint.HAMMER, 1.0F).set(Joint.SINK, -0.1F * breath);
		pose.set(Joint.RIGHT_SHOULDER, 0.15F + 0.2F * breath).set(Joint.LEFT_SHOULDER, 0.15F + 0.2F * breath).set(Joint.HEAD_X, 0.6F * breath);
		pose.right.at(-9.6F, 4.4F - 0.2F * breath, -6.0F).elbow(-0.6F, 1.0F, 0.2F).aims(0.1F, -0.8F, 0.6F);
		pose.left.at(8.6F, 12.2F, -3.2F).elbow(1.0F, -0.1F, 0.75F).wrist(10.0F, 0.0F, 22.0F);
	}

	/** The mouth and the head of somebody who talks. */
	private static void speak(SmithPose pose, Moment now, float strength) {
		float words = 0.5F + 0.5F * Mth.sin(now.age * 0.23F + 0.8F * Mth.sin(now.age * 0.11F));
		float syllables = Math.max(0.0F, 0.55F * Mth.sin(now.age * 1.25F) + 0.45F * Mth.sin(now.age * 0.83F + 1.0F) + 0.15F);
		pose.set(Joint.MOUTH, syllables * (0.45F + 0.55F * words));
		pose.add(Joint.HEAD_X, (Mth.sin(now.age * 0.31F) * 2.2F - 1.0F) * strength).add(Joint.HEAD_Y, Mth.sin(now.age * 0.17F) * 3.5F * strength).add(Joint.HEAD_Z, Mth.sin(now.age * 0.12F + 2.0F) * 3.0F * strength);
		pose.set(Joint.BROWS, 0.25F + 0.35F * Mth.sin(now.age * 0.14F)).set(Joint.SMILE, 0.35F);
	}

	private static void hammer(SmithPose pose, Hammering rhythm, Moment now) {
		float pause = rhythm.pause(now.since);
		float height = Math.max(rhythm.height(now.since), 0.4F * pause);
		float hit = (float) Math.exp(-rhythm.since(now.since) * 0.55F);
		pose.set(Joint.HAMMER, 1.0F).set(Joint.TONGS, 1.0F);
		pose.set(Joint.LEAN, 11.0F - 8.0F * height - 3.0F * pause + 1.5F * hit).set(Joint.TWIST, 13.0F * height - 7.0F).set(Joint.TILT, -2.5F * height);
		pose.set(Joint.SINK, 0.5F * hit).set(Joint.RIGHT_SHOULDER, 1.3F * height);
		pose.set(Joint.HEAD_X, 17.0F - 3.0F * height + 5.0F * hit + 6.0F * pause).set(Joint.HEAD_Y, -9.0F * height + 5.0F).set(Joint.HEAD_Z, 7.0F * pause);
		pose.set(Joint.EYES_Y, 0.25F).set(Joint.FROWN, 8.0F).set(Joint.BROWS, -0.1F - 0.2F * hit + 0.5F * pause).set(Joint.LIDS, 0.12F + 0.6F * hit);

		// From the iron up beside his head. The head of the hammer lags behind the hand
		float up = Mth.clamp(height, 0.0F, 1.2F);
		float turned = Math.min(height * 1.1F, 1.15F);
		Vector3f to = new Vector3f(0.4F, ANVIL.y - IRON * 0.8F - HAMMER_HEAD, ANVIL.z);
		Vector3f along = new Vector3f(0.34F, 0.0F, -1.0F).normalize();
		Vector3f low = new Vector3f(to).fma(-HANDLE, along);
		Vector3f high = new Vector3f(-10.4F, -3.6F, -4.2F);
		Hand right = pose.right;
		right.at(Mth.lerp(up, low.x, high.x), Mth.lerp(up, low.y, high.y) - 1.5F * Mth.sin(Math.min(up, 1.0F) * Mth.PI), Mth.lerp(up, low.z, high.z)).elbow(-0.9F, 0.8F, 0.15F);
		right.turn.rotationYXZ((-19.0F * (1.0F - up)) * Mth.DEG_TO_RAD, -122.0F * turned * Mth.DEG_TO_RAD, 0.0F);
		pose.hold(right);

		// The tongs hold the iron, and turn it over when he looks at it
		Vector3f iron = new Vector3f(3.0F, ANVIL.y - IRON * 0.5F - 2.6F * pause, ANVIL.z + 0.6F * pause);
		Vector3f grip = new Vector3f(6.6F, 5.0F - 2.0F * pause, -8.4F);
		pose.left.at(grip.x, grip.y, grip.z).elbow(0.8F, 1.0F, 0.3F).aims(iron.x - grip.x, iron.y - grip.y, iron.z - grip.z);
		pose.hold(pose.left);
	}

	/** One hand holds the piece on the workbench, the other turns the wrench on it, and goes back for the next bit. */
	private static void wrench(SmithPose pose, Hammering rhythm, Moment now) {
		float back = rhythm.height(now.since);
		float pause = rhythm.pause(now.since);
		float hit = (float) Math.exp(-rhythm.since(now.since) * 0.4F);
		float sway = Mth.sin(now.age * 0.06F);
		pose.set(Joint.HAMMER, 1.0F).set(Joint.LEFT_OPEN, 1.0F);
		pose.set(Joint.LEAN, 15.0F - 7.0F * pause).set(Joint.TWIST, 6.0F - 5.0F * back).set(Joint.TILT, sway).set(Joint.SINK, 0.4F * hit).set(Joint.RIGHT_SHOULDER, 0.5F * back);
		pose.set(Joint.HEAD_X, 14.0F - 9.0F * pause).set(Joint.HEAD_Y, 3.0F * sway + 6.0F * pause).set(Joint.HEAD_Z, -5.0F + 14.0F * pause);
		pose.set(Joint.EYES_Y, 0.2F).set(Joint.BROWS, 0.1F + 0.4F * pause).set(Joint.LIDS, 0.3F * hit).set(Joint.MOUTH, 0.15F * pause);
		// The jaws stay on the bolt, and the handle goes around it
		Vector3f bolt = new Vector3f(-1.2F, ANVIL.y - PIECE - 0.4F, ANVIL.z + 0.8F);
		float angle = (62.0F + 58.0F * Mth.clamp(back, 0.0F, 1.0F)) * Mth.DEG_TO_RAD;
		Vector3f along = new Vector3f(Mth.sin(angle), -0.12F - 0.25F * pause, -Mth.cos(angle)).normalize();
		Vector3f grip = new Vector3f(bolt).fma(-WRENCH, along);
		pose.right.at(grip.x, grip.y - 1.5F * pause, grip.z).elbow(-0.8F, 0.9F, 0.4F).aims(along.x, along.y, along.z);
		pose.hold(pose.right);
		pose.right.at.x /= TinkerModel.SHOULDERS;
		pose.left.at(3.6F, ANVIL.y - 2.2F - 0.5F * pause, ANVIL.z + 1.6F).elbow(0.9F, 0.8F, 0.4F).turned(-70.0F, 38.0F, 0.0F);
		pose.hold(pose.left);
		pose.left.at.x /= TinkerModel.SHOULDERS;
	}

	/** Where the iron is on the anvil or in the tongs. */
	static Matrix4f iron(SmithPose pose, Matrix4f tongs, float inTongs) {
		Matrix4f lying = new Matrix4f().translation(ANVIL.x, ANVIL.y, ANVIL.z);

		if (inTongs <= 0.0F) {
			return lying;
		}

		Matrix4f held = new Matrix4f(tongs).translate(0.0F, 0.75F, -HANDLE + 0.8F).rotateY(0.35F).translate(-2.6F, 0.0F, 0.0F);
		Vector3f at = lying.getTranslation(new Vector3f()).lerp(held.getTranslation(new Vector3f()), inTongs);
		Quaternionf turn = lying.getNormalizedRotation(new Quaternionf()).slerp(held.getNormalizedRotation(new Quaternionf()), inTongs);
		return new Matrix4f().translationRotate(at, turn);
	}
}
