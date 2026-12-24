package io.github.slydera.rex.mine;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.RexMod;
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
	NATURA("natura", 1, 9, 0x6CC644, new Vec3(0.5, 65.0, 104.5), 180.0F, -12.0F);

	public static final Codec<MineWorld> CODEC = StringRepresentable.fromEnum(MineWorld::values);

	public final String id;
	public final int number;
	public final int layers;
	/** The colour of the world in the world selector. */
	public final int rgb;
	public final Vec3 spawn;
	public final float spawnYaw;
	public final float spawnPitch;
	public final ResourceKey<Level> level;

	MineWorld(String id, int number, int layers, int rgb, Vec3 spawn, float spawnYaw, float spawnPitch) {
		this.id = id;
		this.number = number;
		this.layers = layers;
		this.rgb = rgb;
		this.spawn = spawn;
		this.spawnYaw = spawnYaw;
		this.spawnPitch = spawnPitch;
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

	public WorldBlueprint blueprint() {
		return WorldBlueprint.of(this);
	}

	@Override
	public String getSerializedName() {
		return this.id;
	}
}
