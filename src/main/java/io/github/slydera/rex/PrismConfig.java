package io.github.slydera.rex;

/**
 * Every tunable number of the Prism of Chaos. WIKI: taken from the REx: Reincarnated wiki.
 * GUESS: the wiki gives no value that fits Minecraft, so it was picked for feel.
 * BALANCE: changed after playing the mod.
 */
public final class PrismConfig {
	// Pickaxe
	/** GUESS. High enough to break obsidian at once. */
	public static final float MINING_SPEED = 2000.0F;
	/** BALANCE. Added to the distance at which blocks can be reached, as a share of it: 1 doubles it. */
	public static final double REACH_BONUS = 1.0;
	/** WIKI. Applies to every block mined, on top of the ability luck. */
	public static final double PICKAXE_LUCK = 2.0;
	/**
	 * GUESS. Whether luck also multiplies an ore that drops itself, which can be placed and mined again.
	 * In vanilla that is ancient debris, and any ore under Silk Touch.
	 */
	public static final boolean LUCK_ON_SELF_DROPS = false;

	// Light Refraction
	/** WIKI: 1 in 16. */
	public static final int REFRACTION_CHANCE = 16;
	/** WIKI. */
	public static final double REFRACTION_LUCK = 2.25;
	/** WIKI. */
	public static final int REFRACTION_BOUNCES = 7;
	/** GUESS. Directions tried at each bounce to find one that reaches another block. */
	public static final int REFRACTION_BOUNCE_TRIES = 24;
	/** GUESS. */
	public static final int REFRACTION_SEGMENT_TICKS = 2;
	/** GUESS. */
	public static final double REFRACTION_SEGMENT_LENGTH = 24.0;
	/** GUESS. */
	public static final float REFRACTION_BEAM_WIDTH = 0.18F;
	/** GUESS. */
	public static final int REFRACTION_FADE_TICKS = 12;

	// Color Shotgun
	/** WIKI: 1 in 85. */
	public static final int SHOTGUN_CHANCE = 85;
	/** WIKI. */
	public static final double SHOTGUN_LUCK = 2.0;
	/** WIKI: 2.7 seconds. */
	public static final int SHOTGUN_TICKS = 54;
	/** GUESS. Blocks per tick. */
	public static final double SHARD_SPEED = 0.6;
	/** GUESS. Degrees from the middle of the cone to its edge. */
	public static final double SHOTGUN_SPREAD_DEGREES = 18.0;
	/** GUESS. */
	public static final double SHARD_RADIUS = 0.6;
	/** GUESS. */
	public static final float SHARD_SIZE = 1.1F;

	// Color Shotgun, converging variant
	/** WIKI: every 14th activation. */
	public static final int PRISM_BEAM_EVERY = 14;
	/** WIKI. */
	public static final double PRISM_BEAM_LUCK = 2.5;
	/** GUESS. */
	public static final double PRISM_BEAM_RADIUS = 2.0;
	/** GUESS. */
	public static final int PRISM_BEAM_LENGTH = 32;
	/** GUESS. */
	public static final int PRISM_BEAM_CONVERGE_TICKS = 16;
	/** GUESS. */
	public static final int PRISM_BEAM_FIRE_TICKS = 8;
	/** GUESS. */
	public static final int PRISM_BEAM_FADE_TICKS = 10;

	// Prism Burst
	/** WIKI: 1 in 85. */
	public static final int BURST_CHANCE = 85;
	/** WIKI: luck of a red orb. */
	public static final double BURST_LUCK = 6.75;
	/** BALANCE: 2.5 seconds, the life of a red orb. The wiki's 6.75 seconds mined too much in Minecraft. */
	public static final int BURST_ORB_TICKS = 50;
	/** WIKI. */
	public static final int BURST_ORBS = 8;
	/** GUESS. */
	public static final int BURST_ORB_INTERVAL = 8;
	/** GUESS. Luck and life lost per step from red to violet, so violet keeps 40%. */
	public static final double BURST_LOSS_PER_COLOR = 0.1;
	/** GUESS. */
	public static final double ORB_RADIUS = 1.0;
	/** BALANCE. Blocks per tick. Orbs fly straight, so a red one gets 12.5 blocks far. */
	public static final double ORB_SPEED = 0.25;

	// Pyramidical Rupture
	/** WIKI: 1 in 135. */
	public static final int PYRAMID_CHANCE = 135;
	/** WIKI. */
	public static final double PYRAMID_LUCK = 2.0;
	/** BALANCE. */
	public static final int PYRAMID_HEIGHT = 11;
	/** BALANCE. Blocks from one side of the bottom layer to the other. */
	public static final int PYRAMID_BASE = 7;
	/** BALANCE. How far the bottom layer is below the mined block, so that a tall pyramid doesn't dig a deep hole. */
	public static final int PYRAMID_DEPTH = 3;
	/** GUESS. */
	public static final int PYRAMID_FADE_TICKS = 8;

	// Chaotization
	/** BALANCE. Blocks to mine with the pickaxe, by hand or by its abilities. Each charge needs a random number between these. */
	public static final int CHAOS_REQUIREMENT_MIN = 10_000;
	public static final int CHAOS_REQUIREMENT_MAX = 30_000;
	/** WIKI: 10,000 to 50,000, scaled 1/10. */
	public static final int CHAOS_PENALTY_MIN = 1_000;
	public static final int CHAOS_PENALTY_MAX = 5_000;
	/** BALANCE. Each Chaotization lasts a random time between these: 60 to 90 seconds. The wiki has 90. */
	public static final int CHAOS_TICKS_MIN = 1200;
	public static final int CHAOS_TICKS_MAX = 1800;
	/** WIKI: 50%. */
	public static final double CHAOS_EXTRA_BLOCK_CHANCE = 0.5;
	/** GUESS. Added to the walking speed: 1.5 is 2.5 times as fast. */
	public static final double CHAOS_SPEED_BONUS = 1.5;
	/** GUESS. Off, so that one Chaotization does not pay for the next. */
	public static final boolean CHARGE_WHILE_CHAOTIZED = false;
	/** GUESS: "a few seconds". */
	public static final int TRAP_TICKS = 60;

	// Server load, all GUESS
	/** Once a player's abilities have mined this many blocks in a tick, the rest of them wait for the next tick. */
	public static final int MAX_BLOCKS_PER_TICK = 320;
	/** The same for all players together. */
	public static final int MAX_BLOCKS_PER_TICK_SERVER = 1000;
	/** Abilities one player can have running before further rolls are ignored. */
	public static final int MAX_ACTIVE_ABILITIES = 10;
	/** Block break particles and sounds sent for ability blocks each tick. */
	public static final int MAX_BREAK_EFFECTS_PER_TICK = 6;

	private PrismConfig() {
	}
}
