package io.github.slydera.rex;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** The charge that ability blocks build up, and what a right-click does with it. */
public final class Chaotization {
	private static final Identifier SPEED_ID = RexMod.id("chaotized");
	private static final Identifier TRAP_ID = RexMod.id("trapped");
	private static final int MESSAGE_INTERVAL = 10;
	private static final int HELD_CLICK_TICKS = 8;
	private static final Map<ServerPlayer, Long> LAST_CLICK = new WeakHashMap<>();

	private Chaotization() {
	}

	static void charge(ServerPlayer player) {
		PrismState state = PrismState.get(player);

		if (state.ready() || state.chaotized() && !PrismConfig.CHARGE_WHILE_CHAOTIZED) {
			return;
		}

		PrismState charged = state.withCharge(state.charge() + 1);
		PrismState.set(player, charged);

		if (charged.ready()) {
			player.sendOverlayMessage(Component.translatable("message.rex.ready"));
			PrismVisuals.sound(player.level(), player.position(), SoundEvents.BEACON_POWER_SELECT, 0.6F, 1.6F);
		} else if (player.level().getGameTime() % MESSAGE_INTERVAL == 0) {
			player.sendOverlayMessage(chargeMessage(charged));
		}
	}

	private static Component chargeMessage(PrismState state) {
		return Component.translatable("message.rex.charge", state.charge(), state.requirement());
	}

	/** Handles a right-click. A held button repeats every few ticks and counts as one click. */
	static void click(ServerPlayer player) {
		long now = player.level().getServer().getTickCount();
		Long last = LAST_CLICK.put(player, now);

		if (last == null || now - last > HELD_CLICK_TICKS) {
			use(player);
		}
	}

	/** Chaotizes the player when charged, and traps them when not. */
	public static void use(ServerPlayer player) {
		PrismState state = PrismState.get(player);

		// Also stops a held button from punishing the player right after a successful use
		if (player.isSpectator() || state.chaotized() || AbilityManager.isTrapped(player)) {
			return;
		}

		if (!state.ready()) {
			// Raised now, not when the prism shatters, so that leaving the game doesn't avoid it
			int penalty = player.getRandom().nextIntBetweenInclusive(PrismConfig.CHAOS_PENALTY_MIN, PrismConfig.CHAOS_PENALTY_MAX);
			PrismState.set(player, state.withRequirement(state.requirement() + penalty));
			AbilityManager.add(new PrismTrap(player));
			player.sendOverlayMessage(Component.translatable("message.rex.trapped"));
			updateModifiers(player);
			return;
		}

		PrismState.set(player, state.withCharge(0).withRequirement(PrismConfig.CHAOS_REQUIREMENT).withChaosTicks(PrismConfig.CHAOS_TICKS));
		updateModifiers(player);
		PrismVisuals.sound(player.level(), player.position(), SoundEvents.BEACON_ACTIVATE, 0.8F, 1.6F);

		for (int rgb : PrismVisuals.RAINBOW) {
			PrismVisuals.dust(player.level(), rgb, player.position().add(0.0, 1.0, 0.0), 8, 0.6);
		}
	}

	static void tick(ServerPlayer player) {
		PrismState state = PrismState.get(player);

		if (state.chaotized()) {
			int left = state.chaosTicks() - 1;
			PrismState.set(player, state.withChaosTicks(left));

			if (left == 0) {
				PrismVisuals.sound(player.level(), player.position(), SoundEvents.BEACON_DEACTIVATE, 0.6F, 1.4F);
			} else {
				if (left % 20 == 0) {
					player.sendOverlayMessage(Component.translatable("message.rex.chaotized", left / 20));
				}

				if (left % 4 == 0 && !player.isSpectator()) {
					Vec3 feet = player.position().add(0.0, 0.3, 0.0);
					PrismVisuals.dust(player.level(), PrismVisuals.hue(left / 40.0F), feet, 2, 0.2);
				}
			}
		}

		updateModifiers(player);
	}

	/** Makes the attributes match the state. Runs every tick, so nothing can leave a player stuck or fast. */
	private static void updateModifiers(ServerPlayer player) {
		boolean trapped = AbilityManager.isTrapped(player);
		setModifier(player, Attributes.MOVEMENT_SPEED, SPEED_ID, PrismConfig.CHAOS_SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
				PrismState.get(player).chaotized());
		setModifier(player, Attributes.MOVEMENT_SPEED, TRAP_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, trapped);
		setModifier(player, Attributes.JUMP_STRENGTH, TRAP_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, trapped);
		setModifier(player, Attributes.GRAVITY, TRAP_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, trapped);
	}

	private static void setModifier(
			ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount, AttributeModifier.Operation operation, boolean wanted
	) {
		AttributeInstance instance = player.getAttribute(attribute);

		if (instance == null || instance.hasModifier(id) == wanted) {
			return;
		}

		if (wanted) {
			// Transient: never saved with the player
			instance.addTransientModifier(new AttributeModifier(id, amount, operation));
		} else {
			instance.removeModifier(id);
		}
	}
}
