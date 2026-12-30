package io.github.slydera.rex.client.smith;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where the camera is in a talk with a shopkeeper. Places are given from where they stand: how far in front of them, how far
 * to their right and how high. The anvil or workbench is 1 block in front of them, the fire or the shelves behind them.
 */
enum Shot {
	/** Comes closer from where the player stands. */
	ARRIVE {
		@Override
		View view(Stage stage, float move) {
			return stage.face(Mth.lerp(move, 2.7F, 2.05F), Mth.lerp(move, 0.75F, 0.6F), 1.72, 0.0, 0.0, 1.5, Mth.lerp(move, 50.0F, 44.0F));
		}
	},
	/** The face. */
	CLOSE {
		@Override
		View view(Stage stage, float move) {
			return stage.face(Mth.lerp(move, 1.85F, 1.65F), 0.62, 1.7, 0.0, 0.0, 1.56, 38.0F);
		}
	},
	/** From below, over the anvil. */
	ANVIL {
		@Override
		View view(Stage stage, float move) {
			return stage.face(Mth.lerp(move, 2.6F, 2.3F), Mth.lerp(move, 0.8F, 1.05F), 1.16, 0.2, 0.0, 1.42, 46.0F);
		}
	},
	/** Past the fire. */
	HEARTH {
		@Override
		View view(Stage stage, float move) {
			return stage.face(Mth.lerp(move, 1.9F, 1.5F), Mth.lerp(move, 1.55F, 1.3F), Mth.lerp(move, 1.8F, 1.65F), -1.6, -0.35, 1.35, 50.0F);
		}
	},
	/** The whole forge. */
	WIDE {
		@Override
		View view(Stage stage, float move) {
			return stage.view(Mth.lerp(move, 4.6F, 3.8F), Mth.lerp(move, 2.2F, 1.9F), Mth.lerp(move, 2.6F, 2.3F), 0.0, 0.0, 1.2, 50.0F);
		}
	},
	/** Past the player, who is on the right, below the answers. */
	SHOULDER {
		@Override
		View view(Stage stage, float move) {
			Vec3 to = stage.toSmith();
			Vec3 left = new Vec3(to.z, 0.0, -to.x);
			Vec3 pos = stage.eyes().subtract(to.scale(Mth.lerp(move, 1.35F, 1.15F))).add(left.scale(0.9)).add(0.0, 0.22, 0.0);
			return new View(pos, stage.head().add(left.scale(-0.14 * stage.eyes().distanceTo(stage.head()) - 0.2)).add(0.0, -0.15, 0.0), 44.0F, stage.eyes());
		}
	},
	/** The face of the player. */
	PLAYER {
		@Override
		View view(Stage stage, float move) {
			Vec3 to = stage.toSmith();
			Vec3 left = new Vec3(to.z, 0.0, -to.x);
			double distance = Math.min(1.9, stage.eyes().distanceTo(stage.head()) - 0.75) - 0.15 * move;
			return new View(stage.eyes().add(to.scale(distance)).add(left.scale(0.55 * stage.side())).add(0.0, 0.12, 0.0), stage.eyes().add(0.0, -0.1, 0.0), 46.0F, stage.eyes());
		}
	},
	/** Both of them, from the side. */
	BOTH {
		@Override
		View view(Stage stage, float move) {
			Vec3 middle = stage.head().add(stage.eyes()).scale(0.5);
			double away = Math.max(2.4, stage.head().distanceTo(stage.eyes())) - 0.2 * move;
			Vec3 to = stage.toSmith();
			Vec3 pos = middle.add(new Vec3(to.z, 0.0, -to.x).scale(away * stage.side())).add(0.0, 0.1, 0.0);
			return new View(pos, middle.add(0.0, -0.25, 0.0), 57.0F, stage.head());
		}
	},
	/** The hammer on the anvil. */
	BLOWS {
		@Override
		View view(Stage stage, float move) {
			return stage.view(Mth.lerp(move, 2.35F, 2.15F), Mth.lerp(move, 1.0F, 0.85F), 1.3, 0.55, 0.0, 1.22, 48.0F);
		}
	},
	/** The same from the front and closer. */
	HEAT {
		@Override
		View view(Stage stage, float move) {
			return stage.view(Mth.lerp(move, 2.5F, 2.2F), 0.65, 1.95, 0.2, 0.0, 1.35, 44.0F);
		}
	},
	/** What the blacksmith has made, above the anvil. */
	REVEAL {
		@Override
		View view(Stage stage, float move) {
			return stage.view(Mth.lerp(move, 2.45F, 1.95F), Mth.lerp(move, 2.25F, 2.4F), 1.6, 0.8, 0.0, 1.78, 47.0F);
		}
	};

	/** @param from the camera has to be seen from there, so that it is never in or behind a wall */
	record View(Vec3 pos, Vec3 target, float fov, Vec3 from) {
	}

	/**
	 * @param feet    where the blacksmith stands
	 * @param head    their eyes
	 * @param forward where they face
	 * @param eyes    of the player
	 * @param tall    how much higher their face is than the blacksmith's
	 * @param side    1 for the blacksmith's right, or -1 for the mirrored picture from their left
	 */
	record Stage(Vec3 feet, Vec3 head, Vec3 forward, Vec3 eyes, double tall, int side) {
		Vec3 at(double forward, double right, double up) {
			Vec3 sideways = new Vec3(-this.forward.z, 0.0, this.forward.x).scale(right * this.side);
			return this.feet.add(this.forward.scale(forward)).add(sideways).add(0.0, up, 0.0);
		}

		View view(double forward, double right, double up, double targetForward, double targetRight, double targetUp, float fov) {
			return new View(this.at(forward, right, up), this.at(targetForward, targetRight, targetUp), fov, this.head);
		}

		/** The same for a shot in which the face matters. */
		View face(double forward, double right, double up, double targetForward, double targetRight, double targetUp, float fov) {
			return this.view(forward, right, up + this.tall * 0.8, targetForward, targetRight, targetUp + this.tall, fov);
		}

		/** The direction from the player to the blacksmith, without its height. */
		Vec3 toSmith() {
			Vec3 way = this.head.subtract(this.eyes).multiply(1.0, 0.0, 1.0);
			return way.lengthSqr() < 0.01 ? this.forward.scale(-1.0) : way.normalize();
		}

		Stage mirrored() {
			return new Stage(this.feet, this.head, this.forward, this.eyes, this.tall, -this.side);
		}
	}

	/** Whether it is the same from both sides. The others stay on the smith's left, as the hammer in their right hand would hide the face. */
	boolean hasNoSide() {
		return this == WIDE || this == BOTH || this == PLAYER;
	}

	/** Whether the player can be in the picture. While the blacksmith works, a head at its edge would only be in the way. */
	boolean showsPlayer() {
		return this != BLOWS && this != HEAT && this != REVEAL;
	}

	/** @param move from 0 to 1 while the shot goes on */
	abstract View view(Stage stage, float move);
}
