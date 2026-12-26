package io.github.slydera.rex.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import net.minecraft.util.GsonHelper;

/** A mesh from {@code assets/rex/prism_meshes}, unpacked into flat arrays grouped by layer. */
public final class PrismMesh {
	private static final int VERTEX_NUMBERS = 10;
	private static final int QUAD_NUMBERS = VERTEX_NUMBERS * 4;

	private final Map<Layer, Part[]> parts;
	private final Vector3fc[] corners;

	private PrismMesh(Map<Layer, Part[]> parts, Vector3fc[] corners) {
		this.parts = parts;
		this.corners = corners;
	}

	public Part[] parts(Layer layer) {
		return this.parts.get(layer);
	}

	/** Corners of the box around the mesh, in mesh space. */
	Vector3fc[] corners() {
		return this.corners;
	}

	static PrismMesh parse(JsonObject json) {
		Map<Layer, List<Part>> grouped = new EnumMap<>(Layer.class);

		for (Layer layer : Layer.values()) {
			grouped.put(layer, new ArrayList<>());
		}

		Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
		Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);

		for (var element : GsonHelper.getAsJsonArray(json, "parts")) {
			JsonObject part = GsonHelper.convertToJsonObject(element, "part");
			grouped.get(Layer.byName(GsonHelper.getAsString(part, "layer"))).add(parsePart(part, min, max));
		}

		Map<Layer, Part[]> parts = new EnumMap<>(Layer.class);
		grouped.forEach((layer, list) -> parts.put(layer, list.toArray(Part[]::new)));
		return new PrismMesh(parts, min.x > max.x ? new Vector3fc[0] : boxCorners(min, max));
	}

	private static Part parsePart(JsonObject json, Vector3f min, Vector3f max) {
		JsonArray quads = GsonHelper.getAsJsonArray(json, "quads");
		float[] geometry = new float[quads.size() * 4 * Part.STRIDE];
		int[] colors = new int[quads.size() * 4];
		int vertex = 0;

		for (var element : quads) {
			JsonArray quad = GsonHelper.convertToJsonArray(element, "quad");

			if (quad.size() != QUAD_NUMBERS) {
				throw new JsonParseException("Expected " + QUAD_NUMBERS + " numbers in a quad, found " + quad.size());
			}

			for (int corner = 0; corner < 4; corner++, vertex++) {
				int in = corner * VERTEX_NUMBERS;
				int out = vertex * Part.STRIDE;

				for (int i = 0; i < Part.STRIDE; i++) {
					geometry[out + i] = quad.get(in + i).getAsFloat();
				}

				min.min(new Vector3f(geometry[out], geometry[out + 1], geometry[out + 2]));
				max.max(new Vector3f(geometry[out], geometry[out + 1], geometry[out + 2]));
				colors[vertex] = channel(quad, in + 9) << 24 | channel(quad, in + 6) << 16 | channel(quad, in + 7) << 8 | channel(quad, in + 8);
			}
		}

		return new Part(
				geometry,
				colors,
				GsonHelper.getAsBoolean(json, "tinted", false),
				GsonHelper.getAsBoolean(json, "rainbow", false),
				vector(json, "spin"),
				vector(json, "pivot"),
				times(json, quads.size()),
				GsonHelper.getAsBoolean(json, "pulse", false)
		);
	}

	private static float @Nullable [] times(JsonObject json, int quads) {
		if (!json.has("times")) {
			return null;
		}

		JsonArray array = GsonHelper.getAsJsonArray(json, "times");

		if (array.size() != quads) {
			throw new JsonParseException("Expected " + quads + " times, found " + array.size());
		}

		float[] times = new float[quads];

		for (int i = 0; i < quads; i++) {
			times[i] = array.get(i).getAsFloat();
		}

		return times;
	}

	private static int channel(JsonArray quad, int index) {
		return Math.clamp(Math.round(quad.get(index).getAsFloat()), 0, 255);
	}

	private static Vector3f vector(JsonObject json, String name) {
		if (!json.has(name)) {
			return new Vector3f();
		}

		JsonArray array = GsonHelper.getAsJsonArray(json, name);
		return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
	}

	static Vector3fc[] boxCorners(Vector3fc min, Vector3fc max) {
		Vector3fc[] corners = new Vector3fc[8];

		for (int i = 0; i < 8; i++) {
			corners[i] = new Vector3f((i & 1) == 0 ? min.x() : max.x(), (i & 2) == 0 ? min.y() : max.y(), (i & 4) == 0 ? min.z() : max.z());
		}

		return corners;
	}

	public enum Layer {
		SOLID,
		GLOW,
		TRANSLUCENT;

		static Layer byName(String name) {
			return switch (name) {
			case "solid" -> SOLID;
			case "glow" -> GLOW;
			case "translucent" -> TRANSLUCENT;
			default -> throw new JsonParseException("Unknown mesh layer '" + name + "'");
			};
		}
	}

	/**
	 * @param geometry x, y, z, nx, ny, nz for each vertex, four vertices to a quad
	 * @param colors ARGB for each vertex
	 * @param spin degrees per second about each axis, through {@code pivot}
	 * @param times when each quad appears while the mesh grows, from 0 to 1 and in order. Without it, all appear evenly
	 * @param pulse whether light runs through it, in the order of {@code times}
	 */
	public record Part(float[] geometry, int[] colors, boolean tinted, boolean rainbow, Vector3f spin, Vector3f pivot, float @Nullable [] times, boolean pulse) {
		public static final int STRIDE = 6;

		boolean spins() {
			return this.spin.lengthSquared() > 0.0F;
		}

		/** The number of quads that are there when this much of the mesh has grown. */
		int quads(float grown) {
			int all = this.colors.length / 4;

			if (grown >= 1.0F) {
				return all;
			} else if (this.times == null) {
				return Math.round(all * grown);
			}

			int found = Arrays.binarySearch(this.times, grown);
			return found < 0 ? -found - 1 : found;
		}
	}
}
