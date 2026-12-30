package io.github.slydera.rex.client.gear;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.gear.GearSlot;
import io.github.slydera.rex.gear.WornGear;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What players see of worn gear: its slot in the inventory, the gear on everybody's back and the wind behind it. */
public final class GearClient {
	/** In the creative inventory, on the other side of the armor than the shield. */
	public static final int CREATIVE_X = 127;
	public static final int CREATIVE_Y = 20;
	private static final Identifier FRAME = Identifier.withDefaultNamespace("container/slot");

	/** Blocks a tick. A sprint without any help is 0.28 */
	private static final float FULL_SPEED = 0.36F;
	private static final float TRAIL_POWER = 0.75F;
	private static final DustColorTransitionOptions WIND = new DustColorTransitionOptions(0x6FF7E8, 0xE8FFFC, 0.55F);
	private static final Map<Player, Motor> MOTORS = new HashMap<>();

	/** The turbines of one player. */
	private static final class Motor {
		private float angle;
		private float angleBefore;
		private float power;
		private float powerBefore;
	}

	private GearClient() {
	}

	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new WornGearLayer(avatar));
			}
		});
		ClientTickEvents.END_LEVEL_TICK.register(GearClient::tick);
	}

	private static void tick(ClientLevel level) {
		for (Iterator<Player> iterator = MOTORS.keySet().iterator(); iterator.hasNext();) {
			Player player = iterator.next();

			if (player.isRemoved() || player.level() != level || WornGear.of(player) == null) {
				iterator.remove();
			}
		}

		for (Player player : level.players()) {
			if (WornGear.of(player) != null) {
				Motor motor = MOTORS.computeIfAbsent(player, key -> new Motor());
				float speed = (float) Math.sqrt(Mth.square(player.getX() - player.xo) + Mth.square(player.getZ() - player.zo));
				float wanted = player.isPassenger() ? 0.0F : Mth.clamp(speed / FULL_SPEED, 0.0F, 1.0F);
				motor.powerBefore = motor.power;
				motor.angleBefore = motor.angle;
				motor.power += (wanted - motor.power) * (wanted > motor.power ? 0.3F : 0.12F);
				motor.angle += 0.12F + 1.35F * motor.power;

				if (motor.power > TRAIL_POWER) {
					trail(level, player);
				}
			}
		}
	}

	/** Not in the way of the player's own eyes, and not for those who can't be seen. */
	private static void trail(ClientLevel level, Player player) {
		Minecraft minecraft = Minecraft.getInstance();

		if (!Option.GEAR_TRAIL.isOn() || player.isInvisible() || player.isSpectator() || player == minecraft.getCameraEntity() && minecraft.options.getCameraType().isFirstPerson()) {
			return;
		}

		Vec3 back = Vec3.directionFromRotation(0.0F, player.yBodyRot).scale(-1.0);
		Vec3 right = new Vec3(back.z, 0.0, -back.x);
		Vec3 middle = player.position().add(0.0, 1.17 * player.getScale() - (player.isCrouching() ? 0.3 : 0.0), 0.0).add(back.scale(0.95));

		for (int side = -1; side <= 1; side += 2) {
			Vec3 pos = middle.add(right.scale(0.31 * side)).offsetRandom(player.getRandom(), 0.12F);
			level.addParticle(WIND, pos.x, pos.y, pos.z, back.x * 0.12, 0.0, back.z * 0.12);
		}
	}

	/** Runs whenever a player is about to be drawn, in the world or on a screen. */
	public static void extract(Player player, AvatarRenderState state, float partialTick) {
		Gear gear = WornGear.of(player);

		if (gear == null) {
			state.setData(WornGearLayer.LOOK, null);
			return;
		}

		Motor motor = MOTORS.computeIfAbsent(player, key -> new Motor());
		ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
		boolean wings = chest.has(DataComponents.GLIDER);
		state.setData(WornGearLayer.LOOK, new WornGearLayer.Look(gear, Mth.lerp(partialTick, motor.angleBefore, motor.angle), Mth.lerp(partialTick, motor.powerBefore, motor.power),
				state.ageInTicks, !chest.isEmpty() && !wings, wings));
		// It would hang right through the turbines
		state.showCape = false;
	}

	/** The frame around the slot, as the background of the inventory has none there. */
	public static void frame(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, FRAME, x - 1, y - 1, 18, 18);
	}

	/** Says what the empty slot is for. */
	public static void explain(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY) {
		if (slot != null && !slot.hasItem() && GearSlot.ICON.equals(slot.getNoItemIcon())) {
			graphics.setTooltipForNextFrame(Component.translatable("gear.rex.slot"), mouseX, mouseY);
		}
	}
}
