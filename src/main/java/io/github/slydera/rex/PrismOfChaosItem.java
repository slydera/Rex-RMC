package io.github.slydera.rex;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

public class PrismOfChaosItem extends PickaxeItem {
	public PrismOfChaosItem(Properties properties) {
		super(properties);
	}

	@Override
	protected float speed(BlockState state) {
		return PrismConfig.MINING_SPEED;
	}

	@Override
	protected List<Component> description() {
		return List.of(
				Component.translatable("item.rex.prism_of_chaos.desc").withStyle(ChatFormatting.LIGHT_PURPLE),
				Component.translatable("item.rex.prism_of_chaos.use", Component.keybind(Chaotization.KEY)).withStyle(ChatFormatting.GRAY));
	}
}
