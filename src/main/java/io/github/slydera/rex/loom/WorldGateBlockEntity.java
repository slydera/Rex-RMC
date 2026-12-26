package io.github.slydera.rex.loom;

import java.util.List;
import java.util.UUID;

import io.github.slydera.rex.RexSounds;
import io.github.slydera.rex.mine.MineAccess;
import io.github.slydera.rex.mine.MineTravel;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Lets players through, and knows when the gate was opened, as it grows for a few seconds. */
public final class WorldGateBlockEntity extends BlockEntity {
	/** First the knot rises. While it hovers, the ring grows from the ground, and the tree a little behind it. */
	public static final int RING_FROM = 14;
	public static final int RING_TO = 62;
	public static final int TREE_TO = 74;
	/** Then the knot flies to its place on top. That opens the way, which takes until the last of these. */
	public static final int SEATED = 80;
	public static final int OPEN_TICKS = 96;
	/** How much of the ring there is when each pair of gems appears, see art/worldloom/gate.py. */
	public static final float[] GEMS_AT = {0.41F, 0.59F, 0.77F};
	/** The middle of the ring, above the ground, and its radius. */
	public static final double RING_Y = 1.3;
	private static final double RING_RADIUS = 1.75;
	/** The pitches of a major chord, from its fifth up. */
	private static final float[] CHORD = {0.75F, 1.0F, 1.26F, 1.5F};
	/** From the middle of the gate to where players come back, so that they don't step into it again. */
	private static final double STEP_BACK = 1.6;
	private static final double HALF_WIDTH = 1.2;
	private static final double HALF_DEPTH = 0.2;
	private static final double HEIGHT = 2.7;

	private long openedAt;
	private @Nullable UUID owner;

	WorldGateBlockEntity(BlockPos pos, BlockState state) {
		super(Loom.GATE_ENTITY, pos, state);
	}

	void open(@Nullable LivingEntity by) {
		this.openedAt = this.level.getGameTime();
		this.owner = by == null ? null : by.getUUID();
		this.setChanged();
	}

	/** How many ticks ago it was opened. */
	public float age(float partialTick) {
		return this.level == null ? OPEN_TICKS : this.level.getGameTime() - this.openedAt + partialTick;
	}

	public Worldknot knot() {
		return ((WorldGateBlock) this.getBlockState().getBlock()).knot;
	}

	static void tick(Level level, BlockPos pos, BlockState state, WorldGateBlockEntity gate) {
		ServerLevel serverLevel = (ServerLevel) level;
		int age = (int) Math.min(gate.age(0.0F), OPEN_TICKS);

		if (age < OPEN_TICKS) {
			gate.playGrowth(serverLevel, age);
			return;
		}

		Vec3 middle = Vec3.atBottomCenterOf(pos);
		Direction.Axis through = state.getValue(HorizontalDirectionalBlock.FACING).getAxis();
		AABB way = through == Direction.Axis.Z
				? new AABB(middle.x - HALF_WIDTH, middle.y, middle.z - HALF_DEPTH, middle.x + HALF_WIDTH, middle.y + HEIGHT, middle.z + HALF_DEPTH)
				: new AABB(middle.x - HALF_DEPTH, middle.y, middle.z - HALF_WIDTH, middle.x + HALF_DEPTH, middle.y + HEIGHT, middle.z + HALF_WIDTH);

		for (ServerPlayer player : List.copyOf(serverLevel.players())) {
			if (player.isAlive() && !player.isSpectator() && player.getBoundingBox().intersects(way)) {
				if (player.isOnPortalCooldown()) {
					// Until they have stepped out of it
					player.setPortalCooldown();
				} else {
					gate.enter(player, middle, through);
				}
			}
		}
	}

	private void enter(ServerPlayer player, Vec3 middle, Direction.Axis through) {
		if (!MineAccess.mayEnter(player, this.knot().world) && !player.getUUID().equals(this.owner) && !RexSettings.of(player).on(Settings.SHARED_GATES)) {
			player.sendOverlayMessage(Component.translatable("message.rex.gate.not_yours"));
			return;
		}

		// They come back on the side from which they went in, with the gate behind them
		double side = Math.signum(player.position().get(through) - middle.get(through));
		// Whoever is exactly in the middle came from behind what they look at
		side = side != 0.0 ? side : -Math.signum(player.getLookAngle().get(through));
		Direction out = Direction.fromAxisAndDirection(through, side < 0.0 ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
		Vec3 back = middle.add(out.getUnitVec3().scale(STEP_BACK));
		boolean free = player.level().noBlockCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(back));
		MineTravel.enter(player, this.knot().world, free ? back : player.position(), out.toYRot());
	}

