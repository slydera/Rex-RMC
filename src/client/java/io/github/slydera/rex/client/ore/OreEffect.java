package io.github.slydera.rex.client.ore;

import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import org.jspecify.annotations.Nullable;

/**
 * One layer of the live effects on an ore. {@code art/ores/fx.py} describes what each value does, and
 * {@code ore_fx.glsl} has the looks.
 *
 * @param a       the main colours, of which every quad picks one
 * @param b       the second colours
 * @param p       two settings of the look
 * @param forward how many blocks closer to the camera it counts, so that rock beside the ore doesn't cut it off
 */
record OreEffect(int look, int[] a, int[] b, float strength, float[] p, float forward, Shape shape) {
	sealed interface Shape {
	}

	/** Faces the camera. {@code orbit} is a radius, two tilts and the seconds for a turn. {@code behind} spares the sides of the ore. */
	record Flare(float[] at, float width, float height, float spin, float pulse, float @Nullable [] orbit, boolean upright, boolean behind, float angle) implements Shape {
	}

	/** Flat in space, around an ore that hides {@code hide} blocks of it. */
	record Disc(float[] at, float size, float tiltX, float tiltZ, float turn, float hide) implements Shape {
	}

	/** On all sides of the block that can be seen. */
	record Sides(float half) implements Shape {
	}

	/** Many small ones that come and go. */
	record Swarm(int count, float minSize, float maxSize, float minLife, float maxLife, Motion motion, float speed, Area area, float spin, float stretch) implements Shape {
	}

	/** Lightning from the block outwards. */
	record Bolts(int count, float from, float to, float width) implements Shape {
	}

	enum Motion {
		STILL, RISE, FALL, DRIFT, OUT, IN, ORBIT, VORTEX
	}

	enum Area {
		SURFACE, INSIDE, CENTER, TOP
	}

	static OreEffect parse(JsonObject json) {
		String kind = GsonHelper.getAsString(json, "kind");
		Shape shape = switch (kind) {
			case "flare" -> {
				float[] size = floats(json, "size");
				yield new Flare(floats(json, "at"), size[0], size[1], GsonHelper.getAsFloat(json, "spin"), GsonHelper.getAsFloat(json, "pulse"),
						json.get("orbit").isJsonNull() ? null : floats(json, "orbit"), GsonHelper.getAsBoolean(json, "upright"), GsonHelper.getAsBoolean(json, "behind"),
						GsonHelper.getAsFloat(json, "angle"));
			}
			case "disc" -> {
				float[] tilt = floats(json, "tilt");
				yield new Disc(floats(json, "at"), GsonHelper.getAsFloat(json, "size"), tilt[0], tilt[1], GsonHelper.getAsFloat(json, "turn"), GsonHelper.getAsFloat(json, "hide"));
			}
			case "sides" -> new Sides(GsonHelper.getAsFloat(json, "half"));
			case "swarm" -> {
				float[] size = floats(json, "size");
				float[] life = floats(json, "life");
				yield new Swarm(GsonHelper.getAsInt(json, "count"), size[0], size[1], life[0], life[1],
						Motion.valueOf(GsonHelper.getAsString(json, "motion").toUpperCase(Locale.ROOT)), GsonHelper.getAsFloat(json, "speed"),
						Area.valueOf(GsonHelper.getAsString(json, "area").toUpperCase(Locale.ROOT)), GsonHelper.getAsFloat(json, "spin"), GsonHelper.getAsFloat(json, "stretch"));
			}
			case "bolts" -> {
				float[] reach = floats(json, "reach");
				yield new Bolts(GsonHelper.getAsInt(json, "count"), reach[0], reach[1], GsonHelper.getAsFloat(json, "width"));
			}
			default -> throw new IllegalArgumentException("Unknown kind of effect: " + kind);
		};
		return new OreEffect(GsonHelper.getAsInt(json, "look"), colors(json, "a"), colors(json, "b"), GsonHelper.getAsFloat(json, "strength"), floats(json, "p"),
				GsonHelper.getAsFloat(json, "forward"), shape);
	}

	private static float[] floats(JsonObject json, String key) {
		JsonArray array = GsonHelper.getAsJsonArray(json, key);
		float[] floats = new float[array.size()];

		for (int i = 0; i < floats.length; i++) {
			floats[i] = array.get(i).getAsFloat();
		}

		return floats;
	}

	private static int[] colors(JsonObject json, String key) {
		return GsonHelper.getAsJsonArray(json, key).asList().stream().map(JsonElement::getAsString).mapToInt(color -> Integer.parseInt(color, 16)).toArray();
	}
}
