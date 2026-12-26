package io.github.slydera.rex;

import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.CaveBuilder;
import io.github.slydera.rex.cave.CaveShape;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What operators can make happen without waiting for luck, with commands or in the admin panel. */
public final class RexActions {
	/** The name of the Prism Beam, which isn't an {@link Ability} of its own. */
	public static final String BEAM = "prism_beam";

	private RexActions() {
	}

	/** @return whether there is an ability of that name */
	public static boolean ability(ServerPlayer player, String id) {
		if (id.equals(BEAM)) {
			AbilityManager.add(new PrismBeam(player, player.getLookAngle()));
			return true;
		}

		for (Ability ability : Ability.values()) {
			if (ability.id.equals(id)) {
				ability.start(player, mineTarget(player));
				return true;
			}
		}

		return false;
	}

	/** Fills the charge of Chaotization. */
	public static void charge(ServerPlayer player) {
		PrismState state = PrismState.get(player);
		PrismState.set(player, state.withCharge(state.requirement()));
		Chaotization.announceReady(player);
	}

	public static void chaotize(ServerPlayer player) {
		Chaotization.start(player);
	}

	/**
	 * Opens a cave where the player looks.
	 *
	 * @param type null for a normal one
	 * @param size null for a random one
	 * @return whether there was room for it
	 */
	public static boolean cave(ServerPlayer player, @Nullable Cave type, CaveShape.@Nullable Size size) {
		MineWorld world = MineWorld.of(player.level());
		return world != null && CaveBuilder.open(player, world, mineTarget(player), player.getLookAngle(), type,
				size == null ? CaveShape.Size.random(RexSettings.of(player), OreRolls.RANDOM) : size, RexSettings.of(player).get(Settings.PICKAXE_LUCK));
	}

	/** Into the backpack if it goes there, or the inventory, or at the player's feet if that is full. */
	public static void give(ServerPlayer player, ItemStack stack) {
		if (Backpack.get(player).collect(player, stack)) {
			return;
		}

		player.getInventory().add(stack);

		if (!stack.isEmpty()) {
			player.level().addFreshEntity(new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack));
		}
	}

	/** Mines the block that the player looks at, or picks a spot in the air in front of them. */
	private static BlockPos mineTarget(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
		BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

		if (hit.getType() == HitResult.Type.BLOCK) {
			AbilityManager.mineByAbility(player, hit.getBlockPos(), player.getMainHandItem(), 1.0);
			return hit.getBlockPos();
		}

		return BlockPos.containing(eye.add(player.getLookAngle().scale(3.0)));
	}
}
