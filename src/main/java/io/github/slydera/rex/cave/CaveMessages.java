package io.github.slydera.rex.cave;

import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** One grey line in the chat for whoever opens a cave, as abilities often open them out of sight. Players can turn it off. */
public final class CaveMessages {
	private CaveMessages() {
	}

	static void init() {
		RexSettings.replace(RexMod.id("cave_messages"), Settings.CAVE_MESSAGES);
	}

	public static boolean isEnabled(ServerPlayer player) {
		return RexSettings.of(player).on(Settings.CAVE_MESSAGES);
	}

	public static void setEnabled(ServerPlayer player, boolean enabled) {
		RexSettings.choose(player, Settings.CAVE_MESSAGES, enabled);
	}

	/** @param cave null for one in the rock of the layers */
	static void send(ServerPlayer finder, @Nullable Cave cave, BlockPos mouth) {
		if (!isEnabled(finder)) {
			return;
		}

		int blocks = (int) Math.round(finder.getEyePosition().distanceTo(Vec3.atCenterOf(mouth)));
		MutableComponent message = cave == null ? Component.translatable("message.rex.cave.opened", blocks)
				: Component.translatable("message.rex.cave.opened_type", cave.displayName().withColor(cave.rgb()), blocks, Ores.chance(RexSettings.of(finder).whole(Settings.of(cave))));
		finder.sendSystemMessage(message.withStyle(style -> style.withColor(ChatFormatting.GRAY).withHoverEvent(new HoverEvent.ShowText(Component.translatable("message.rex.cave.turn_off")))));
	}
}
