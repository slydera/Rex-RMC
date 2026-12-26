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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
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
	/** How long the roots climb, and how long it takes until the way is open. */
	public static final int GROW_TICKS = 50;
	public static final int OPEN_TICKS = 70;
	/** From the middle of the gate to where players come back, so that they don't step into it again. */
	private static final double STEP_BACK = 1.6;
	private static final double HALF_WIDTH = 1.0;
	private static final double HALF_DEPTH = 0.2;
	private static final double HEIGHT = 2.4;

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

	/** The roots creak louder and higher while they climb, and then the way opens with a chime. */
	private void playGrowth(ServerLevel level, int age) {
		Vec3 pos = Vec3.atCenterOf(this.getBlockPos());

		if (age == 1) {
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.8F, 0.6F);
		}

		if (age < GROW_TICKS && age % 6 == 2) {
			float grown = (float) age / GROW_TICKS;
			RexSounds.playAt(level, pos.add(0.0, grown * 2.5, 0.0), Settings.SOUND_GATES, SoundEvents.MANGROVE_ROOTS_PLACE, 1.0F, 0.6F + grown * 0.7F);
		}

		if (age == GROW_TICKS) {
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.2F);
			RexSounds.playAt(level, pos, Settings.SOUND_GATES, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.8F);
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
