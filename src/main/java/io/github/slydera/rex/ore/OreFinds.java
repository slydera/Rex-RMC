package io.github.slydera.rex.ore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.OreTier;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.cave.Cave;
import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * Tells of rare ores. When one comes to light there is only a chime, as somebody still has to get it. The chat hears of
 * Surreal and Mythic ones once they are mined. Until then the save remembers them, so that an ore that somebody has mined
 * and put back isn't a find again.
 */
public final class OreFinds extends SavedData {
	/** An ore in a wall that nobody has mined yet. */
	private record Find(BlockPos pos, String ore, int rarity, Optional<String> cave) {
		private static final Codec<Find> CODEC = RecordCodecBuilder.create(i -> i.group(
				BlockPos.CODEC.fieldOf("pos").forGetter(Find::pos),
				Codec.STRING.fieldOf("ore").forGetter(Find::ore),
				Codec.INT.fieldOf("rarity").forGetter(Find::rarity),
				Codec.STRING.optionalFieldOf("cave").forGetter(Find::cave)
		).apply(i, Find::new));
	}

	private static final Codec<OreFinds> CODEC = Find.CODEC.listOf().fieldOf("finds").codec().xmap(OreFinds::new, state -> List.copyOf(state.finds.values()));
	// As for MineState
	private static final SavedDataType<OreFinds> TYPE = new SavedDataType<>(RexMod.id("ore_finds"), OreFinds::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<BlockPos, Find> finds = new HashMap<>();

	private OreFinds() {
	}

	private OreFinds(List<Find> finds) {
		finds.forEach(find -> this.finds.put(find.pos, find));
	}

	private static OreFinds of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Remembers the ore that was just put there, if the chat has to hear of it one day. */
	public static void add(ServerLevel level, BlockPos pos, OreTable.Entry entry, @Nullable Cave cave) {
		if (entry.ore().tier().compareTo(OreTier.SURREAL) >= 0) {
			OreFinds state = of(level);
			state.finds.put(pos.immutable(), new Find(pos.immutable(), entry.ore().id(), entry.rarity(), Optional.ofNullable(cave).map(Cave::id)));
			state.setDirty();
		}
	}

	/** Whether finding it is worth a chime. */
	public static boolean isRare(Ore ore) {
		return ore.tier().compareTo(OreTier.MASTER) >= 0;
	}

	/** Only for the finder. */
	public static void chime(ServerPlayer finder) {
		RexSounds.play(finder, Settings.SOUND_UNCOVERED, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 1.0F);
	}

	/** For tests: whether what goes into the file and comes back out of it still knows of the ore at this place. */
	public static boolean isSaved(ServerLevel level, BlockPos pos) {
		return CODEC.encodeStart(NbtOps.INSTANCE, of(level)).flatMap(tag -> CODEC.parse(NbtOps.INSTANCE, tag)).getOrThrow().finds.containsKey(pos);
	}

	/** For the reset, which takes all ores away. */
	public static void clear(ServerLevel level) {
		OreFinds state = of(level);
		state.finds.clear();
		state.setDirty();
	}

	/** A Surreal ore is told to the player who mined it, a Mythic one to everybody in the mine. */
	static void onMined(ServerPlayer miner, BlockPos pos, BlockState state) {
		OreFinds all = of(miner.level());
		Find find = all.finds.remove(pos);

		if (find == null) {
			return;
		}

		all.setDirty();
		Ore ore = Ores.ALL.stream().filter(one -> one.id().equals(find.ore)).findFirst().orElse(null);

		// Something else may have come there since
		if (ore == null || !state.is(ore.block())) {
			return;
		}

		boolean mythic = ore.tier().compareTo(OreTier.MYTHIC) >= 0;
		Cave cave = find.cave.map(Caves::byId).orElse(null);
		Component name = ore.block().getName().withColor(ore.tier().rgb);
		Component chance = Ores.chance(find.rarity);

		for (ServerPlayer player : mythic ? miner.level().players() : List.of(miner)) {
			if (mythic) {
				RexSounds.play(player, Settings.SOUND_MINED, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1.0F);
			} else {
				RexSounds.play(player, Settings.SOUND_MINED, SoundEvents.TOTEM_USE, 0.5F, 1.0F);
			}

			if (!RexSettings.of(player).on(mythic ? Settings.TELL_MYTHIC : Settings.TELL_SURREAL)) {
				continue;
			}

			if (cave == null) {
				player.sendSystemMessage(player == miner ? Component.translatable("message.rex.ore.found", name, chance)
						: Component.translatable("message.rex.ore.found_by", miner.getDisplayName(), name, chance));
			} else {
				Component place = cave.displayName().withColor(cave.rgb());
				player.sendSystemMessage(player == miner ? Component.translatable("message.rex.ore.found_cave", name, place, chance)
						: Component.translatable("message.rex.ore.found_by_cave", miner.getDisplayName(), name, place, chance));
			}
		}
	}
}
