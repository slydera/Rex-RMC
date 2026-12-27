package io.github.slydera.rex.ore;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.google.gson.Gson;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.settings.SettingValues;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jspecify.annotations.Nullable;

/** Every ore, from {@code ores.json}. {@code art/ores/finish.py} keeps that file in step with the models. */
public final class Ores {
	private static final class Entry {
		String id;
		String name;
		String tier;
		int rarity;
		List<Integer> layers;
		/** Minecraft's own block, and its version for dark rock. */
		@Nullable String block;
		@Nullable String dark;
		boolean opaque;
		int light;
		String sound = "stone";
		/** The only type of cave with this ore. */
		@Nullable String cave;
	}

	private static final Map<String, SoundType> SOUNDS = Map.of("stone", SoundType.STONE, "metal", SoundType.METAL, "glass", SoundType.GLASS,
			"amethyst", SoundType.AMETHYST, "wood", SoundType.WOOD, "deepslate", SoundType.DEEPSLATE, "froglight", SoundType.FROGLIGHT, "netherite", SoundType.NETHERITE_BLOCK);

	public static final List<Ore> ALL = load();
	private static final Map<String, Ore> BY_ID = ALL.stream().collect(Collectors.toMap(Ore::id, ore -> ore));
	/** What Minecraft's own ores drop instead of themselves. */
	private static final Map<String, Item> DROPS = Map.of("copper", Items.RAW_COPPER, "iron", Items.RAW_IRON, "emerald", Items.EMERALD, "coal", Items.COAL, "gold", Items.RAW_GOLD);
	private static final Map<Item, Ore> BY_ITEM = byItem();

	private Ores() {
	}

	public static void init() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, RexMod.id("ores"), FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.rex.ores"))
				.icon(() -> new ItemStack(ALL.getLast().block()))
				.displayItems((parameters, output) -> {
					ALL.forEach(ore -> output.accept(ore.block()));
					Caves.ALL.forEach(cave -> output.accept(cave.rock()));
				})
				.build());
	}

	public static @Nullable Ore byId(String id) {
		return BY_ID.get(id);
	}

	/** The ore that somebody has mined to get this item, or null if it is from no ore of the mines. */
	public static @Nullable Ore of(Item item) {
		return BY_ITEM.get(item);
	}

	/** Everything that players can get by mining this ore. */
	public static List<Item> items(Ore ore) {
		return BY_ITEM.entrySet().stream().filter(entry -> entry.getValue() == ore).map(Map.Entry::getKey).toList();
	}

	private static Map<Item, Ore> byItem() {
		Map<Item, Ore> items = new HashMap<>();

		for (Ore ore : ALL) {
			items.put(ore.block().asItem(), ore);
			items.put(ore.darkBlock().asItem(), ore);
			Item drop = DROPS.get(ore.id());

			if (drop != null) {
				items.put(drop, ore);
			}
		}

		return items;
	}

	/** How rare the ore is with these settings, as text. */
	public static MutableComponent chance(Ore ore, SettingValues settings) {
		return chance(ore, ore.rarity(), settings);
	}

	/** The same for a place where it isn't as rare as {@link Ore#rarity}. */
	public static MutableComponent chance(Ore ore, double listed, SettingValues settings) {
		double rarity = settings.rarity(ore, listed);
		return chance(rarity <= 0.0 ? 0 : new OreTable.Entry(ore, rarity).rarity());
	}

	/** "1 in 48,750", or "Never" for 0. */
	public static MutableComponent chance(int rarity) {
		if (rarity == 0) {
			return Component.translatable("gui.rex.ore.never");
		}

		return Component.translatable("gui.rex.ore.chance", String.format(Locale.ROOT, "%,d", rarity));
	}

	private static List<Ore> load() {
		List<Ore> ores = new ArrayList<>();

		try (Reader reader = Files.newBufferedReader(FabricLoader.getInstance().getModContainer(RexMod.MOD_ID).orElseThrow().findPath("ores.json").orElseThrow(), StandardCharsets.UTF_8)) {
			for (Entry entry : new Gson().fromJson(reader, Entry[].class)) {
				OreTier tier = OreTier.valueOf(entry.tier.toUpperCase(Locale.ROOT));
				Block block = entry.block == null ? register(entry, tier) : vanilla(entry.block);
				ores.add(new Ore(entry.id, entry.name, tier, entry.rarity, List.copyOf(entry.layers), block, entry.dark == null ? block : vanilla(entry.dark), entry.cave));
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Could not read the ores", e);
		}

		return List.copyOf(ores);
	}

	private static Block vanilla(String id) {
		return BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id)).orElseThrow(() -> new IllegalStateException("There is no block " + id));
	}

	private static Block register(Entry entry, OreTier tier) {
		BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().strength(1.5F, 6.0F).requiresCorrectToolForDrops()
				.sound(SOUNDS.get(entry.sound)).lightLevel(state -> entry.light);

		if (!entry.opaque) {
			properties.noOcclusion();
		}

		Block block = Blocks.register(ResourceKey.create(Registries.BLOCK, RexMod.id(entry.id)), p -> new OreBlock(entry.id, p), properties);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, RexMod.id(entry.id));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, new OreItem(block, tier, entry.cave, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
		Item.BY_BLOCK.put(block, item);
		return block;
	}
}
