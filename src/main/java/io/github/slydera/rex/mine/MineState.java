package io.github.slydera.rex.mine;

import java.util.List;
import java.util.stream.LongStream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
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
			Codec.LONG_STREAM.fieldOf("changed").forGetter(state -> state.changed.longStream()),
			// Saves from before 0.24.0 don't have these
			Codec.BOOL.optionalFieldOf("restoring", false).forGetter(state -> state.restoring),
			later("changed_around").forGetter(state -> state.changedAround),
			later("unchecked").forGetter(state -> state.unchecked),
			later("unconnected").forGetter(state -> state.unconnected)
	).apply(i, MineState::new));
	// The game's data fixers know nothing of this file, and the one for command storage leaves unknown data alone
	private static final SavedDataType<MineState> TYPE = new SavedDataType<>(RexMod.id("mine"), MineState::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private String blueprint;
	private int mined;
	private boolean resetting;
	private final LongSet changed;
	private boolean restoring;
	private final LongSet changedAround;
	private final LongSet unchecked;
	private final LongSet unconnected;

	private MineState() {
		this("", 0, false, LongStream.empty(), false, new LongOpenHashSet(), new LongOpenHashSet(), new LongOpenHashSet());
	}

	private MineState(String blueprint, int mined, boolean resetting, LongStream changed, boolean restoring, LongSet changedAround, LongSet unchecked, LongSet unconnected) {
		this.blueprint = blueprint;
		this.mined = mined;
		this.resetting = resetting;
		this.changed = new LongOpenHashSet(changed.toArray());
		this.restoring = restoring;
		this.changedAround = changedAround;
		this.unchecked = unchecked;
		this.unconnected = unconnected;
	}

	private static MapCodec<LongSet> later(String name) {
		return Codec.LONG.listOf().optionalFieldOf(name, List.of()).xmap(LongOpenHashSet::new, List::copyOf);
	}

	static MineState of(ServerLevel level, MineWorld world) {
		MineState state = level.getDataStorage().computeIfAbsent(TYPE);
		String blueprint = world.blueprint().id();

		if (!state.blueprint.equals(blueprint)) {
			// The chunks are new too
			state.blueprint = blueprint;
			state.changed.clear();
			state.changedAround.clear();
			state.unchecked.clear();
			state.unconnected.clear();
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

	/** Whether this reset is one of the whole world, and not only of the mine. */
	boolean restoring() {
		return this.restoring;
	}

	void startReset() {
		this.resetting = true;
		this.setDirty();
	}

	/** @param chunks all that the blueprint has, as older versions didn't note what changed outside of the mine */
	void startRestore(LongStream chunks) {
		this.restoring = true;
		this.changed.addAll(this.changedAround);
		this.changedAround.clear();
		chunks.forEach(this.unchecked::add);
		this.startReset();
	}

	/** Whether there is nothing left to put back. */
	boolean isRefilled() {
		return this.changed.isEmpty() && this.unchecked.isEmpty() && this.unconnected.isEmpty();
	}

	void finishReset() {
		this.resetting = false;
		this.restoring = false;
		this.setMined(0);
	}

	/** The sections, as {@link net.minecraft.core.SectionPos#asLong()}, that may differ from the blueprint and that this or the next reset refills. */
	LongSet changed() {
		return this.changed;
	}

	/** The chunks that have to be compared with the blueprint. */
	LongSet unchecked() {
		return this.unchecked;
	}

	/** Refilled chunks with fences and the like, which can only connect once everything around them is back. */
	LongSet unconnected() {
		return this.unconnected;
	}

	/** @param inMine whether a reset of the mine is enough to put this back */
	void addChanged(long section, boolean inMine) {
		this.add(inMine || this.restoring ? this.changed : this.changedAround, section);
	}

	/** To one of the sets of this state. */
	void add(LongSet set, long value) {
		if (set.add(value)) {
			this.setDirty();
		}
	}

	void remove(LongSet set, long value) {
		if (set.remove(value)) {
			this.setDirty();
		}
	}
}
