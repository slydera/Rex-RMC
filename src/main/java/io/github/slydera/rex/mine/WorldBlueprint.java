package io.github.slydera.rex.mine;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.zip.InflaterInputStream;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Every block of a mine world as {@code art/<world>/build.py} made it, and which part of it is the mine.
 *
 * <p>The file, all numbers big-endian: the letters REXW; the format version; the lowest section and the number of sections;
 * the palette's size and its block states as text; for each height, how far the mine reaches from the middle, as floats;
 * the height below which the layers go on forever to all sides; the top of the first layer, the height of each, the number
 * of layers and the palette index of each one's rock; the lowest chunk x and z and the number of chunks along both; the compressed size of each chunk, z by z for each x; then
 * the chunks. An unpacked chunk has, for each section from the bottom up, a 0 if it is empty, or a 1 and its 4096 palette
 * indices as shorts, x by x for each z of each y.
 */
public final class WorldBlueprint {
	/** The blocks of one section, in the order y, z, x. */
	@FunctionalInterface
	public interface SectionReader {
		void read(int sectionY, short[] blocks);
	}

	private static final int FORMAT = 2;
	private static final int SECTION_BLOCKS = 16 * 16 * 16;
	/** Thickness of the bedrock above and below the endless layers. */
	private static final int BEDROCK = 2;
	/** Width of the kerb around the mine's mouth, and how far up the hollow above it reaches. */
	private static final double KERB = 1.6;
	private static final int HOLLOW = 35;
	private static final Map<MineWorld, WorldBlueprint> LOADED = new EnumMap<>(MineWorld.class);

	private final String id;
	private final int minSection;
	private final int sections;
	private final BlockState[] palette;
	private final float[] mineRadius;
	private final int endlessTop;
	private final int layerTop;
	private final int layerHeight;
	private final BlockState[] layers;
	private final int minChunkX;
	private final int minChunkZ;
	private final int chunksX;
	private final int chunksZ;
	private final byte[][] chunks;

	private WorldBlueprint(String name, byte[] file) throws IOException {
		this.id = hash(file);
		DataInputStream in = new DataInputStream(new ByteArrayInputStream(file));

		if (in.readInt() != 0x52455857 || in.readInt() != FORMAT) {
			throw new IOException(name + " is not a world of format " + FORMAT);
		}

		this.minSection = in.readInt();
		this.sections = in.readInt();
		this.palette = new BlockState[in.readInt()];

		for (int i = 0; i < this.palette.length; i++) {
			String block = in.readUTF();

			try {
				this.palette[i] = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, block, false).blockState();
			} catch (CommandSyntaxException e) {
				throw new IOException(name + " has a block that does not exist: " + block, e);
			}
		}

		this.mineRadius = new float[this.sections * 16];

		for (int i = 0; i < this.mineRadius.length; i++) {
			this.mineRadius[i] = in.readFloat();
		}

		this.endlessTop = in.readInt();
		this.layerTop = in.readInt();
		this.layerHeight = in.readInt();
		this.layers = new BlockState[in.readInt()];

		for (int i = 0; i < this.layers.length; i++) {
			this.layers[i] = this.palette[in.readInt()];
		}

		this.minChunkX = in.readInt();
		this.minChunkZ = in.readInt();
		this.chunksX = in.readInt();
		this.chunksZ = in.readInt();
		this.chunks = new byte[this.chunksX * this.chunksZ][];

		for (int i = 0; i < this.chunks.length; i++) {
			this.chunks[i] = new byte[in.readInt()];
		}

