package io.github.slydera.rex.mine;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** Which worlds a player has opened. They stay open for good, whatever happens to the gate, and also after a death. */
public final class MineAccess {
	private static final AttachmentType<Set<String>> OPENED = AttachmentRegistry.create(
			RexMod.id("opened_worlds"), builder -> builder.persistent(Codec.STRING.listOf().<Set<String>>xmap(Set::copyOf, List::copyOf)).copyOnDeath());

	private MineAccess() {
	}

	static void init() {
		// Loads the class, which registers the attachment before any player is read
	}

	/** Whether the player has been through a gate to this world, or doesn't need one. */
	public static boolean mayEnter(ServerPlayer player, MineWorld world) {
		return !RexSettings.of(player).on(Settings.NEEDS_GATE) || player.getAttachedOrElse(OPENED, Set.of()).contains(world.id);
	}

	/** Returns false if it was open already. */
	public static boolean unlock(ServerPlayer player, MineWorld world) {
		return change(player, world, true);
	}

	/** Returns false if it was locked already. */
	public static boolean lock(ServerPlayer player, MineWorld world) {
		return change(player, world, false);
	}

	private static boolean change(ServerPlayer player, MineWorld world, boolean open) {
		Set<String> opened = new HashSet<>(player.getAttachedOrElse(OPENED, Set.of()));

		if (!(open ? opened.add(world.id) : opened.remove(world.id))) {
			return false;
		}

		player.setAttached(OPENED, Set.copyOf(opened));
		return true;
	}
}
