package io.github.slydera.rex.smith;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

/** The server's side of the blacksmith: who has met them, which recipes are pinned to the screen, and the forging itself. */
public final class Smith {
	/** How close a player has to be to a blacksmith to have something forged. */
	public static final double REACH = 16.0;

	/** Why a pickaxe can't be forged right now, or that it can. */
	public enum Answer {
		YES("yes"),
		OWNED("owned"),
		/** The blacksmith doesn't work for strangers. */
		NOT_MET("not_met"),
		TOO_FAR("too_far"),
		MISSING("missing");

		public final String id;

		Answer(String id) {
			this.id = id;
		}
	}

	/**
	 * What the blacksmith and a player have to do with each other. The player's own game knows it too.
	 *
	 * @param met    whether they have talked
	 * @param pinned the recipes on the player's screen, by the id of the pickaxe, the one pinned last at the end
	 * @param hidden materials of those that the player doesn't want to see there, as pickaxe/material
	 */
	public record State(boolean met, List<String> pinned, List<String> hidden) {
		private static final State NEW = new State(false, List.of(), List.of());
		private static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.BOOL.optionalFieldOf("met", false).forGetter(State::met),
				Codec.STRING.listOf().optionalFieldOf("pinned", List.of()).forGetter(State::pinned),
				Codec.STRING.listOf().optionalFieldOf("hidden", List.of()).forGetter(State::hidden)
		).apply(instance, State::new));
		private static final StreamCodec<RegistryFriendlyByteBuf, State> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, State::met,
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), State::pinned,
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), State::hidden, State::new);

		public boolean isPinned(PickaxeRecipe recipe) {
			return this.pinned.contains(recipe.pickaxe().id);
		}

		/** Whether the material is on the screen, or would be if the recipe was. */
		public boolean shows(PickaxeRecipe recipe, PickaxeRecipe.Material material) {
			return !this.hidden.contains(key(recipe, material));
		}

		private static String key(PickaxeRecipe recipe, PickaxeRecipe.Material material) {
			return recipe.pickaxe().id + "/" + material.id();
		}

		private State pin(PickaxeRecipe recipe, boolean on) {
			List<String> pins = new ArrayList<>(this.pinned);
			pins.remove(recipe.pickaxe().id);

			if (on) {
				pins.add(recipe.pickaxe().id);
			}

			// A recipe comes back whole
			List<String> rest = this.hidden.stream().filter(key -> !key.startsWith(recipe.pickaxe().id + "/")).toList();
			return new State(this.met, List.copyOf(pins), rest);
		}

		private State pin(PickaxeRecipe recipe, PickaxeRecipe.Material material, boolean on) {
			List<String> keys = new ArrayList<>(this.hidden);
			keys.remove(key(recipe, material));

			if (!on) {
				keys.add(key(recipe, material));
			}

			return new State(this.met, this.pinned, List.copyOf(keys));
		}
	}

	private static final AttachmentType<State> STATE = AttachmentRegistry.create(RexMod.id("smith"), builder -> builder
			.persistent(State.CODEC).copyOnDeath().syncWith(State.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	private Smith() {
	}

	public static void init() {
		BlacksmithEntity.init();
		SmithBlocks.init();
		Smithy.init();
		PayloadTypeRegistry.serverboundPlay().register(SmithPayloads.Met.TYPE, SmithPayloads.Met.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SmithPayloads.Pin.TYPE, SmithPayloads.Pin.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SmithPayloads.Forge.TYPE, SmithPayloads.Forge.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SmithPayloads.Forged.TYPE, SmithPayloads.Forged.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(SmithPayloads.Met.TYPE, (payload, context) -> meet(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(SmithPayloads.Pin.TYPE, (payload, context) -> pin(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(SmithPayloads.Forge.TYPE, (payload, context) -> forge(context.player(), payload.pickaxe()));
	}

	/** Also works in a player's own game. */
	public static State state(Player player) {
		return player.getAttachedOrElse(STATE, State.NEW);
	}

	/** Also works in a player's own game. */
	public static boolean isNear(Player player) {
		return !player.level().getEntitiesOfClass(BlacksmithEntity.class, player.getBoundingBox().inflate(REACH), smith -> smith.distanceToSqr(player) <= REACH * REACH).isEmpty();
	}

	/**
	 * Also works in a player's own game.
	 *
	 * @param complete whether all materials are there, see {@link PickaxeRecipe#isComplete}
	 */
	public static Answer ask(Player player, PickaxeRecipe recipe, boolean complete) {
		if (OwnedPickaxes.has(player, recipe.pickaxe())) {
			return Answer.OWNED;
		} else if (!state(player).met()) {
			return Answer.NOT_MET;
		} else if (!isNear(player)) {
			return Answer.TOO_FAR;
		}

		return complete ? Answer.YES : Answer.MISSING;
	}

	/** After the first talk. */
	public static void meet(ServerPlayer player) {
		State state = state(player);

		if (!state.met && isNear(player)) {
			player.setAttached(STATE, new State(true, state.pinned, state.hidden));
		}
	}

	public static void pin(ServerPlayer player, SmithPayloads.Pin pin) {
		Pickaxe pickaxe = Pickaxe.byId(pin.pickaxe());
		PickaxeRecipe recipe = pickaxe == null ? null : PickaxeRecipe.of(pickaxe);
		State state = state(player);

		if (recipe == null || pin.on() && OwnedPickaxes.has(player, pickaxe)) {
			return;
		}

		if (pin.material().isEmpty()) {
			player.setAttached(STATE, state.pin(recipe, pin.on()));
			return;
		}

		recipe.materials().stream().filter(material -> material.id().equals(pin.material())).findFirst()
				.ifPresent(material -> player.setAttached(STATE, state.pin(recipe, material, pin.on())));
	}

	/** Takes the recipe of a pickaxe that they have now off the screen, however they got it. */
	public static void unpin(ServerPlayer player, Pickaxe pickaxe) {
		PickaxeRecipe recipe = PickaxeRecipe.of(pickaxe);

		if (recipe != null && player.hasAttached(STATE)) {
			player.setAttached(STATE, state(player).pin(recipe, false));
		}
	}

	/** For operators: whatever is still missing, into the backpack. */
	public static void giveMaterials(ServerPlayer player, Pickaxe pickaxe) {
		PickaxeRecipe recipe = PickaxeRecipe.of(pickaxe);

		if (recipe != null) {
			Backpack backpack = Backpack.get(player);

			for (PickaxeRecipe.Material material : recipe.materials()) {
				long missing = material.needed(RexSettings.of(player)) - material.owned(player.getInventory(), backpack::count);

				if (missing > 0) {
					backpack.add(material.items().getFirst(), missing);
				}
			}
		}
	}

	/** Takes the materials and makes the pickaxe the player's own. They equip it in the pickaxes menu. */
	public static Answer forge(ServerPlayer player, String id) {
		Pickaxe pickaxe = Pickaxe.byId(id);
		PickaxeRecipe recipe = pickaxe == null ? null : PickaxeRecipe.of(pickaxe);

		if (recipe == null || !player.isAlive() || player.isSpectator()) {
			return Answer.MISSING;
		}

		SettingValues settings = RexSettings.of(player);
		Backpack backpack = Backpack.get(player);
		Answer answer = ask(player, recipe, recipe.isComplete(settings, player.getInventory(), backpack::count));

		if (answer != Answer.YES) {
			return answer;
		}

		recipe.take(settings, player.getInventory(), backpack);
		player.inventoryMenu.broadcastChanges();
		OwnedPickaxes.add(player, pickaxe);
		RexSounds.play(player, Settings.SOUND_SMITH, SoundEvents.SMITHING_TABLE_USE, 1.0F, 0.8F);

		if (ServerPlayNetworking.canSend(player, SmithPayloads.Forged.TYPE)) {
			ServerPlayNetworking.send(player, new SmithPayloads.Forged(pickaxe.id));
		}

		return answer;
	}
}
