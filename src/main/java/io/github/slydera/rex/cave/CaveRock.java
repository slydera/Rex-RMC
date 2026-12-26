package io.github.slydera.rex.cave;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * What a special cave is made of. The air next to it carries a few motes that belong to the cave. They are Minecraft's own
 * particles, so shader packs show them too, and the Particles setting thins them out.
 */
public final class CaveRock extends Block {
	/** The game asks about 40 blocks of a cave's walls in each tick, so this makes about 15 motes a second. */
	private static final int CHANCE = 50;

	/**
	 * Where the block is, in steps of {@link #TILES}. The rock is one large picture over so many blocks, and each block shows
	 * its part of it, see {@code art/ores/cave_rocks.py}.
	 */
	static final int TILES = 4;
	static final IntegerProperty X = IntegerProperty.create("x", 0, TILES - 1);
	static final IntegerProperty Y = IntegerProperty.create("y", 0, TILES - 1);
	static final IntegerProperty Z = IntegerProperty.create("z", 0, TILES - 1);

	/** The id of the cave. */
	public final String cave;

	public CaveRock(String cave, Properties properties) {
		super(properties);
		this.cave = cave;
	}

	/** The state with the part of the picture for this place. */
	static BlockState at(BlockState state, BlockPos pos) {
		return state.setValue(X, Math.floorMod(pos.getX(), TILES)).setValue(Y, Math.floorMod(pos.getY(), TILES)).setValue(Z, Math.floorMod(pos.getZ(), TILES));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(X, Y, Z);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return at(this.defaultBlockState(), context.getClickedPos());
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(CHANCE) != 0) {
			return;
		}

		BlockPos beside = pos.relative(Direction.getRandom(random));

		if (level.getBlockState(beside).isAir()) {
			this.mote(level, random, beside.getX() + random.nextDouble(), beside.getY() + random.nextDouble(), beside.getZ() + random.nextDouble());
		}
	}

	private void mote(Level level, RandomSource random, double x, double y, double z) {
		// The game multiplies the speeds of some of these by a hundredth or a quarter
		switch (this.cave) {
			case "frozen" -> level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, drift(random, 0.02), -0.01, drift(random, 0.02));
			case "metallic" -> level.addParticle(random.nextBoolean() ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.WAX_OFF, x, y, z, drift(random, 0.3), drift(random, 0.3), drift(random, 0.3));
			case "geode" -> {
				if (random.nextInt(3) == 0) {
					level.addParticle(ParticleTypes.WITCH, x, y, z, 0.0, 0.0, 0.0);
				} else {
					dust(level, random, random.nextBoolean() ? 0xB38EF3 : 0x7A5BD6, 0.7F, x, y, z);
				}
			}
			case "elemental" -> {
				switch (random.nextInt(3)) {
					case 0 -> level.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0.0, 0.01, 0.0);
					case 1 -> level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, drift(random, 0.02), -0.01, drift(random, 0.02));
					default -> dust(level, random, 0x62D84A, 0.8F, x, y, z);
				}
			}
			case "divine" -> {
				if (random.nextInt(3) == 0) {
					level.addParticle(ParticleTypes.END_ROD, x, y, z, drift(random, 0.01), 0.02, drift(random, 0.01));
				} else {
					dust(level, random, 0xFFF06A, 0.7F, x, y, z);
				}
			}
			case "prismatic" -> dust(level, random, Mth.hsvToRgb(random.nextFloat(), 0.75F, 1.0F), 0.9F, x, y, z);
			case "void" -> level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.PORTAL : ParticleTypes.REVERSE_PORTAL, x, y, z, drift(random, 0.03), drift(random, 0.03), drift(random, 0.03));
			case "gilded" -> {
				if (random.nextBoolean()) {
					level.addParticle(ParticleTypes.WAX_ON, x, y, z, drift(random, 2.0), 1.0, drift(random, 2.0));
				} else {
					dust(level, random, 0xFFCC40, 0.8F, x, y, z);
				}
			}
			default -> {
			}
		}
	}

	/** Slowly rising specks of a colour. */
	private static void dust(Level level, RandomSource random, int rgb, float size, double x, double y, double z) {
		ParticleOptions dust = new DustParticleOptions(rgb, size);
		level.addParticle(dust, x, y, z, drift(random, 0.1), 0.15, drift(random, 0.1));
	}

	private static double drift(RandomSource random, double most) {
		return (random.nextDouble() * 2.0 - 1.0) * most;
	}
}
