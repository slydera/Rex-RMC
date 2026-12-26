package io.github.slydera.rex.ore;

import java.util.Objects;
import java.util.function.Consumer;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.settings.SettingValues;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** An ore in the inventory, which tells how rare it is. */
public final class OreItem extends BlockItem {
	/** What holds for the player of this game, or null for what is normal. Only the client sets it. */
	public static volatile @Nullable SettingValues shown;

	private final OreTier tier;
	private final int rarity;
	private final @Nullable String cave;

	OreItem(Block block, OreTier tier, int rarity, @Nullable String cave, Properties properties) {
		super(block, properties);
		this.tier = tier;
		this.rarity = rarity;
		this.cave = cave;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		builder.accept(this.tier.displayName().withColor(this.tier.rgb));
		SettingValues values = Objects.requireNonNullElse(shown, SettingValues.NORMAL);
		double rarity = values.rarity(Ores.byId(BuiltInRegistries.BLOCK.getKey(this.getBlock()).getPath()), this.rarity);
		builder.accept(Ores.chance(rarity <= 0.0 ? 0 : (int) Math.max(1L, Math.round(rarity))).withStyle(ChatFormatting.GRAY));

		if (this.cave != null) {
			builder.accept(Component.translatable("gui.rex.ore.only_in", Component.translatable("cave.rex." + this.cave)).withStyle(ChatFormatting.GRAY));
		}
	}
}
