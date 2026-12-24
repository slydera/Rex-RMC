package io.github.slydera.rex.client.mine;

import io.github.slydera.rex.mine.MineWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** The glow of the roots of the World Tree, which lets players see in the mine without torches. */
public final class MineLight {
	private static final Vector3fc NIGHT_VISION = new Vector3f(1.0F, 1.0F, 1.0F);
	private static final Vector3fc GLOW = new Vector3f(0.80F, 0.78F, 0.84F);
	/** The glow gets stronger down to this depth, where daylight no longer reaches. */
	private static final double FULL_DEPTH = 30.0;

	private MineLight() {
	}

	public static Vector3fc ambient(Vector3fc usual, Vec3 camera) {
		Minecraft client = Minecraft.getInstance();
		MineWorld world = client.level == null ? null : MineWorld.of(client.level);

		if (world == null) {
			return usual;
		}

		if (NightVision.isOn()) {
			return NIGHT_VISION;
		}

		float share = (float) Mth.clamp((world.blueprint().layerTop() - camera.y) / FULL_DEPTH, 0.0, 1.0);
		return share == 0.0F ? usual : usual.lerp(GLOW, share, new Vector3f());
	}
}
