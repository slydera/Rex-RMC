package io.github.slydera.rex.loom;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The way into the mine worlds. Players craft a Worldloom at a crafting table and weave a Worldknot in it. Where they put
 * the knot down, it grows into a gate, and whoever steps through may travel to that world from then on.
 */
public final class Loom {
	public static final Block WORLDLOOM = register("worldloom", WorldloomBlock::new, BlockBehaviour.Properties.of()
			.strength(2.5F, 1200.0F).sound(SoundType.WOOD).noOcclusion().lightLevel(state -> 7), BlockItem::new);
	/** The item is the Worldknot of Natura. */
	public static final Block NATURA_GATE = register("worldknot_natura", properties -> new WorldGateBlock(Worldknot.NATURA, properties), BlockBehaviour.Properties.of()
			.strength(2.5F, 1200.0F).sound(SoundType.CHERRY_WOOD).noOcclusion().noCollision().lightLevel(state -> 13), WorldknotItem::new);

	public static final BlockEntityType<WorldloomBlockEntity> WORLDLOOM_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, RexMod.id("worldloom"),
			FabricBlockEntityTypeBuilder.create(WorldloomBlockEntity::new, WORLDLOOM).build());
	public static final BlockEntityType<WorldGateBlockEntity> GATE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, RexMod.id("world_gate"),
			FabricBlockEntityTypeBuilder.create(WorldGateBlockEntity::new, NATURA_GATE).build());
	public static final MenuType<WorldloomMenu> MENU = Registry.register(BuiltInRegistries.MENU, RexMod.id("worldloom"),
			new MenuType<>(WorldloomMenu::new, FeatureFlags.VANILLA_SET));

	private Loom() {
	}

	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			output.accept(WORLDLOOM);
			output.accept(NATURA_GATE);
		});
		// Mined blocks go to the backpack, so the usual "got copper, knows the recipe" would often not happen
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) ->
				listener.getPlayer().awardRecipesByKey(List.of(ResourceKey.create(Registries.RECIPE, RexMod.id("worldloom")))));
	}

	/** The item that opens the way, which is also the gate that it becomes. */
	public static Item item(Worldknot knot) {
		return switch (knot) {
			case NATURA -> NATURA_GATE.asItem();
		};
	}

	/** Neither stacks, which also keeps them out of the backpack, where nobody would look for them. */
	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties,
			BiFunction<Block, Item.Properties, BlockItem> itemFactory) {
		Block block = Blocks.register(ResourceKey.create(Registries.BLOCK, RexMod.id(name)), factory, properties);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, RexMod.id(name));
		Item item = Registry.register(BuiltInRegistries.ITEM, key,
				itemFactory.apply(block, new Item.Properties().setId(key).useBlockDescriptionPrefix().stacksTo(1).rarity(Rarity.RARE).fireResistant()));
		Item.BY_BLOCK.put(block, item);
		return block;
	}
}
