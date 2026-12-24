package io.github.slydera.rex.client.backpack;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.SequencedMap;

import io.github.slydera.rex.BackpackPayloads;
import net.minecraft.world.item.Item;

/** The client's copy of the player's backpack. */
public final class ClientBackpack {
	/** From the item added longest ago to the one added last. */
	private static final SequencedMap<Item, Long> COUNTS = new LinkedHashMap<>();
	private static boolean autoCollect = true;
	private static int version;

	private ClientBackpack() {
	}

	static void update(BackpackPayloads.Update update) {
		if (update.full()) {
			COUNTS.clear();
		}

		for (BackpackPayloads.Change change : update.changes()) {
			if (change.count() > COUNTS.getOrDefault(change.item(), 0L)) {
				// Taken out first, so that the item moves to the end
				COUNTS.remove(change.item());
			}

			if (change.count() > 0) {
				COUNTS.put(change.item(), change.count());
			} else {
				COUNTS.remove(change.item());
			}
		}

		autoCollect = update.autoCollect();
		version++;
	}

	static void clear() {
		COUNTS.clear();
		autoCollect = true;
		version++;
	}

	public static SequencedMap<Item, Long> counts() {
		return Collections.unmodifiableSequencedMap(COUNTS);
	}

	public static long count(Item item) {
		return COUNTS.getOrDefault(item, 0L);
	}

	public static boolean autoCollects() {
		return autoCollect;
	}

	/** Changes whenever the contents do. */
	static int version() {
		return version;
	}
}
