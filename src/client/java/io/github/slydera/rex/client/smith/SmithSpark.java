package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.RexMod;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A glowing splinter that flies off the iron in an arc, jumps on the floor and cools down. */
final class SmithSpark extends SingleQuadParticle {
	private static final Identifier SPRITE = RexMod.id("smith_spark");

	private final int cold;
	private float nearby = 1.0F;

	private SmithSpark(ClientLevel level, Vec3 at, Vec3 speed, TextureAtlasSprite sprite, ShopLook look) {
		super(level, at.x, at.y, at.z, sprite);
		this.setParticleSpeed(speed.x, speed.y, speed.z);
		this.cold = look.tone(0xFF7333);
		this.gravity = 0.9F;
		this.friction = 0.95F;
		this.quadSize = 0.03F + this.random.nextFloat() * 0.045F;
		this.lifetime = 9 + this.random.nextInt(12);
	}

	/** @param yaw where the smith looks. Most fly away from him and to the sides */
	static void burst(ClientLevel level, Vec3 at, float yaw, float strength, ShopLook look) {
		TextureAtlasSprite sprite = Minecraft.getInstance().getAtlasManager().get(new SpriteId(TextureAtlas.LOCATION_PARTICLES, SPRITE));
		RandomSource random = level.getRandom();
		int count = Math.round(16.0F * strength) + random.nextInt(4);

		for (int i = 0; i < count; i++) {
			float to = yaw + (random.nextFloat() - 0.5F) * 300.0F;
			double fast = (0.08 + random.nextFloat() * 0.2) * Mth.lerp(0.6F, 1.0F, strength);
			double up = (0.05 + random.nextFloat() * random.nextFloat() * 0.28) * Mth.lerp(0.6F, 1.0F, strength);
			Vec3 speed = Vec3.directionFromRotation(0.0F, to).scale(fast).add(0.0, up, 0.0);
			Minecraft.getInstance().particleEngine.add(new SmithSpark(level, at.add(speed.scale(0.5)), speed, sprite, look));
		}
	}

	@Override
	public void tick() {
		double fall = this.yd;
		super.tick();

		if (this.onGround && fall < -0.05) {
			this.yd = -fall * 0.35;
			this.onGround = false;
		}
	}

	/** The streak lies along the way it flies, as it looks from the camera. */
	@Override
	public void extract(QuadParticleRenderState output, Camera camera, float partialTick) {
		Quaternionf turn = new Quaternionf(camera.rotation());
		Vector3f way = turn.conjugate(new Quaternionf()).transform(new Vector3f((float) this.xd, (float) this.yd - 0.02F, (float) this.zd));
		turn.rotateZ((float) Mth.atan2(way.y, way.x));
		// One right in front of the camera would cover him
		float near = (float) camera.position().distanceTo(new Vec3(this.x, this.y, this.z));
		this.nearby = Mth.clamp((near - 0.6F) / 1.4F, 0.0F, 1.0F);
		this.extractRotatedQuad(output, camera, turn, partialTick);
	}

	@Override
	public float getQuadSize(float partialTick) {
		float old = (this.age + partialTick) / this.lifetime;
		// From white hot to a dull red, or the colour of the shop
		this.setColor(Mth.lerp(old, 1.0F, ARGB.red(this.cold) / 255.0F), Mth.lerp(old * old, 1.0F, ARGB.green(this.cold) / 255.0F), Mth.lerp(old, 1.0F, ARGB.blue(this.cold) / 255.0F));
		return this.quadSize * this.nearby * (1.0F - old * old * old);
	}

	@Override
	protected Layer getLayer() {
		return Layer.OPAQUE;
	}

	@Override
	public int getLightCoords(float partialTick) {
		return LightCoordsUtil.FULL_BRIGHT;
	}
}
