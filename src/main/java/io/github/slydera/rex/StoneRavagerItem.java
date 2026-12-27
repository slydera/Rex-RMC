package io.github.slydera.rex;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** The first pickaxe that the blacksmith makes: fast, and it always mines a tunnel, but with less luck. See {@link TunnelMining}. */
public class StoneRavagerItem extends PickaxeItem {
	/** The -15% of the REx wiki. */
	public static final double LUCK = 0.85;
	/** A golden pickaxe (12) with Efficiency IV (17). Stone takes two ticks, and still does with Haste II. */
	private static final float SPEED = 29.0F;
	/** How much of a block it breaks in a tick at most, so that soft ones don't fall apart at a touch either. */
	private static final float MOST_PER_TICK = 0.65F;
	/** Minecraft divides the speed by this and the hardness. */
	private static final float TICKS = 30.0F;

	public StoneRavagerItem(Properties properties) {
		super(properties);
	}

	@Override
	protected float speed(BlockState state) {
		float hardness = state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
		return hardness > 0.0F ? Math.min(SPEED, MOST_PER_TICK * hardness * TICKS) : SPEED;
	}

	@Override
	protected List<Component> description() {
		return List.of(
				Component.translatable("item.rex.stone_ravager.desc").withStyle(ChatFormatting.GRAY),
				Component.translatable("item.rex.stone_ravager.luck").withStyle(ChatFormatting.RED));
	}
}
