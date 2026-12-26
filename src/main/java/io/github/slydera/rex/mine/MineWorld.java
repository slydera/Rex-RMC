package io.github.slydera.rex.mine;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The worlds that players can choose from, each an island in a dimension of its own. For a new one, add an entry, its
 * blocks in {@code worlds/<id>.bin}, the dimension, dimension type and biome {@code rex:<id>}, its picture and its texts.
 */
public enum MineWorld implements StringRepresentable {
	NATURA("natura", 1, 0x6CC644, new Vec3(0.5, 65.0, 104.5), 180.0F, -12.0F, 100_000,
			0xBDBDBD, 0x8A8AA0, 0xD08F73, 0xE6E6E6, 0x9A6BE0, 0xF5F1E6, 0xE0504A, 0xFF5C33, 0xFFC45E);

	public static final Codec<MineWorld> CODEC = StringRepresentable.fromEnum(MineWorld::values);

	public final String id;
	public final int number;
	/** The colour of the world in the world selector. */
	public final int rgb;
	public final Vec3 spawn;
	public final float spawnYaw;
	public final float spawnPitch;
	/** How many blocks can be mined before the mine resets: about 10 minutes for one player with the Prism of Chaos. Operators can change it, see {@link Settings#CAPACITY}. */
	public final int capacity;
	/** The colour of each layer's name, from the top. */
	private final int[] layerColors;
	public final ResourceKey<Level> level;

	MineWorld(String id, int number, int rgb, Vec3 spawn, float spawnYaw, float spawnPitch, int capacity, int... layerColors) {
		this.id = id;
		this.number = number;
		this.rgb = rgb;
		this.spawn = spawn;
		this.spawnYaw = spawnYaw;
		this.spawnPitch = spawnPitch;
		this.capacity = capacity;
		this.layerColors = layerColors;
		this.level = ResourceKey.create(Registries.DIMENSION, RexMod.id(id));
	}

	/** The world of this dimension, or null if it isn't one of ours. */
	public static @Nullable MineWorld of(Level level) {
		for (MineWorld world : values()) {
			if (world.level.equals(level.dimension())) {
				return world;
			}
		}

		return null;
	}

	public static @Nullable MineWorld byId(String id) {
		for (MineWorld world : values()) {
			if (world.id.equals(id)) {
				return world;
			}
		}

		return null;
	}

	public Component displayName() {
		return Component.translatable("world.rex." + this.id);
	}

	public int layers() {
		return this.layerColors.length;
	}

	public Component layerName(int layer) {
		return Component.translatable("world.rex." + this.id + ".layer." + (layer + 1));
	}

	public int layerColor(int layer) {
		return this.layerColors[layer];
	}

	public WorldBlueprint blueprint() {
		return WorldBlueprint.of(this);
	}

	@Override
	public String getSerializedName() {
		return this.id;
	}
}
