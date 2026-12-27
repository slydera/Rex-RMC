package io.github.slydera.rex.client.pickaxes;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.slydera.rex.client.PrismMeshRenderer;
import io.github.slydera.rex.client.ui.ModelView;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Small moving pictures of the abilities, made of the same models that fly around when they go off. Each fits in a block. */
final class AbilityModels {
	/** Draws the ability as it is this many seconds after the game has started. */
	@FunctionalInterface
	interface Model {
		void submit(PoseStack pose, SubmitNodeCollector collector, float seconds);
	}

	private static final int WHITE = 0xFFFFFF;
	/** Red to violet. */
	private static final int[] RAINBOW = {0xFF3B3B, 0xFF9A2E, 0xFFE93B, 0x4BFF5C, 0x3BA7FF, 0x5B4BFF, 0xC04BFF};
	/** Where the ray of Light Refraction bounces. */
	private static final Vector3f[] BOUNCES = {
			new Vector3f(-0.46F, -0.1F, 0.0F), new Vector3f(-0.26F, 0.4F, 0.0F), new Vector3f(-0.08F, -0.38F, 0.0F), new Vector3f(0.14F, 0.3F, 0.0F),
			new Vector3f(0.26F, -0.3F, 0.0F), new Vector3f(0.46F, 0.16F, 0.0F)
	};

	private AbilityModels() {
	}

	static final Model REFRACTION = (pose, collector, seconds) -> {
		// The ray runs along its way, stays for a moment and gets thinner until it is gone
		float time = seconds * 5.0F % (BOUNCES.length + 5.0F) + 0.4F;
		float left = Mth.clamp((BOUNCES.length + 5.4F - time) / 1.5F, 0.0F, 1.0F);

		for (int i = 0; i < BOUNCES.length - 1; i++) {
			float grown = Mth.clamp(time - i, 0.0F, 1.0F);

			if (grown > 0.0F && left > 0.0F) {
				Vector3f way = new Vector3f(BOUNCES[i + 1]).sub(BOUNCES[i]);
				along(pose, collector, "beam", RAINBOW[(i * 2 + 4) % RAINBOW.length], BOUNCES[i], way, 0.1F * left, way.length() * grown, 0.0F);
			}
		}
	};

	static final Model SHOTGUN = (pose, collector, seconds) -> {
		// The next shot goes off when the last one is halfway, so that there is always something to see
		volley(pose, collector, seconds * 0.45F % 1.0F, seconds);
		volley(pose, collector, (seconds * 0.45F + 0.5F) % 1.0F, seconds);
	};

	static final Model BEAM = (pose, collector, seconds) -> {
		int color = Mth.hsvToRgb(seconds * 0.3F % 1.0F, 0.75F, 1.0F) & WHITE;
		float width = 0.26F + 0.03F * Mth.sin(seconds * 9.0F);
		along(pose, collector, "beam", color, new Vector3f(-0.26F, -0.2F, 0.0F), new Vector3f(0.8F, 0.6F, 0.0F), width, 0.95F, seconds * 40.0F);
		upright(pose, collector, "prism", WHITE, -0.26F, -0.2F, 0.0F, 0.5F, 0.5F, seconds * 90.0F);
	};

	static final Model BURST = (pose, collector, seconds) -> {
		upright(pose, collector, "prism", WHITE, 0.0F, 0.0F, 0.0F, 0.55F, 0.55F, seconds * 120.0F);

		for (int i = 0; i < 8; i++) {
			float way = (seconds * 0.45F + i / 8.0F) % 1.0F;
			// Not in order, so that they don't look like a spiral
			float around = (i * 3 % 8) * Mth.TWO_PI / 8.0F + 0.3F;
			float size = 0.17F * Math.min(1.0F, Math.min(way * 6.0F, (1.0F - way) * 5.0F));
			upright(pose, collector, "orb", RAINBOW[i % RAINBOW.length], Mth.cos(around) * way * 0.46F, Mth.sin(around) * way * 0.46F, 0.2F, size, size, 0.0F);
		}
	};

