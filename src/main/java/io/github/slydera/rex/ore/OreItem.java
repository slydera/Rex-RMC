package io.github.slydera.rex.ore;

import java.util.function.Consumer;

import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.settings.RexSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** An ore in the inventory, which tells how rare it is. */
public final class OreItem extends BlockItem {
	private final OreTier tier;
	private final @Nullable String cave;

	OreItem(Block block, OreTier tier, @Nullable String cave, Properties properties) {
		super(block, properties);
		this.tier = tier;
		this.cave = cave;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		builder.accept(this.tier.displayName().withColor(this.tier.rgb));
		builder.accept(Ores.chance(Ores.of(this), RexSettings.shown()).withStyle(ChatFormatting.GRAY));

		if (this.cave != null) {
			builder.accept(Component.translatable("gui.rex.ore.only_in", Component.translatable("cave.rex." + this.cave)).withStyle(ChatFormatting.GRAY));
		}
	}
}
