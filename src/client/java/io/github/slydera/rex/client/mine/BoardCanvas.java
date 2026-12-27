package io.github.slydera.rex.client.mine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.client.OverShaders;
import io.github.slydera.rex.client.ShaderPacks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws on the screen of the Teleportation Board: boxes with round corners, blocks and text, all of them as bright as at day.
 * It collects them first, so that the game gets everything that looks alike at once. Shader packs would change the colours, so
 * with one it is drawn on top of their picture.
 */
final class BoardCanvas {
	private static final RenderType SOLID = RenderTypes.beaconBeam(RexMod.id("textures/misc/white.png"), false);
	private static final RenderType CLEAR = RenderTypes.beaconBeam(RexMod.id("textures/misc/white.png"), true);
	private static final RenderType GLOW = RenderTypes.beaconBeam(RexMod.id("textures/gui/loom/glow.png"), true);
	private static final RenderType BLOCKS = RenderTypes.beaconBeam(TextureAtlas.LOCATION_BLOCKS, false);
	/** Points of each round corner. */
	private static final int CORNER = 5;
	private static final int POINTS = 4 * CORNER;
	/** How much larger the shape behind a block is, in blocks. */
	private static final float OUTLINE = 0.028F;
	/** The dark edge around letters, in the font's own measure. */
	private static final float EDGE = 0.75F;
	private static final int EDGE_COLOR = 0x050B06;

	/** What is drawn first. Everything within one of these is sorted by the game as it likes. */
	enum Pass {
		SOLID, CLEAR, EDGES, TEXT, OVER
	}

	private record Kind(Pass pass, RenderType type) {
	}

	private record Painting(PoseStack.Pose pose, SubmitNodeCollector.CustomGeometryRenderer renderer) {
	}

	/** A box on the screen with round corners. */
	record Box(float x0, float y0, float x1, float y1, float radius) {
		/** @param by how much larger it gets on each side */
		Box grow(float by) {
			return new Box(this.x0 - by, this.y0 - by, this.x1 + by, this.y1 + by, Math.max(0.0F, this.radius + by));
		}

		/** The points around it, counterclockwise from the right. */
		private float x(int point) {
			int corner = point % POINTS / CORNER;
			float middle = corner == 0 || corner == 3 ? this.x1 - this.radius : this.x0 + this.radius;
			return middle + Mth.cos(angle(point)) * this.radius;
		}

		private float y(int point) {
			int corner = point % POINTS / CORNER;
			float middle = corner < 2 ? this.y1 - this.radius : this.y0 + this.radius;
			return middle + Mth.sin(angle(point)) * this.radius;
		}

		private static float angle(int point) {
			int at = point % POINTS;
			return (at / CORNER + at % CORNER / (CORNER - 1.0F)) * Mth.HALF_PI;
		}
	}

	private final Map<Kind, List<Painting>> paintings = new LinkedHashMap<>();
	private final PoseStack poseStack;
	/** The size of a pixel of the player's screen here, in blocks. Edges are blurred by that much, so that they aren't jagged. */
	private final float pixel;

	BoardCanvas(PoseStack poseStack, float pixel) {
		this.poseStack = poseStack;
		this.pixel = pixel;
	}

	private void paint(Pass pass, RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer) {
		this.paintings.computeIfAbsent(new Kind(pass, type), any -> new ArrayList<>()).add(new Painting(this.poseStack.last().copy(), renderer));
	}

	void submit(SubmitNodeCollector collector) {
		for (Pass pass : Pass.values()) {
			this.paintings.forEach((kind, list) -> {
				if (kind.pass != pass) {
					return;
				}

				SubmitNodeCollector.CustomGeometryRenderer all = (pose, buffer) -> list.forEach(painting -> painting.renderer.render(painting.pose, buffer));

				if (ShaderPacks.inUse()) {
					OverShaders.submit(this.poseStack, kind.type, all);
				} else {
					collector.order(pass.ordinal()).submitCustomGeometry(this.poseStack, kind.type, all);
				}
			});
		}
	}

