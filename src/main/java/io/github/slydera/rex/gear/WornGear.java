package io.github.slydera.rex.gear;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.WareBond;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What gear does while it is worn. It works everywhere, and comes on top of potions and the speed of the islands. */
public final class WornGear {
	private static final Identifier SPEED_ID = RexMod.id("gear_speed");

	private WornGear() {
	}

	public static void init() {
		GearSlot.init();
		WearGear.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(WornGear::tick));
	}

	/** The gear that is worn and works for this player, or null. Also works in a player's own game, for all players there. */
	public static @Nullable Gear of(Player player) {
		ItemStack worn = GearSlot.worn(player);
		return GearSlot.fits(player, worn) ? Gear.of(worn) : null;
	}

	static void playEquip(ServerLevel level, Player player) {
		RexSounds.playAt(level, player.position(), Settings.SOUND_GEAR, SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 0.9F, 1.25F);
		RexSounds.playAt(level, player.position(), Settings.SOUND_GEAR, SoundEvents.BREEZE_JUMP, 0.45F, 1.6F);
	}

	/** Runs every tick, so that the speed also ends when the gear is taken off by a command or the like. */
	private static void tick(ServerPlayer player) {
		ItemStack worn = GearSlot.worn(player);

		if (!worn.isEmpty()) {
			WareBond.tick(worn, player.level(), player);

			if (worn.isEmpty()) {
				// They have taken a new one
				GearSlot.wear(player, ItemStack.EMPTY);
			}
		}

		AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);

		if (speed == null) {
			return;
		}

		Gear gear = of(player);

		if (gear == null) {
			speed.removeModifier(SPEED_ID);
			return;
		}

		double bonus = gear.speed(RexSettings.of(player)) - 1.0;
		AttributeModifier modifier = speed.getModifier(SPEED_ID);

		if (modifier == null || modifier.amount() != bonus) {
			// As the effect Speed does it. Transient: never saved with the player
			speed.addOrUpdateTransientModifier(new AttributeModifier(SPEED_ID, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}
}