	static final Model PYRAMID = (pose, collector, seconds) -> {
		// It grows, stays a while and starts again
		float time = seconds * 0.4F % 1.0F;
		float grown = Mth.clamp(time * 4.0F, 0.0F, 1.0F) * Mth.clamp((1.0F - time) * 10.0F, 0.0F, 1.0F);
		pose.pushPose();
		pose.rotate(new Quaternionf().rotationX(0.35F));
		upright(pose, collector, "pyramid", 0xB45CFF, 0.0F, -0.36F, 0.0F, 0.6F, 0.82F * Math.max(grown, 0.02F), 30.0F + seconds * 25.0F);
		pose.popPose();
	};

	static final Model TUNNEL = (pose, collector, seconds) -> {
	};

	static final Model CHAOTIZATION = (pose, collector, seconds) -> {
		upright(pose, collector, "prism", WHITE, 0.0F, 0.0F, 0.0F, 0.85F, 0.85F, seconds * 60.0F);

		for (int i = 0; i < RAINBOW.length; i++) {
			float around = i * Mth.TWO_PI / RAINBOW.length + seconds * 1.6F;
			Vector3f from = new Vector3f(Mth.cos(around) * 0.38F, Mth.sin(around * 2.0F) * 0.07F, Mth.sin(around) * 0.38F);
			along(pose, collector, "shard", RAINBOW[i], from, new Vector3f(-Mth.sin(around), 0.0F, Mth.cos(around)), 0.42F, 0.24F, seconds * 160.0F);
		}
	};

	/** @param way how far the shards have come, from 0 to 1 */
	private static void volley(PoseStack pose, SubmitNodeCollector collector, float way, float seconds) {
		float size = Math.min(1.0F, Math.min(way * 8.0F, (1.0F - way) * 5.0F));

		for (int i = 0; i < RAINBOW.length; i++) {
			// One in the middle and six around it, all away from the lower left
			float around = i * Mth.TWO_PI / 6.0F;
			float aside = i == 6 ? 0.0F : 0.6F;
			Vector3f direction = new Vector3f(0.8F, 0.6F, 0.0F)
					.add(new Vector3f(-0.6F, 0.8F, 0.0F).mul(Mth.cos(around) * aside))
					.add(0.0F, 0.0F, Mth.sin(around) * aside)
					.normalize();
			Vector3f from = new Vector3f(direction).mul(0.1F + way * 0.8F).add(-0.44F, -0.36F, 0.0F);
			along(pose, collector, "shard", RAINBOW[i], from, direction, 0.6F * size, 0.4F * size, seconds * 200.0F);
		}
	}

	/** The scene as it is right now. */
	static ModelView.Scene now(Model model) {
		float seconds = Util.getMillis() % 86_400_000L / 1000.0F;
		return (pose, collector) -> model.submit(pose, collector, seconds);
	}

	/** Points the model's z axis to where it goes. */
	private static void along(PoseStack pose, SubmitNodeCollector collector, String mesh, int rgb, Vector3f from, Vector3f direction, float width, float length, float rollDegrees) {
		pose.pushPose();
		pose.translate(from.x, from.y, from.z);
		pose.rotate(new Quaternionf().rotationTo(new Vector3f(0.0F, 0.0F, 1.0F), direction).rotateZ(rollDegrees * Mth.DEG_TO_RAD));
		pose.scale(width, width, length);
		submit(pose, collector, mesh, rgb);
		pose.popPose();
	}

	private static void upright(PoseStack pose, SubmitNodeCollector collector, String mesh, int rgb, float x, float y, float z, float width, float height, float degrees) {
		pose.pushPose();
		pose.translate(x, y, z);
		pose.rotate(new Quaternionf().rotationY(degrees * Mth.DEG_TO_RAD));
		pose.scale(width, height, width);
		submit(pose, collector, mesh, rgb);
		pose.popPose();
	}

	private static void submit(PoseStack pose, SubmitNodeCollector collector, String mesh, int rgb) {
		PrismMeshRenderer.submit(mesh, rgb, 1.0F, pose, collector, LightCoordsUtil.FULL_BRIGHT);
	}
}
