package io.github.slydera.rex.client.ore;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.platform.Transparency;
import net.fabricmc.fabric.api.client.model.loading.v1.UnbakedModelDeserializer;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * A block model of any shape, for which Minecraft's own cuboids are not enough: spheres, cut gems, crystals at an angle.
 * {@code art/ores/orekit.py} writes them. They are drawn like all other blocks, as a part of the chunk.
 *
 * <p>Each part has a texture, whether it glows, and its quads, each with the position (0 to 1 in the block) and place on
 * the texture (0 to 1) of its four corners, and for quads on the side of the block, which side.
 */
record OreModel(@Nullable Identifier parent, TextureSlots.Data textureSlots, List<Part> parts) implements UnbakedModel, UnbakedGeometry {
	private static final int CORNERS = 4;
	private static final int CORNER_SIZE = 5;
	private static final int FULL_BRIGHT = 15;

	private record Part(String texture, boolean glows, List<float[]> quads, List<@Nullable Direction> sides) {
	}

	static void register(Identifier id) {
		UnbakedModelDeserializer.register(id, OreModel::parse);
	}

	private static UnbakedModel parse(JsonObject json, JsonDeserializationContext context) {
		List<Part> parts = new ArrayList<>();

		for (JsonElement element : GsonHelper.getAsJsonArray(json, "parts")) {
			JsonObject part = element.getAsJsonObject();
			List<float[]> quads = new ArrayList<>();
			List<@Nullable Direction> sides = new ArrayList<>();
			JsonArray cull = GsonHelper.getAsJsonArray(part, "cull", null);

			for (JsonElement quad : GsonHelper.getAsJsonArray(part, "quads")) {
				JsonArray numbers = quad.getAsJsonArray();
				float[] corners = new float[CORNERS * CORNER_SIZE];

				if (numbers.size() != corners.length) {
					throw new JsonParseException("A quad has " + numbers.size() + " numbers instead of " + corners.length);
				}

				for (int i = 0; i < corners.length; i++) {
					corners[i] = numbers.get(i).getAsFloat();
				}

				sides.add(cull == null ? null : Direction.byName(cull.get(quads.size()).getAsString()));
				quads.add(corners);
			}

			parts.add(new Part(GsonHelper.getAsString(part, "texture"), GsonHelper.getAsBoolean(part, "glow", false), quads, sides));
		}

		return new OreModel(Identifier.parse(GsonHelper.getAsString(json, "parent")), TextureSlots.parseTextureMap(GsonHelper.getAsJsonObject(json, "textures")), parts);
	}

	@Override
	public UnbakedGeometry geometry() {
		return this;
	}

	/** The state is ignored, as ores have only one. */
	@Override
	public QuadCollection bake(TextureSlots textures, ModelBaker baker, ModelState state, ModelDebugName name) {
		QuadCollection.Builder builder = new QuadCollection.Builder();

		for (Part part : this.parts) {
			Material.Baked material = baker.materials().resolveSlot(textures, part.texture, name);

			for (int i = 0; i < part.quads.size(); i++) {
				BakedQuad quad = bake(part.quads.get(i), part.glows, material, baker.interner());
				Direction side = part.sides.get(i);

				if (side == null) {
					builder.addUnculledFace(quad);
				} else {
					builder.addCulledFace(side, quad);
				}
			}
		}

		return builder.build();
	}

	private static BakedQuad bake(float[] corners, boolean glows, Material.Baked material, ModelBaker.Interner interner) {
		TextureAtlasSprite sprite = material.sprite();
		Vector3fc[] positions = new Vector3fc[CORNERS];
		long[] uvs = new long[CORNERS];
		float minU = 1.0F;
		float minV = 1.0F;
		float maxU = 0.0F;
		float maxV = 0.0F;

		for (int i = 0; i < CORNERS; i++) {
			int at = i * CORNER_SIZE;
			float u = Math.clamp(corners[at + 3], 0.0F, 1.0F);
			float v = Math.clamp(corners[at + 4], 0.0F, 1.0F);
			positions[i] = interner.vector(new Vector3f(corners[at], corners[at + 1], corners[at + 2]));
			uvs[i] = UVPair.pack(sprite.getU(u), sprite.getV(v));
			minU = Math.min(minU, u);
			minV = Math.min(minV, v);
			maxU = Math.max(maxU, u);
			maxV = Math.max(maxV, v);
		}

		Transparency transparency = sprite.contents().computeTransparency(minU, minV, maxU, maxV);
		// What glows is as bright from all sides, also where Minecraft would shade it
		BakedQuad.MaterialInfo info = interner.materialInfo(BakedQuad.MaterialInfo.of(material, transparency, -1, glows ? Direction.UP : null, glows ? FULL_BRIGHT : 0));
		return new BakedQuad(positions[0], positions[1], positions[2], positions[3], uvs[0], uvs[1], uvs[2], uvs[3], facing(positions), info);
	}

	/** The side of the block that the quad faces most. The diagonals also work for triangles, which have one corner twice. */
	private static Direction facing(Vector3fc[] corners) {
		Vector3f normal = corners[2].sub(corners[0], new Vector3f()).cross(corners[3].sub(corners[1], new Vector3f()));
		return Direction.getApproximateNearest(normal.x, normal.y, normal.z);
	}
}
