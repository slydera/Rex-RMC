package io.github.slydera.rex.client;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

/**
 * Draws a {@link PrismMesh} around the origin of the pose it is given.
 *
 * <p>Item rendering moves that origin by half a block, and item displays also turn it around, so the item definitions
 * undo both in their {@code transformation}.
 */
public final class PrismMeshRenderer implements SpecialModelRenderer<PrismMeshRenderer.Argument> {
	private static final Identifier TEXTURE = RexClient.id("textures/misc/white.png");
	private static final int WHITE = 0xFFFFFF;
	private static final double RAINBOW_SECONDS = 4.0;
	private static final double PULSES_PER_SECOND = 0.45;
	/** What has only just grown glows like hot metal, for this part of the whole time. */
	private static final float FRESH = 0.07F;
	private static final int HOT = 0xFFF6C8;
	/** Covers every effect mesh, including the beam that reaches to z = 1. */
	private static final Vector3fc[] EFFECT_CORNERS = PrismMesh.boxCorners(new Vector3f(-0.5F), new Vector3f(0.5F, 1.0F, 1.0F));

	private final @Nullable String fixedMesh;

	private PrismMeshRenderer(@Nullable String fixedMesh) {
		this.fixedMesh = fixedMesh;
	}

	@Override
	public @Nullable Argument extractArgument(ItemStack stack) {
		CustomModelData data = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY);
		String mesh = this.fixedMesh != null ? this.fixedMesh : data.getString(0);
		return mesh == null ? null : new Argument(mesh, Objects.requireNonNullElse(data.getColor(0), WHITE) & WHITE);
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		PrismMesh mesh = this.fixedMesh == null ? null : PrismMeshes.get(this.fixedMesh);