	/** @param pass {@link Pass#SOLID} if nothing shines through the colours */
	void fill(Pass pass, Box box, int top, int bottom) {
		this.paint(pass, pass == Pass.SOLID ? SOLID : CLEAR, (pose, buffer) -> {
			float x = (box.x0 + box.x1) / 2.0F;
			float y = (box.y0 + box.y1) / 2.0F;

			for (int i = 0; i < POINTS; i++) {
				vertex(pose, buffer, x, y, 0.5F, 0.5F, ARGB.srgbLerp(0.5F, bottom, top));
				vertex(pose, buffer, box.x(i), box.y(i), 0.5F, 0.5F, ARGB.srgbLerp((box.y(i) - box.y0) / (box.y1 - box.y0), bottom, top));
				vertex(pose, buffer, box.x(i + 1), box.y(i + 1), 0.5F, 0.5F, ARGB.srgbLerp((box.y(i + 1) - box.y0) / (box.y1 - box.y0), bottom, top));
				vertex(pose, buffer, x, y, 0.5F, 0.5F, ARGB.srgbLerp(0.5F, bottom, top));
			}
		});
	}

	/** A line around the box. It never gets thinner than a pixel, or parts of it would vanish. */
	void border(Box box, float width, int color) {
		float line = Math.max(width, this.pixel);
		int clear = color & 0xFFFFFF;
		this.ring(box, -line / 2.0F - this.pixel, -line / 2.0F, clear, color);
		this.ring(box, -line / 2.0F, line / 2.0F, color, color);
		this.ring(box, line / 2.0F, line / 2.0F + this.pixel, color, clear);
	}

	/** Light around the edge of the box, on both sides of it. */
	void halo(Box box, float width, int color) {
		int clear = color & 0xFFFFFF;
		int half = ARGB.color(ARGB.alpha(color) / 3, color);
		this.ring(box, -width, -width / 3.0F, clear, half);
		this.ring(box, -width / 3.0F, 0.0F, half, color);
		this.ring(box, 0.0F, width / 3.0F, color, half);
		this.ring(box, width / 3.0F, width, half, clear);
	}

	/** Between two lines around the box, each so far out from its edge. */
	private void ring(Box box, float from, float to, int inner, int outer) {
		Box in = box.grow(from);
		Box out = box.grow(to);
		this.paint(Pass.CLEAR, CLEAR, (pose, buffer) -> {
			for (int i = 0; i < POINTS; i++) {
				vertex(pose, buffer, in.x(i), in.y(i), 0.5F, 0.5F, inner);
				vertex(pose, buffer, out.x(i), out.y(i), 0.5F, 0.5F, outer);
				vertex(pose, buffer, out.x(i + 1), out.y(i + 1), 0.5F, 0.5F, outer);
				vertex(pose, buffer, in.x(i + 1), in.y(i + 1), 0.5F, 0.5F, inner);
			}
		});
	}

	/** A round, soft light. */
	void glow(float x, float y, float width, float height, int color) {
		this.paint(Pass.CLEAR, GLOW, (pose, buffer) -> {
			vertex(pose, buffer, x - width, y - height, 0.0F, 1.0F, color);
			vertex(pose, buffer, x + width, y - height, 1.0F, 1.0F, color);
			vertex(pose, buffer, x + width, y + height, 1.0F, 0.0F, color);
			vertex(pose, buffer, x - width, y + height, 0.0F, 0.0F, color);
		});
	}

	/** A small square that stands on its corner. */
	void spark(float x, float y, float size, int color) {
		this.paint(Pass.OVER, CLEAR, (pose, buffer) -> {
			vertex(pose, buffer, x - size, y, 0.5F, 0.5F, color);
			vertex(pose, buffer, x, y - size * 1.4F, 0.5F, 0.5F, color);
			vertex(pose, buffer, x + size, y, 0.5F, 0.5F, color);
			vertex(pose, buffer, x, y + size * 1.4F, 0.5F, 0.5F, color);
		});
	}

