package io.github.slydera.rex;

import java.util.ArrayList;
import java.util.List;

import com.mojang.math.Transformation;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Something of one player that runs over several ticks and owns the displays it spawns. */
public abstract class ActiveEffect {
	protected final ServerPlayer player;
	protected final ServerLevel level;
	protected final RandomSource random;
	/** As they were at the start, so that nothing changes its size halfway. */
	protected final SettingValues settings;
	/** The pickaxe as it was at the start, so swapping items midway doesn't change the drops. */
	protected final ItemStack tool;
	/** 0 in the first tick. */
	protected int age;
	private final List<Display.ItemDisplay> displays = new ArrayList<>();
	private int mined;

	protected ActiveEffect(ServerPlayer player) {
		this.player = player;
		this.level = player.level();
		this.random = player.getRandom();
		this.settings = RexSettings.of(player);
		ItemStack held = player.getMainHandItem();
		this.tool = AbilityManager.holds(player, Pickaxe.PRISM_OF_CHAOS) ? held.copy() : new ItemStack(RexItems.PRISM_OF_CHAOS);
		// It keeps its luck to the end, even if the player equips a new one meanwhile
		this.tool.remove(PickaxeBond.TYPE);
	}

	/** Runs one tick. Returns false when finished. */
	protected abstract boolean tick();

	/** Whether this counts towards {@link Settings#MAX_ABILITIES} and waits when the tick's blocks are used up. */
	protected boolean isAbility() {
		return true;
	}

	/** Blocks this effect has mined itself. */
	public int minedBlocks() {
		return this.mined;
	}

	final boolean canContinue() {
		return !this.player.hasDisconnected() && !this.player.isRemoved() && this.player.isAlive() && this.player.level() == this.level;
	}

	final void discardDisplays() {
		this.displays.forEach(Display::discard);
		this.displays.clear();
	}

	protected final Display.ItemDisplay spawn(String mesh, int rgb, Vec3 pos, Transformation transformation) {
		Display.ItemDisplay display = PrismVisuals.spawn(this.level, mesh, rgb, pos, transformation);
		this.displays.add(display);
		return display;
	}

	protected final void remove(Display.ItemDisplay display) {
		display.discard();
		this.displays.remove(display);
	}

	/** Whether this leaves the block alone. */
	protected boolean spares(BlockPos pos) {
		return false;
	}

	protected final boolean mine(BlockPos pos, double luck) {
		if (this.spares(pos) || !AbilityManager.mineByAbility(this.player, pos, this.tool, luck)) {
			return false;
		}

		this.mined++;
		return true;
	}

	/** Mines the block at the point and those whose centres are within the radius. */
	protected final void mineAround(Vec3 center, double radius, double luck) {
		BlockPos middle = BlockPos.containing(center);
		this.mine(middle, luck);

		for (BlockPos pos : BlockPos.betweenClosed(
				BlockPos.containing(center.subtract(radius, radius, radius)), BlockPos.containing(center.add(radius, radius, radius)))) {
			if (!pos.equals(middle) && Vec3.atCenterOf(pos).distanceToSqr(center) <= radius * radius) {
				this.mine(pos, luck);
			}
		}
	}
}
