package io.github.slydera.rex.mine;

import java.util.stream.LongStream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.slydera.rex.RexMod;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What a save remembers about a mine: how much of it was mined, and which sections have to be refilled. */
final class MineState extends SavedData {
	private static final Codec<MineState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("blueprint").forGetter(state -> state.blueprint),
			Codec.INT.fieldOf("mined").forGetter(state -> state.mined),
			Codec.BOOL.fieldOf("resetting").forGetter(state -> state.resetting),
			Codec.LONG_STREAM.fieldOf("changed").forGetter(state -> state.changed.longStream())
	).apply(i, MineState::new));
	// The game's data fixers know nothing of this file, and the one for command storage leaves unknown data alone
	private static final SavedDataType<MineState> TYPE = new SavedDataType<>(RexMod.id("mine"), MineState::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private String blueprint;
	private int mined;
	private boolean resetting;
	private final LongSet changed;

	private MineState() {
		this("", 0, false, LongStream.empty());
	}

	private MineState(String blueprint, int mined, boolean resetting, LongStream changed) {
		this.blueprint = blueprint;
		this.mined = mined;
		this.resetting = resetting;
		this.changed = new LongOpenHashSet(changed.toArray());
	}

	static MineState of(ServerLevel level, MineWorld world) {
		MineState state = level.getDataStorage().computeIfAbsent(TYPE);
		String blueprint = world.blueprint().id();

		if (!state.blueprint.equals(blueprint)) {
			// The chunks are new too
			state.blueprint = blueprint;
			state.changed.clear();
			state.finishReset();
		}

		return state;
	}

	int mined() {
		return this.mined;
	}

	void setMined(int mined) {
		this.mined = mined;
		this.setDirty();
	}

	boolean resetting() {
		return this.resetting;
	}

	void startReset() {
		this.resetting = true;
		this.setDirty();
	}

	void finishReset() {
		this.resetting = false;
		this.setMined(0);
	}

	/** The sections, as {@link net.minecraft.core.SectionPos#asLong()}, that may differ from the blueprint. */
	LongSet changed() {
		return this.changed;
	}

	void addChanged(long section) {
		if (this.changed.add(section)) {
			this.setDirty();
		}
	}

	void removeChanged(long section) {
		this.changed.remove(section);
		this.setDirty();
	}
}