	/**
	 * A block around the origin, in the pose of the inventory but nearly flat. A line around it keeps dark ones apart from the dark screen.
	 *
	 * @param turn   from the usual pose, in degrees
	 * @param bright how bright it is, from 0 to 1
	 * @param rgb    the colour of the line
	 */
	void block(List<BakedQuad> quads, float size, float turn, float bright, int rgb) {
		int line = ARGB.srgbLerp(bright * 0.6F, 0xFF000000, ARGB.opaque(rgb));
		this.poseStack.pushPose();
		this.poseStack.translate(0.0F, 0.0F, -0.02F);
		this.poseStack.scale(size + OUTLINE, size + OUTLINE, 0.001F);
		this.paint(Pass.SOLID, SOLID, (pose, buffer) -> cube(pose, buffer, quads, turn, true, normal -> line));
		this.poseStack.popPose();
		this.poseStack.pushPose();
		this.poseStack.scale(size, size, size * 0.1F);
		this.paint(Pass.SOLID, BLOCKS, (pose, buffer) -> cube(pose, buffer, quads, turn, false, normal -> {
			// The light of the inventory: from above, and more from the left than from the right
			int shade = Math.clamp(Math.round((0.65F - 0.17F * normal.x + 0.33F * normal.y + 0.2F * normal.z) * bright * 255.0F), 0, 255);
			return ARGB.color(shade, shade, shade);
		}));
		this.poseStack.popPose();
	}

	private static void cube(PoseStack.Pose pose, VertexConsumer buffer, List<BakedQuad> quads, float turn, boolean plain, ToIntFunction<Vector3f> color) {
		Matrix4f turned = new Matrix4f().rotateX(30.0F * Mth.DEG_TO_RAD).rotateY((225.0F + turn) * Mth.DEG_TO_RAD);
		Matrix4f matrix = new Matrix4f(pose.pose()).mul(turned).translate(-0.5F, -0.5F, -0.5F);

		for (BakedQuad quad : quads) {
			int light = color.applyAsInt(turned.transformDirection(quad.direction().getUnitVec3f().get(new Vector3f())));

			for (int i = 0; i < 4; i++) {
				Vector3f at = matrix.transformPosition(quad.position(i), new Vector3f());
				long uv = quad.packedUV(i);
				buffer.addVertex(at.x, at.y, at.z).setColor(light).setUv(plain ? 0.5F : UVPair.unpackU(uv), plain ? 0.5F : UVPair.unpackV(uv))
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
			}
		}
	}

	/**
	 * White text with a dark edge around it.
	 *
	 * @param x    of its middle
	 * @param y    of the middle of its capital letters
	 * @param size the height of a line
	 * @param room how wide it can be before it gets smaller
	 */
	void text(String text, float x, float y, float size, float room, boolean italic, int color) {
		Font font = Minecraft.getInstance().font;
		Component styled = BoardFont.styled(text, size / this.pixel, italic);
		int width = font.width(styled);
		float scale = Math.min(size / BoardFont.SIZE, room / width);
		int edge = ARGB.color(ARGB.alpha(color) * 9 / 10, EDGE_COLOR);
		this.poseStack.pushPose();
		this.poseStack.translate(x, y, 0.0F);
		this.poseStack.scale(scale, -scale, scale);
		this.poseStack.translate(-width / 2.0F, -BoardFont.MIDDLE, 0.0F);
		font.prepareText(styled.getVisualOrderText(), 0.0F, 0.0F, edge, false, false, 0).visit(new Font.GlyphVisitor() {
			@Override
			public void acceptRenderable(TextRenderable letter) {
				BoardCanvas.this.paint(Pass.EDGES, letter.renderType(Font.DisplayMode.NORMAL), (pose, buffer) -> {
					for (int i = 0; i < 8; i++) {
						float angle = i * Mth.HALF_PI / 2.0F;
						letter.render(pose.pose().translate(Mth.cos(angle) * EDGE, Mth.sin(angle) * EDGE, 0.0F, new Matrix4f()), buffer, LightCoordsUtil.FULL_BRIGHT, false);
					}
				});
			}
		});
		this.poseStack.translate(0.0F, 0.0F, 0.004F / scale);
		font.prepareText(styled.getVisualOrderText(), 0.0F, 0.0F, color, false, false, 0).visit(new Font.GlyphVisitor() {
			@Override
			public void acceptRenderable(TextRenderable letter) {
				BoardCanvas.this.paint(Pass.TEXT, letter.renderType(Font.DisplayMode.NORMAL),
						(pose, buffer) -> letter.render(pose.pose(), buffer, LightCoordsUtil.FULL_BRIGHT, false));
			}
		});
		this.poseStack.popPose();
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float u, float v, int color) {
		buffer.addVertex(pose, x, y, 0.0F).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
	}
}
