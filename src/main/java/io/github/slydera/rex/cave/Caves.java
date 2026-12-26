package io.github.slydera.rex.cave;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import io.github.slydera.rex.RexMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Every special type of cave, from {@code caves.json}. Normal caves are made of the rock of the layers and have no entry. */
public final class Caves {
	private static final class Entry {
		String id;
		String name;
		int rarity;
		/** Hexadecimal. */
		String color;
		String rock;
		@SerializedName("rock_name")
		String rockName;
		int light;
		String sound;
		boolean dark;
		double others;
		Map<String, Integer> ores;
	}

	private static final Map<String, SoundType> SOUNDS = Map.of("stone", SoundType.STONE, "metal", SoundType.METAL, "glass", SoundType.GLASS, "amethyst", SoundType.AMETHYST);

	public static final List<Cave> ALL = load();

	private Caves() {
	}

	public static void init() {
		CavePayloads.init();
		CaveBuilder.init();
		CaveRolls.init();
	}

	public static @Nullable Cave byId(String id) {
		for (Cave cave : ALL) {
			if (cave.id().equals(id)) {
				return cave;
			}
		}

		return null;
	}

	/** The cave whose walls are made of this, or null. */
	public static @Nullable Cave of(BlockState state) {
		if (state.getBlock() instanceof CaveRock) {
			for (Cave cave : ALL) {
				if (state.is(cave.rock())) {
					return cave;
				}
			}
		}

		return null;
	}

	private static List<Cave> load() {
		List<Cave> caves = new ArrayList<>();

		try (Reader reader = Files.newBufferedReader(FabricLoader.getInstance().getModContainer(RexMod.MOD_ID).orElseThrow().findPath("caves.json").orElseThrow(), StandardCharsets.UTF_8)) {
			for (Entry entry : new Gson().fromJson(reader, Entry[].class)) {
				caves.add(new Cave(entry.id, entry.name, entry.rarity, Integer.parseInt(entry.color, 16), register(entry), entry.dark, Map.copyOf(entry.ores), entry.others));
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Could not read the caves", e);
		}

		return List.copyOf(caves);
	}

	private static Block register(Entry entry) {
		Block block = Blocks.register(ResourceKey.create(Registries.BLOCK, RexMod.id(entry.rock)), properties -> new CaveRock(entry.id, properties),
				BlockBehaviour.Properties.of().strength(1.5F, 6.0F).requiresCorrectToolForDrops().sound(SOUNDS.get(entry.sound)).lightLevel(state -> entry.light));
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, RexMod.id(entry.rock));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
		Item.BY_BLOCK.put(block, item);
		return block;
	}
}
