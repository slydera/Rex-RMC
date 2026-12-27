package io.github.slydera.rex;

import java.util.Map;
import java.util.WeakHashMap;

import io.github.slydera.rex.mine.MinePickaxes;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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

/** The charge that mined blocks build up, and what the Chaotize key does with it. */
public final class Chaotization {
	/** The client's key mapping; the server only names it in messages. */
	public static final String KEY = "key.rex.chaotize";
	private static final Identifier SPEED_ID = RexMod.id("chaotized");
	private static final Identifier TRAP_ID = RexMod.id("trapped");
	private static final Identifier REACH_ID = RexMod.id("extra_reach");
	private static final Identifier MINING_ID = RexMod.id("extra_mining_speed");
	/** Between updates of the charge circle, which would otherwise be sent for every block. */
	private static final int CHARGE_SYNC_TICKS = 3;
	/** What each client was last told. */
	private static final Map<ServerPlayer, ChaosStatusPayload> SENT = new WeakHashMap<>();

	private Chaotization() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(ChaosStatusPayload.TYPE, ChaosStatusPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ChaotizePayload.TYPE, ChaotizePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ChaotizePayload.TYPE, (payload, context) -> use(context.player()));
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> SENT.remove(listener.getPlayer()));
	}

	static void charge(ServerPlayer player) {
		PrismState state = PrismState.get(player);

		if (state.ready() || state.chaotized() && !RexSettings.of(player).on(Settings.CHAOS_RECHARGE)) {
			return;
		}

		PrismState charged = state.withCharge(state.charge() + 1);
		PrismState.set(player, charged);

		if (charged.ready()) {
			announceReady(player);
			PrismVisuals.sound(player.level(), player.position(), SoundEvents.BEACON_POWER_SELECT, 0.6F, 1.6F);
		}
	}

	static void announceReady(ServerPlayer player) {
		player.sendOverlayMessage(Component.translatable("message.rex.ready", Component.keybind(KEY)));
	}

	/** Chaotizes the player when charged, and traps them when not. Needs the Prism of Chaos in the main hand. */
	public static void use(ServerPlayer player) {
		PrismState state = PrismState.get(player);

		if (!AbilityManager.holds(player, Pickaxe.PRISM_OF_CHAOS) || !player.isAlive() || player.isSpectator() || state.chaotized() || AbilityManager.isTrapped(player)) {
			return;
		}

		if (!state.ready()) {
			// Raised now, not when the prism shatters, so that leaving the game doesn't avoid it
			int penalty = RexSettings.of(player).between(player.getRandom(), Settings.PENALTY_MIN, Settings.PENALTY_MAX);
			PrismState.set(player, state.withPenalty(state.penalty() + penalty));
			AbilityManager.add(new PrismTrap(player));
			player.sendOverlayMessage(Component.translatable("message.rex.trapped"));
			updateModifiers(player);
			return;
		}

		start(player);
	}

	/** Whatever the charge is, which this uses up. */
	static void start(ServerPlayer player) {
		PrismState.set(player, PrismState.get(player).chaotize(RexSettings.of(player).ticksBetween(player.getRandom(), Settings.CHAOS_MIN, Settings.CHAOS_MAX)));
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
			} else if (left % 4 == 0 && !player.isSpectator()) {
				Vec3 feet = player.position().add(0.0, 0.3, 0.0);
				PrismVisuals.dust(player.level(), PrismVisuals.hue(left / 40.0F), feet, 2, 0.2);
			}
		}

		updateModifiers(player);
		sync(player);
	}

	/** Keeps the client's charge circle up to date without a packet for every block. */
	private static void sync(ServerPlayer player) {
		ChaosStatusPayload now = ChaosStatusPayload.of(PrismState.get(player));
		ChaosStatusPayload sent = SENT.get(player);

		if (sent != null) {
			boolean chaosChanged = sent.chaosTicks() > 0 != now.chaosTicks() > 0 || now.chaosTicks() > 0 && now.chaosTicks() % 20 == 0;
			boolean full = now.charge() >= now.requirement() && sent.charge() < sent.requirement();
			boolean chargeChanged = sent.charge() != now.charge() && player.tickCount % CHARGE_SYNC_TICKS == 0;

			if (!chaosChanged && !full && !chargeChanged && sent.requirement() == now.requirement()) {
				return;
			}
		}

		if (ServerPlayNetworking.canSend(player, ChaosStatusPayload.TYPE)) {
			ServerPlayNetworking.send(player, now);
			SENT.put(player, now);
		}
	}

	/** Makes the attributes match the state. Runs every tick, so nothing can leave a player stuck or fast. */
	private static void updateModifiers(ServerPlayer player) {
		SettingValues settings = RexSettings.of(player);
		boolean trapped = AbilityManager.isTrapped(player);
		setModifier(player, Attributes.MOVEMENT_SPEED, SPEED_ID, settings.get(Settings.CHAOS_SPEED) - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
				PrismState.get(player).chaotized());
		setModifier(player, Attributes.MOVEMENT_SPEED, TRAP_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, trapped);
		setModifier(player, Attributes.JUMP_STRENGTH, TRAP_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, trapped);
		setModifier(player, Attributes.GRAVITY, TRAP_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, trapped);
		// For the Prism of Chaos, on top of what it brings itself
		double reach = AbilityManager.holds(player, Pickaxe.PRISM_OF_CHAOS) ? settings.get(Settings.PICKAXE_REACH) - 1.0 - PrismConfig.REACH_BONUS : MinePickaxes.extraReach(player);
		setModifier(player, Attributes.BLOCK_INTERACTION_RANGE, REACH_ID, reach, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, reach != 0.0);
		double speed = settings.get(Settings.RAVAGER_SPEED) - 1.0;
		setModifier(player, Attributes.BLOCK_BREAK_SPEED, MINING_ID, speed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE,
				speed != 0.0 && AbilityManager.holds(player, Pickaxe.STONE_RAVAGER));
	}

	private static void setModifier(
			ServerPlayer player, Holder<Attribute> attribute, Identifier id, double amount, AttributeModifier.Operation operation, boolean wanted
	) {
		AttributeInstance instance = player.getAttribute(attribute);

		if (instance == null) {
			return;
		}

		AttributeModifier now = instance.getModifier(id);

		if (wanted ? now != null && now.amount() == amount : now == null) {
			return;
		}

		if (wanted) {
			// Transient: never saved with the player
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
		} else {
			instance.removeModifier(id);
		}
	}
}