		for (Vector3fc corner : mesh == null ? EFFECT_CORNERS : mesh.corners()) {
			output.accept(corner);
		}
	}

	@Override
	public void submit(
			@Nullable Argument argument,
			PoseStack poseStack,
			SubmitNodeCollector collector,
			int lightCoords,
			int overlayCoords,
			boolean hasFoil,
			int outlineColor
	) {
		if (argument != null) {
			submit(argument.mesh(), argument.tint(), 1.0F, poseStack, collector, lightCoords, overlayCoords, hasFoil, outlineColor, false);
		}
	}

	/**
	 * Also for block entities.
	 *
	 * @param shown how much of the mesh has grown, from 0 to 1
	 */
	public static void submit(String name, int tint, float shown, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords) {
		submit(name, tint, shown, poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, false, 0, !ShaderPacks.inShadows());
	}

	/** For what players wear. They are also drawn on screens, where the camera isn't at the origin of the pose. */
	public static void submitWorn(String name, int tint, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, int outlineColor) {
		submit(name, tint, 1.0F, poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, false, outlineColor, false);
	}

	/** On a screen, where nothing is ever dark. There the camera is far away and not at the origin of the pose. */
	public static void submitOnScreen(String name, int tint, PoseStack poseStack, SubmitNodeCollector collector) {
		submit(name, tint, 1.0F, poseStack, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, false, 0, false);
	}

	private static void submit(
			String name, int tint, float shown, PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, int overlayCoords, boolean hasFoil,
			int outlineColor, boolean inLevel
	) {
		PrismMesh mesh = PrismMeshes.get(name);

		if (mesh == null) {
			return;
		}

		double seconds = System.nanoTime() / 1.0E9;

		for (PrismMesh.Layer layer : PrismMesh.Layer.values()) {
			PrismMesh.Part[] parts = mesh.parts(layer);

			if (parts.length == 0) {
				continue;
			}

			RenderType type = switch (layer) {
			case SOLID -> hasFoil ? RenderTypes.entitySolidGlint(TEXTURE) : RenderTypes.entitySolid(TEXTURE);
			// These two vanilla types have no directional shading, so they stay fully bright from every angle
			case GLOW -> RenderTypes.beaconBeam(TEXTURE, false);
			case TRANSLUCENT -> RenderTypes.eyes(TEXTURE);
			};
			int light = layer == PrismMesh.Layer.SOLID ? lightCoords : LightCoordsUtil.FULL_BRIGHT;
			// The eyes type hides back faces, so the translucent layer adds them itself
			boolean bothSides = layer == PrismMesh.Layer.TRANSLUCENT;
			collector.submitCustomGeometry(
					poseStack, type, (pose, buffer) -> draw(parts, shown, pose, buffer, tint, light, overlayCoords, seconds, 0, bothSides, inLevel && layer == PrismMesh.Layer.SOLID)
			);

			if (outlineColor != 0 && layer != PrismMesh.Layer.TRANSLUCENT) {
				collector.submitCustomGeometry(
						poseStack, RenderTypes.outline(TEXTURE), (pose, buffer) -> draw(parts, shown, pose, buffer, WHITE, light, overlayCoords, seconds, outlineColor, false, false)
				);
			}
		}
	}

	/**
	 * Draws the parts, all in {@code flatColor} when that is not 0.
	 *
	 * @param inLevel whether the pose starts at the camera, so that what faces away from it can be left out
	 */
	private static void draw(
			PrismMesh.Part[] parts, float shown, PoseStack.Pose pose, VertexConsumer buffer, int tint, int light, int overlay, double seconds, int flatColor,
			boolean bothSides, boolean inLevel
	) {
		Matrix4f position = new Matrix4f();
		Matrix3f normal = new Matrix3f();
		Matrix3f rotation = new Matrix3f();

		for (PrismMesh.Part part : parts) {
			position.set(pose.pose());
			normal.set(pose.normal());

			if (part.spins()) {
				rotation.rotationXYZ(angle(part.spin().x, seconds), angle(part.spin().y, seconds), angle(part.spin().z, seconds));
				normal.mul(rotation);
				Vector3f pivot = part.pivot();
				position.translate(pivot).mul(new Matrix4f(rotation)).translate(-pivot.x, -pivot.y, -pivot.z);
			}

			int vertices = part.quads(shown) * 4;
			int partTint = part.tinted() ? tint : WHITE;
			float hueShift = (float) (seconds / RAINBOW_SECONDS % 1.0);
			drawPart(part, position, normal, buffer, partTint, light, overlay, hueShift, flatColor, false, vertices, shown, seconds, inLevel);

			if (bothSides) {
				drawPart(part, position, normal, buffer, partTint, light, overlay, hueShift, flatColor, true, vertices, shown, seconds, false);
			}
		}
	}

	private static void drawPart(
			PrismMesh.Part part, Matrix4f m, Matrix3f n, VertexConsumer buffer, int tint, int light, int overlay, float hueShift, int flatColor,
			boolean reversed, int vertices, float shown, double seconds, boolean inLevel
	) {
		float[] geometry = part.geometry();
		int[] colors = part.colors();
		int tintRed = tint >> 16 & 255;
		int tintGreen = tint >> 8 & 255;
		int tintBlue = tint & 255;

		for (int index = 0; index < vertices; index++) {
			if (inLevel && (index & 3) == 0 && facesAway(geometry, index * PrismMesh.Part.STRIDE, m)) {
				index += 3;
				continue;
			}

			// Flipping the low two bits walks each quad backwards
			int vertex = reversed ? index ^ 3 : index;
			int i = vertex * PrismMesh.Part.STRIDE;
			float x = geometry[i];
			float y = geometry[i + 1];
			float z = geometry[i + 2];
			float nx = geometry[i + 3];
			float ny = geometry[i + 4];
			float nz = geometry[i + 5];
			int color = colors[vertex];
			float time = part.times() == null ? 0.0F : part.times()[vertex / 4];

			if (flatColor != 0) {
				color = flatColor;
			} else {
				if (part.rainbow()) {
					color = shiftHue(color, hueShift);
				}

				if (tint != WHITE) {
					color = color & 0xFF000000
							| (color >> 16 & 255) * tintRed / 255 << 16
							| (color >> 8 & 255) * tintGreen / 255 << 8
							| (color & 255) * tintBlue / 255;
				}

				if (part.pulse()) {
					color = pulse(color, time, seconds);
				}

				if (shown < 1.0F && shown - time < FRESH && part.times() != null) {
					color = ARGB.srgbLerp((shown - time) / FRESH, color & 0xFF000000 | HOT, color);
				}
			}

			float normalX = n.m00 * nx + n.m10 * ny + n.m20 * nz;
			float normalY = n.m01 * nx + n.m11 * ny + n.m21 * nz;
			float normalZ = n.m02 * nx + n.m12 * ny + n.m22 * nz;
			float length = (float) Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
			float scale = length > 1.0E-6F ? 1.0F / length : 0.0F;

			// The texture is plain white, so the UVs only place the enchantment glint
			buffer.addVertex(
					m.m00() * x + m.m10() * y + m.m20() * z + m.m30(),
					m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
					m.m02() * x + m.m12() * y + m.m22() * z + m.m32(),
					color, x + z, y, overlay, light, normalX * scale, normalY * scale, normalZ * scale
			);
		}
	}

	/** Whether the camera, which is at the origin, only sees the back of this quad. Its normals may be softened, so this goes by its corners. */
	private static boolean facesAway(float[] geometry, int quad, Matrix4f m) {
		int b = quad + PrismMesh.Part.STRIDE;
		int c = b + PrismMesh.Part.STRIDE;
		int d = c + PrismMesh.Part.STRIDE;
		Vector3f corner = m.transformPosition(geometry[quad], geometry[quad + 1], geometry[quad + 2], new Vector3f());
		Vector3f across = m.transformDirection(geometry[c] - geometry[quad], geometry[c + 1] - geometry[quad + 1], geometry[c + 2] - geometry[quad + 2], new Vector3f());
		Vector3f other = m.transformDirection(geometry[d] - geometry[b], geometry[d + 1] - geometry[b + 1], geometry[d + 2] - geometry[b + 2], new Vector3f());
		return across.cross(other).dot(corner) > 0.0F;
	}

	/** Two short waves of light at a time, on their way to the end of the mesh. */
	private static int pulse(int color, float time, double seconds) {
		float place = (float) ((time * 2.0 - seconds * PULSES_PER_SECOND) % 1.0 + 1.0) % 1.0F;
		float wave = place > 0.7F ? (place - 0.7F) / 0.3F : Math.max(0.0F, 1.0F - place / 0.08F);
		int dimmed = ARGB.srgbLerp(0.12F, color, color & 0xFF000000);
		return ARGB.srgbLerp(wave * wave * 0.85F, dimmed, color | WHITE);
	}

	private static float angle(float degreesPerSecond, double seconds) {
		return (float) Math.toRadians(degreesPerSecond * seconds % 360.0);
	}

	/** Moves a colour around the colour wheel by {@code shift} turns, keeping its brightness and saturation. */
	private static int shiftHue(int argb, float shift) {
		int red = argb >> 16 & 255;
		int green = argb >> 8 & 255;
		int blue = argb & 255;
		int max = Math.max(red, Math.max(green, blue));
		int min = Math.min(red, Math.min(green, blue));
		float range = max - min;

		if (range == 0.0F) {
			return argb;
		}

		float hue;

		if (max == red) {
			hue = (green - blue) / range;
		} else if (max == green) {
			hue = 2.0F + (blue - red) / range;
		} else {
			hue = 4.0F + (red - green) / range;
		}

		hue += shift * 6.0F;
		return argb & 0xFF000000 | hueChannel(hue + 2.0F, min, range) << 16 | hueChannel(hue, min, range) << 8 | hueChannel(hue - 2.0F, min, range);
	}

	private static int hueChannel(float hue, int min, float range) {
		float wrapped = hue - 6.0F * (float) Math.floor(hue / 6.0F);
		float amount = Math.clamp(2.0F - Math.abs(wrapped - 2.0F), 0.0F, 1.0F);
		return min + Math.round(range * amount);
	}

	record Argument(String mesh, int tint) {
	}

	record Unbaked(Optional<String> mesh) implements SpecialModelRenderer.Unbaked<Argument> {
		static final MapCodec<Unbaked> MAP_CODEC = Codec.STRING.optionalFieldOf("mesh").xmap(Unbaked::new, Unbaked::mesh);

		@Override
		public SpecialModelRenderer<Argument> bake(SpecialModelRenderer.BakingContext context) {
			return new PrismMeshRenderer(this.mesh.orElse(null));
		}

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}
	}
}
