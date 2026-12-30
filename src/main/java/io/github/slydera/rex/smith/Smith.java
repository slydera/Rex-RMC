package io.github.slydera.rex.smith;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.gear.Gear;
import io.github.slydera.rex.gear.WearGear;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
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

/** The server's side of the shops: who has met whom, which recipes are pinned to the screen, and the making itself. */
public final class Smith {
	/** How close a player has to be to a shopkeeper to have something made. */
	public static final double REACH = 16.0;

	/** Why something can't be made right now, or that it can. */
	public enum Answer {
		YES("yes"),
		OWNED("owned"),
		/** Shopkeepers don't work for strangers. */
		NOT_MET("not_met"),
		TOO_FAR("too_far"),
		MISSING("missing");

		public final String id;

		Answer(String id) {
			this.id = id;
		}
	}

	/**
	 * What the shopkeepers and a player have to do with each other. The player's own game knows it too.
	 *
	 * @param met    the ids of the shops whose keeper they have talked to
	 * @param pinned the recipes on the player's screen, by the id of what they make, the one pinned last at the end
	 * @param hidden materials of those that the player doesn't want to see there, as ware/material
	 */
	public record State(List<String> met, List<String> pinned, List<String> hidden) {
		private static final State NEW = new State(List.of(), List.of(), List.of());
		/** Until there was a second shop, it only said whether they had met the blacksmith. */
		private static final Codec<List<String>> MET_CODEC = Codec.either(Codec.BOOL, Codec.STRING.listOf())
				.xmap(saved -> saved.map(met -> met ? List.of(Shop.SMITH.id) : List.of(), met -> met), Either::right);
		private static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				MET_CODEC.optionalFieldOf("met", List.of()).forGetter(State::met),
				Codec.STRING.listOf().optionalFieldOf("pinned", List.of()).forGetter(State::pinned),
				Codec.STRING.listOf().optionalFieldOf("hidden", List.of()).forGetter(State::hidden)
		).apply(instance, State::new));
		private static final StreamCodec<RegistryFriendlyByteBuf, State> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), State::met,
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), State::pinned,
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), State::hidden, State::new);

		public boolean hasMet(Shop shop) {
			return this.met.contains(shop.id);
		}

		public boolean isPinned(WareRecipe recipe) {
			return this.pinned.contains(recipe.ware().id());
		}

		/** Whether the material is on the screen, or would be if the recipe was. */
		public boolean shows(WareRecipe recipe, WareRecipe.Material material) {
			return !this.hidden.contains(key(recipe, material));
		}

		private static String key(WareRecipe recipe, WareRecipe.Material material) {
			return recipe.ware().id() + "/" + material.id();
		}

		private State pin(WareRecipe recipe, boolean on) {
			List<String> pins = new ArrayList<>(this.pinned);
			pins.remove(recipe.ware().id());

			if (on) {
				pins.add(recipe.ware().id());
			}

			// A recipe comes back whole
			List<String> rest = this.hidden.stream().filter(key -> !key.startsWith(recipe.ware().id() + "/")).toList();
			return new State(this.met, List.copyOf(pins), rest);
		}

		private State pin(WareRecipe recipe, WareRecipe.Material material, boolean on) {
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
		SmithBlocks.init();
		Shop.init();
		ShopRoom.init();
		PayloadTypeRegistry.serverboundPlay().register(SmithPayloads.Met.TYPE, SmithPayloads.Met.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SmithPayloads.Pin.TYPE, SmithPayloads.Pin.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SmithPayloads.Forge.TYPE, SmithPayloads.Forge.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SmithPayloads.Forged.TYPE, SmithPayloads.Forged.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(SmithPayloads.Met.TYPE, (payload, context) -> {
			Shop shop = Shop.byId(payload.shop());

			if (shop != null) {
				meet(context.player(), shop);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(SmithPayloads.Pin.TYPE, (payload, context) -> pin(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(SmithPayloads.Forge.TYPE, (payload, context) -> forge(context.player(), payload.ware()));
	}

	/** Also works in a player's own game. */
	public static State state(Player player) {
		return player.getAttachedOrElse(STATE, State.NEW);
	}

	/** Also works in a player's own game. */
	public static boolean isNear(Player player, Shop shop) {
		return shop.nearest(player) != null;
	}

	/**
	 * Also works in a player's own game.
	 *
	 * @param complete whether all materials are there, see {@link WareRecipe#isComplete}
	 */
	public static Answer ask(Player player, WareRecipe recipe, boolean complete) {
		if (OwnedWares.has(player, recipe.ware())) {
			return Answer.OWNED;
		} else if (!state(player).hasMet(recipe.ware().shop())) {
			return Answer.NOT_MET;
		} else if (!isNear(player, recipe.ware().shop())) {
			return Answer.TOO_FAR;
		}

		return complete ? Answer.YES : Answer.MISSING;
	}

	/** After the first talk. */
	public static void meet(ServerPlayer player, Shop shop) {
		State state = state(player);

		if (!state.hasMet(shop) && isNear(player, shop)) {
			player.setAttached(STATE, new State(Stream.concat(state.met.stream(), Stream.of(shop.id)).toList(), state.pinned, state.hidden));
		}
	}

	public static void pin(ServerPlayer player, SmithPayloads.Pin pin) {
		Ware ware = Ware.byId(pin.ware());
		WareRecipe recipe = ware == null ? null : WareRecipe.of(ware);
		State state = state(player);

		if (recipe == null || pin.on() && OwnedWares.has(player, ware)) {
			return;
		}

		if (pin.material().isEmpty()) {
			player.setAttached(STATE, state.pin(recipe, pin.on()));
			return;
		}

		recipe.materials().stream().filter(material -> material.id().equals(pin.material())).findFirst()
				.ifPresent(material -> player.setAttached(STATE, state.pin(recipe, material, pin.on())));
	}

	/** Takes the recipe of what they have now off the screen, however they got it. */
	public static void unpin(ServerPlayer player, Ware ware) {
		WareRecipe recipe = WareRecipe.of(ware);

		if (recipe != null && player.hasAttached(STATE)) {
			player.setAttached(STATE, state(player).pin(recipe, false));
		}
	}

	/** For operators: whatever is still missing, into the backpack. */
	public static void giveMaterials(ServerPlayer player, Ware ware) {
		WareRecipe recipe = WareRecipe.of(ware);

		if (recipe != null) {
			Backpack backpack = Backpack.get(player);

			for (WareRecipe.Material material : recipe.materials()) {
				long missing = material.needed(RexSettings.of(player)) - material.owned(player.getInventory(), backpack::count);

				if (missing > 0) {
					backpack.add(material.items().getFirst(), missing);
				}
			}
		}
	}

	/** Takes the materials and makes it the player's own. They equip pickaxes in the pickaxes menu, and gear goes right on their back. */
	public static Answer forge(ServerPlayer player, String id) {
		Ware ware = Ware.byId(id);
		WareRecipe recipe = ware == null ? null : WareRecipe.of(ware);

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
		OwnedWares.add(player, ware);
		RexSounds.play(player, ware.shop().sound(), SoundEvents.SMITHING_TABLE_USE, 1.0F, 0.8F);

		if (ware instanceof Gear gear) {
			WearGear.wear(player, gear);
		}

		if (ServerPlayNetworking.canSend(player, SmithPayloads.Forged.TYPE)) {
			ServerPlayNetworking.send(player, new SmithPayloads.Forged(ware.id()));
		}

		return answer;
	}
}
