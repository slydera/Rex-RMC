package io.github.slydera.rex.smith;

import java.util.function.BiConsumer;

import io.github.slydera.rex.RexMod;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The blacksmith. He stays at his anvil, looks at whoever comes close, and nothing can harm or move him. {@link Smithy} puts him there. */
public class BlacksmithEntity extends Mob {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, RexMod.id("blacksmith"));
	public static final EntityType<BlacksmithEntity> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
			EntityType.Builder.of(BlacksmithEntity::new, MobCategory.MISC).sized(0.7F, 2.0F).eyeHeight(1.68F).clientTrackingRange(8).noSave().fireImmune().build(KEY));
	private static final float SEES = 9.0F;

	/** What the blacksmith is doing. Only a player's own game knows, as each player has their own talk. */
	public enum Gesture {
		/** Hammers at the anvil, or looks up if a player is close. As long as nobody talks to him. */
		WORK,
		LISTEN,
		TALK,
		/** Talks with both hands. */
		EXPLAIN,
		LAUGH,
		THINK,
		/** Points at the player. */
		POINT,
		/** Works on the player's pickaxe, harder than usual. */
		FORGE,
		/** Holds out what he has made, see {@link #show}. */
		GIVE
	}

	private Gesture gesture = Gesture.WORK;
	/** The {@link #tickCount} at which it started. */
	private int gestureStart;
	private ItemStack shown = ItemStack.EMPTY;

	/** In a player's own game: what happens when they click on one. */
	private static BiConsumer<Player, BlacksmithEntity> onTalk = (player, smith) -> {
	};

	public BlacksmithEntity(EntityType<? extends BlacksmithEntity> type, Level level) {
		super(type, level);
	}

	static void init() {
		FabricDefaultAttributeRegistry.register(TYPE, Mob.createMobAttributes());
	}

	/** Only for a player's own game. */
	public static void onTalk(BiConsumer<Player, BlacksmithEntity> action) {
		onTalk = action;
	}

	/** Only in a player's own game. */
	public void gesture(Gesture gesture) {
		if (this.gesture != gesture) {
			this.gesture = gesture;
			this.gestureStart = this.tickCount;
		}
	}

	public Gesture gesture() {
		return this.gesture;
	}

	/** For how many ticks he has been doing that. */
	public float gestureTicks(float partialTick) {
		return this.tickCount - this.gestureStart + partialTick;
	}

	/** Only in a player's own game: what lies in his hands with {@link Gesture#GIVE}, until something else does. */
	public void show(ItemStack stack) {
		this.shown = stack;
	}

	public ItemStack shown() {
		return this.shown;
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, SEES, 1.0F));
	}

	/** Only the head turns. The body stays at the anvil. */
	@Override
	protected BodyRotationControl createBodyControl() {
		return new BodyRotationControl(this) {
			@Override
			public void clientTick() {
				BlacksmithEntity.this.yBodyRot = BlacksmithEntity.this.getYRot();
			}
		};
	}

	/** Whatever the player holds, it is a talk. Minecraft would use up name tags first, and leads would do nothing. */
	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (!this.isAlive()) {
			return InteractionResult.PASS;
		}

		if (hand == InteractionHand.MAIN_HAND && this.level().isClientSide()) {
			onTalk.accept(player, this);
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, damage);
	}

	/** Nobody can make him float or vanish either. */
	@Override
	public boolean canBeAffected(MobEffectInstance effect) {
		return false;
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}

	/** He stands where {@link Smithy} puts him, whatever pushes or pulls: water, pistons, wind, a fishing rod. */
	@Override
	public void move(MoverType type, Vec3 delta) {
	}

	@Override
	public void travel(Vec3 input) {
	}

	@Override
	protected boolean canRide(Entity vehicle) {
		return false;
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity entity) {
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return true;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}
}
