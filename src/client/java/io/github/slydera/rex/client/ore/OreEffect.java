package io.github.slydera.rex.client.ore;

import java.util.Locale;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.util.GsonHelper;

/**
 * One kind of particle around an ore.
 *
 * @param sprite  in {@code textures/particle/ore}
 * @param minSize half of its width, in blocks
 * @param count   how many appear at a time, which is about every 50 ticks
 * @param minLife in ticks
 * @param speed   in blocks per tick
 * @param area    where they start
 * @param spin    in degrees per tick
 */
record OreEffect(String sprite, IntList colors, float minSize, float maxSize, int count, int minLife, int maxLife, Motion motion, double speed, Area area, float spin) {
	enum Motion {
		STILL, RISE, FALL, DRIFT, OUT, IN, ORBIT
	}

	enum Area {
		SURFACE, INSIDE, CENTER, TOP
	}

	static OreEffect parse(JsonObject json) {
		IntList colors = new IntArrayList();

		for (JsonElement color : GsonHelper.getAsJsonArray(json, "colors")) {
			colors.add(Integer.parseInt(color.getAsString(), 16));
		}

		JsonArray size = GsonHelper.getAsJsonArray(json, "size");
		JsonArray life = GsonHelper.getAsJsonArray(json, "life");
		return new OreEffect(GsonHelper.getAsString(json, "sprite"), colors, size.get(0).getAsFloat(), size.get(1).getAsFloat(),
				GsonHelper.getAsInt(json, "count"), life.get(0).getAsInt(), life.get(1).getAsInt(),
				Motion.valueOf(GsonHelper.getAsString(json, "motion").toUpperCase(Locale.ROOT)), GsonHelper.getAsDouble(json, "speed"),
				Area.valueOf(GsonHelper.getAsString(json, "area").toUpperCase(Locale.ROOT)), GsonHelper.getAsFloat(json, "spin"));
	}
}