	/** A hum when the knot rises, creaking roots, a note for each pair of gems, and a chord when the way opens. */
	private void playGrowth(ServerLevel level, int age) {
		Vec3 pos = Vec3.atBottomCenterOf(this.getBlockPos()).add(0.0, RING_Y, 0.0);
		float grown = Mth.inverseLerp((float) age, RING_FROM, RING_TO);

		if (age == 1) {
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.8F, 0.6F);
		}

		if (grown > 0.0F && age < TREE_TO && age % 6 == 2) {
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.MANGROVE_ROOTS_PLACE, 0.8F, 0.6F + grown * 0.6F);
		}

		for (int i = 0; i < GEMS_AT.length; i++) {
			if (age == Math.round(Mth.lerp(GEMS_AT[i], RING_FROM, RING_TO))) {
				RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0F, CHORD[i]);
				RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, CHORD[i]);
			}
		}

		if (age == SEATED) {
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0F, CHORD[3]);
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, CHORD[0]);
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.2F);
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.7F, 1.1F);
		}
	}

	/** Sparks where the ring is growing, a burst when the way opens, and then fireflies and petals. */
	static void sparkle(Level level, BlockPos pos, BlockState state, WorldGateBlockEntity gate) {
		int age = (int) Math.min(gate.age(0.0F), OPEN_TICKS);
		RandomSource random = level.getRandom();
		Direction right = state.getValue(HorizontalDirectionalBlock.FACING).getCounterClockWise();
		int color = 0xFF000000 | gate.knot().world.rgb;

		if (age < RING_FROM) {
			gate.spark(level, right, new DustColorTransitionOptions(0xFFFFE9A0, color, 0.8F), random.nextDouble() * Math.TAU, 0.2 + random.nextDouble() * 0.4, -0.04);
		} else if (age < RING_TO) {
			// It leaves the ground on both sides, 26 degrees from the bottom, and meets at the top
			double way = Math.toRadians(Mth.lerp((float) (age - RING_FROM) / (RING_TO - RING_FROM), -9.0F, 180.0F));

			for (int side = -1; way > 0.4 && side <= 1; side += 2) {
				double angle = -Math.PI / 2 + side * way;
				gate.spark(level, right, ParticleTypes.END_ROD, angle, RING_RADIUS, 0.03);
				gate.spark(level, right, new DustColorTransitionOptions(0xFFFFE9A0, color, 1.2F), angle, RING_RADIUS + random.nextDouble() * 0.4, 0.0);
			}
		} else if (age == SEATED) {
			for (int i = 0; i < 70; i++) {
				gate.spark(level, right, i % 3 == 0 ? ParticleTypes.FIREWORK : ParticleTypes.END_ROD, Math.TAU * i / 70, 1.3, 0.12 + random.nextDouble() * 0.12);
			}
		} else if (age == OPEN_TICKS && random.nextInt(5) == 0) {
			gate.spark(level, right, ParticleTypes.FIREFLY, random.nextDouble() * Math.PI, 2.0 + random.nextDouble(), 0.0);
		}

		if (age > RING_FROM && random.nextInt(age < OPEN_TICKS ? 2 : 9) == 0) {
			gate.spark(level, right, ParticleTypes.CHERRY_LEAVES, Math.PI * (0.15 + random.nextDouble() * 0.7), 2.4 + random.nextDouble() * 0.4, 0.0);
		}
	}

	/** @param angle around the ring, counterclockwise from its right side */
	private void spark(Level level, Direction right, ParticleOptions particle, double angle, double radius, double speed) {
		RandomSource random = level.getRandom();
		double out = Math.cos(angle);
		double up = Math.sin(angle);
		double depth = (random.nextDouble() - 0.5) * 0.7;
		double y = this.getBlockPos().getY() + RING_Y + up * radius;

		if (y > this.getBlockPos().getY()) {
			level.addParticle(particle, this.getBlockPos().getX() + 0.5 + right.getStepX() * out * radius + right.getStepZ() * depth, y,
					this.getBlockPos().getZ() + 0.5 + right.getStepZ() * out * radius + right.getStepX() * depth, right.getStepX() * out * speed, up * speed, right.getStepZ() * out * speed);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putLong("opened_at", this.openedAt);
		output.storeNullable("owner", UUIDUtil.CODEC, this.owner);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.openedAt = input.getLongOr("opened_at", 0L);
		this.owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return this.saveCustomOnly(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