		for (byte[] chunk : this.chunks) {
			in.readFully(chunk);
		}
	}

	static WorldBlueprint of(MineWorld world) {
		synchronized (LOADED) {
			return LOADED.computeIfAbsent(world, WorldBlueprint::load);
		}
	}

	private static WorldBlueprint load(MineWorld world) {
		String name = "/worlds/" + world.id + ".bin";

		try (InputStream in = WorldBlueprint.class.getResourceAsStream(name)) {
			if (in == null) {
				throw new IOException(name + " is missing");
			}

			return new WorldBlueprint(name, in.readAllBytes());
		} catch (IOException e) {
			throw new UncheckedIOException("Could not load " + name, e);
		}
	}

	/** Changes with the blocks, so that saves know when their copy is out of date. */
	public String id() {
		return this.id;
	}

	/** Whether players may dig here. */
	public boolean inMine(BlockPos pos) {
		int y = pos.getY() - this.minSection * 16;

		if (y < 0 || y >= this.mineRadius.length || this.mineRadius[y] <= 0.0F) {
			return false;
		}

		double x = pos.getX();
		double z = pos.getZ();
		return x * x + z * z <= (double) this.mineRadius[y] * this.mineRadius[y];
	}

	/** Whether this is on or above the island, and not in the mine, in the hollow right above its mouth or below the ground. */
	public boolean onIsland(Vec3 pos) {
		if (pos.y <= this.rockTop() || this.inMine(BlockPos.containing(pos))) {
			return false;
		}

		double mouth = this.mineRadius[this.layerTop - 1 - this.minY()] + KERB;
		return pos.y > this.layerTop + HOLLOW || pos.horizontalDistanceSqr() > mouth * mouth;
	}

	/** Where the first layer starts. Players above it are at the surface. */
	public int layerTop() {
		return this.layerTop;
	}

	public int layerHeight() {
		return this.layerHeight;
	}

	/** The rock that the layer is made of. */
	public BlockState layerRock(int layer) {
		return this.layers[layer];
	}

	/** The layer at this height, counted from 0. */
	public int layer(int y) {
		return Math.clamp((this.layerTop - y) / this.layerHeight, 0, this.layers.length - 1);
	}

	/** The layer that is made of this rock, or -1. Where layers meet, this and not the height tells which one it is. */
	public int layerOf(BlockState state) {
		for (int i = 0; i < this.layers.length; i++) {
			if (this.layers[i] == state) {
				return i;
			}
		}

		return -1;
	}

	/** The highest and the lowest block that {@link #rock} knows. */
	public int rockTop() {
		return this.endlessTop + BEDROCK;
	}

	public int rockBottom() {
		return this.layerTop - this.layerHeight * this.layers.length - BEDROCK;
	}

	/** What fills the world at this height, however far out: the rock of the layer, or bedrock above and below them all. */
	public BlockState rock(int y) {
		return y > this.endlessTop || y < this.rockBottom() + BEDROCK ? Blocks.BEDROCK.defaultBlockState() : this.layers[this.layer(y)];
	}

	/**
	 * What a new chunk gets here. Air is cave air where {@link EndlessRock} can make rock.
	 *
	 * @param index      in the palette
	 * @param emptyChunk whether the blueprint has nothing at all in this chunk
	 */
	BlockState generated(int index, int y, boolean emptyChunk) {
		if (index != 0 || y < this.rockBottom() || y > this.rockTop()) {
			return this.palette[index];
		}

		// Without a shade, the rock made below an open sky would throw a shadow hundreds of blocks deep each time
		return emptyChunk && y == this.rockTop() ? MineBlocks.SHADE.defaultBlockState() : Blocks.CAVE_AIR.defaultBlockState();
	}

	public int paletteSize() {
		return this.palette.length;
	}

	public BlockState state(int index) {
		return this.palette[index];
	}

	public int minY() {
		return this.minSection * 16;
	}

	public int height() {
		return this.sections * 16;
	}

	/** Passes on each section of the chunk that has blocks. The array is used again for the next one. */
	public void read(int chunkX, int chunkZ, SectionReader reader) {
		byte[] packed = this.chunk(chunkX, chunkZ);

		if (packed == null) {
			return;
		}

		short[] blocks = new short[SECTION_BLOCKS];
		byte[] bytes = new byte[SECTION_BLOCKS * 2];

		try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(packed)))) {
			for (int section = 0; section < this.sections; section++) {
				if (in.readByte() == 0) {
					continue;
				}

				in.readFully(bytes);

				for (int i = 0; i < SECTION_BLOCKS; i++) {
					blocks[i] = (short) (bytes[i * 2] << 8 | bytes[i * 2 + 1] & 0xFF);
				}

				reader.read(this.minSection + section, blocks);
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Chunk " + chunkX + " " + chunkZ + " is damaged", e);
		}
	}

	/** Every chunk that has blocks, as {@link ChunkPos#pack(int, int)}. */
	LongStream chunks() {
		return IntStream.range(0, this.chunks.length).filter(i -> this.chunks[i].length > 0)
				.mapToLong(i -> ChunkPos.pack(this.minChunkX + i / this.chunksZ, this.minChunkZ + i % this.chunksZ));
	}

	private byte @Nullable [] chunk(int chunkX, int chunkZ) {
		int x = chunkX - this.minChunkX;
		int z = chunkZ - this.minChunkZ;

		if (x < 0 || z < 0 || x >= this.chunksX || z >= this.chunksZ) {
			return null;
		}

		byte[] packed = this.chunks[x * this.chunksZ + z];
		return packed.length == 0 ? null : packed;
	}

	private static String hash(byte[] file) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file), 0, 16);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
