package io.github.slydera.rex.client.smith;

import java.util.List;

import net.minecraft.util.Mth;

/** When the hammer falls, and how high it is in between. Times are in ticks. */
enum Hammering {
	/** Three good blows, two taps to settle the iron, and a look at it while it is turned over. */
	WORK(98, new Blow(20, 1.0F), new Blow(44, 1.0F), new Blow(68, 1.0F), new Blow(77, 0.35F), new Blow(84, 0.35F)),
	/** For a player's pickaxe: no pause, and with all his strength. */
	FORGE(14, new Blow(12, 1.6F)),
	/** Clicks of a wrench: a bolt here, a bolt there, and a look at it. */
	TINKER(104, new Blow(14, 0.8F), new Blow(24, 0.8F), new Blow(34, 1.0F), new Blow(56, 0.8F), new Blow(66, 1.0F)),
	/** For a player's gear, as fast as the wrench goes. */
	BUILD(14, new Blow(12, 1.4F));

	/** Longer than this he doesn't lift it. */
	private static final float LONGEST_SWING = 24.0F;

	/** @param strength 1 for a good one */
	record Blow(float at, float strength) {
		/** How far the hammer goes up for it, from 0 to about 1. */
		float lift() {
			return Math.min(this.strength, 1.12F);
		}
	}

	/** After this it starts again. */
	final int length;
	private final List<Blow> blows;

	Hammering(int length, Blow... blows) {
		this.length = length;
		this.blows = List.of(blows);
	}

	/** The one that falls in the tick that ends now, or null. */
	Blow blow(int ticks) {
		return ticks <= 0 ? null : this.blows.stream().filter(blow -> blow.at == ticks % this.length).findFirst().orElse(null);
	}

	/** Where the hammer is: 0 on the iron, 1 up beside his head. */
	float height(float ticks) {
		Swing swing = this.swing(ticks);
		float way = swing.way;

		if (way < 0.0F) {
			return 0.0F;
		} else if (way < 0.14F) {
			// It jumps off the iron a little
			return 0.09F * swing.blow.lift() * Mth.sin(way / 0.14F * Mth.PI);
		} else if (way < 0.62F) {
			return swing.blow.lift() * Mth.smoothstep((way - 0.14F) / 0.48F);
		} else if (way < 0.78F) {
			return swing.blow.lift() * (1.0F + 0.05F * Mth.sin((way - 0.62F) / 0.16F * Mth.HALF_PI));
		}

		float down = (way - 0.78F) / 0.22F;
		return swing.blow.lift() * 1.05F * (1.0F - down * down * (1.6F - 0.6F * down));
	}

	/** How long ago the last blow was. */
	float since(float ticks) {
		float in = ticks % this.length;
		float last = -1000.0F;

		for (Blow blow : this.blows) {
			if (blow.at <= in) {
				last = blow.at;
			} else if (last < 0.0F && ticks > this.length) {
				last = blow.at - this.length;
			}
		}

		if (last < 0.0F && ticks > this.length) {
			last = this.blows.getLast().at - this.length;
		}

		return in - last;
	}

	/** 0 while he works the iron, 1 while he looks at it. */
	float pause(float ticks) {
		float in = ticks % this.length;
		float from = this.blows.getLast().at + 4.0F;
		return this.length - from < 8.0F ? 0.0F : Mth.smoothstep(Mth.clamp((in - from) / 4.0F, 0.0F, 1.0F));
	}

	/** @param way from the blow before at 0 to this one at 1, less than 0 as long as the hammer just lies there */
	private record Swing(Blow blow, float way) {
	}

	private Swing swing(float ticks) {
		float in = ticks % this.length;
		float before = this.blows.getLast().at - this.length;

		for (Blow blow : this.blows) {
			if (in < blow.at) {
				return new Swing(blow, way(in, before, blow.at));
			}

			before = blow.at;
		}

		Blow next = this.blows.getFirst();
		return new Swing(next, way(in, before, next.at + this.length));
	}

	private static float way(float ticks, float before, float at) {
		float start = Math.max(before, at - LONGEST_SWING);
		return (ticks - start) / (at - start);
	}
}
