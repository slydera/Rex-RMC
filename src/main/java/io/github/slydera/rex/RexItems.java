package io.github.slydera.rex;

import java.util.List;
import java.util.function.Function;

import io.github.slydera.rex.gear.GearItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public final class RexItems {
	public static final PrismOfChaosItem PRISM_OF_CHAOS = register("prism_of_chaos", PrismOfChaosItem::new,
			new Item.Properties()
					.stacksTo(1)
					.rarity(Rarity.EPIC)
					.fireResistant()
					.attributes(ItemAttributeModifiers.builder().add(
							Attributes.BLOCK_INTERACTION_RANGE,
							new AttributeModifier(RexMod.id("prism_reach"), PrismConfig.REACH_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
							EquipmentSlotGroup.MAINHAND
					).build())
					.component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
					.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false));

	public static final StoneRavagerItem STONE_RAVAGER = register("stone_ravager", StoneRavagerItem::new,
			new Item.Properties()
					.stacksTo(1)
					.rarity(Rarity.UNCOMMON)
					.fireResistant()
					.component(DataComponents.UNBREAKABLE, Unit.INSTANCE)
					.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false));

	/** Worn in the gear slot, see {@link io.github.slydera.rex.gear.GearSlot}. */
	public static final GearItem GALEDRIVE = register("galedrive", GearItem::new,
			new Item.Properties()
					.stacksTo(1)
					.rarity(Rarity.UNCOMMON)
					.fireResistant()
					.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false));

	/** Never obtainable: it only carries a mesh name and tint for the display entities. */
	public static final Item PRISM_EFFECT = register("prism_effect", Item::new, new Item.Properties().stacksTo(1));

	private RexItems() {
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(PRISM_OF_CHAOS);
			output.accept(STONE_RAVAGER);
			output.accept(GALEDRIVE);
		});
	}

	/** A stack that the client renders as the given effect mesh, multiplied by the RGB tint. */
	public static ItemStack effectStack(String mesh, int rgb) {
		ItemStack stack = new ItemStack(PRISM_EFFECT);
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(mesh), List.of(rgb & 0xFFFFFF)));
		return stack;
	}

	private static <T extends Item> T register(String name, Function<Item.Properties, T> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, RexMod.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
