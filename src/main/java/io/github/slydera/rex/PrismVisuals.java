package io.github.slydera.rex;

import com.mojang.math.Transformation;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Display entities, colours, particles and sounds of the abilities. */
public final class PrismVisuals {
	/** Scoreboard tag on every effect display. */
	public static final String TAG = "rex_effect";
	/** Red to violet. */
	public static final int[] RAINBOW = {0xFF3B3B, 0xFF9A2E, 0xFFE93B, 0x4BFF5C, 0x3BA7FF, 0x5B4BFF, 0xC04BFF};

	private PrismVisuals() {
	}

	/**
	 * A vanilla item display to the client. The server never writes it to disk, so an effect can't outlive a crash,
	 * a chunk unload or a restart.
	 */
	private static final class EffectDisplay extends Display.ItemDisplay {
		private EffectDisplay(ServerLevel level) {
			super(EntityTypes.ITEM_DISPLAY, level);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** Spawns a mesh. Use {@link ActiveEffect#spawn} instead, which also removes it. */
	static Display.ItemDisplay spawn(ServerLevel level, String mesh, int rgb, Vec3 pos, Transformation transformation) {
		Display.ItemDisplay display = new EffectDisplay(level);
		display.setItemStack(RexItems.effectStack(mesh, rgb));
		display.setItemTransform(ItemDisplayContext.NONE);
		display.setBrightnessOverride(Brightness.FULL_BRIGHT);
		display.setViewRange(2.0F);
		display.setPosRotInterpolationDuration(2);
		display.setTransformation(transformation);
		display.addTag(TAG);
		display.snapTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
		level.addFreshEntity(display);
		return display;
	}

	/** Moves smoothly to the transformation. Has no smoothing in the tick in which the display was spawned. */
	static void animate(Display display, Transformation target, int ticks) {
		display.setTransformationInterpolationDuration(ticks);
		display.setTransformationInterpolationDelay(0);
		display.setTransformation(target);
	}

	static void recolor(Display.ItemDisplay display, String mesh, int rgb) {
		display.setItemStack(RexItems.effectStack(mesh, rgb));
	}

	static Transformation scale(float x, float y, float z) {
		return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(x, y, z), new Quaternionf());
	}

	/** Same size on all sides, turned around the vertical axis. */
	static Transformation spun(float size, float degrees) {
		return new Transformation(new Vector3f(), new Quaternionf().rotationY(degrees * Mth.DEG_TO_RAD), new Vector3f(size), new Quaternionf());
	}

	/** Points the mesh's +Z along the direction, after rolling it around +Z. */
	static Transformation along(Vec3 direction, float width, float length, float rollDegrees) {
		Vector3f to = direction.toVector3f().normalize();
		Quaternionf rotation = new Quaternionf().rotationTo(new Vector3f(0.0F, 0.0F, 1.0F), to).rotateZ(rollDegrees * Mth.DEG_TO_RAD);
		return new Transformation(new Vector3f(), rotation, new Vector3f(width, width, length), new Quaternionf());
	}

	/** A bright colour from anywhere on the wheel; 1 is a full turn. */
	static int hue(float turns) {
		return Mth.hsvToRgb(turns - Mth.floor(turns), 0.75F, 1.0F) & 0xFFFFFF;
	}

	static void dust(ServerLevel level, int rgb, Vec3 pos, int count, double spread) {
		level.sendParticles(new DustParticleOptions(rgb, 1.0F), pos.x, pos.y, pos.z, count, spread, spread, spread, 0.0);
	}

	static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
		level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
	}
}
