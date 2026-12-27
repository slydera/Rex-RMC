package io.github.slydera.rex.client.smith;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.smith.BlacksmithEntity;
import io.github.slydera.rex.smith.BlacksmithEntity.Gesture;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/** Draws the blacksmith. {@link SmithAct} decides what he does, {@link BlacksmithModel} bends him that way. */
final class BlacksmithRenderer extends MobRenderer<BlacksmithEntity, BlacksmithRenderState, BlacksmithModel> {
	private static final ModelLayerLocation SHAPE = new ModelLayerLocation(RexMod.id("blacksmith"), "main");
	private static final Identifier TEXTURE = RexMod.id("textures/entity/blacksmith.png");
	private static final Identifier GLOW = RexMod.id("textures/entity/blacksmith_glow.png");
	private static final Identifier HOT = RexMod.id("textures/entity/blacksmith_hot.png");
	/** From here on players see his name, as long as nobody talks to him. */
	private static final double NAME_DISTANCE = 8.0;
	private static final int NAME_COLOR = 0xF2D3A2;

	private BlacksmithRenderer(EntityRendererProvider.Context context) {
		super(context, new BlacksmithModel(context.bakeLayer(SHAPE)), 0.6F);
		this.addLayer(new Lights(this));
		this.addLayer(new Gift(this));
	}

	static void init() {
		ModelLayerRegistry.registerModelLayer(SHAPE, BlacksmithShape::create);
		EntityRenderers.register(BlacksmithEntity.TYPE, BlacksmithRenderer::new);
		SmithAct.init();
	}

	@Override
	public BlacksmithRenderState createRenderState() {
		return new BlacksmithRenderState();
	}

	@Override
	public Identifier getTextureLocation(BlacksmithRenderState state) {
		return TEXTURE;
	}

	@Override
	public void extractRenderState(BlacksmithEntity smith, BlacksmithRenderState state, float partialTick) {
		super.extractRenderState(smith, state, partialTick);
		// Mobs turn their whole body after a while. He stays at the anvil, and SmithAct turns his head and shoulders
		state.bodyRot = smith.getYRot(partialTick);
		state.hasRedOverlay = false;
		SmithAct.of(smith).show(state, partialTick);
		this.itemModelResolver.updateForLiving(state.gift, smith.shown(), ItemDisplayContext.FIXED, smith);
	}

	@Override
	protected void scale(BlacksmithRenderState state, PoseStack poseStack) {
		poseStack.scale(SmithAct.SCALE, SmithAct.SCALE, SmithAct.SCALE);
	}

	/** The hammer and the anvil are far outside of where he can be hit. */
	@Override
	protected AABB getBoundingBoxForCulling(BlacksmithEntity smith, float partialTick) {
		return super.getBoundingBoxForCulling(smith, partialTick).inflate(1.0);
	}

	@Override
	protected boolean shouldShowName(BlacksmithEntity smith, double distanceToCameraSq) {
		return smith.gesture() == Gesture.WORK && distanceToCameraSq < Mth.square(NAME_DISTANCE) && !Minecraft.getInstance().gui.hud.isHidden();
	}

	@Override
	protected Component getNameTag(BlacksmithEntity smith) {
		return smith.getDisplayName().copy().withColor(NAME_COLOR);
	}

	/** What shines by itself: the leaf of the World Tree and the rune, and the iron with the light of the blows. */
	private static final class Lights extends RenderLayer<BlacksmithRenderState, BlacksmithModel> {
		private Lights(BlacksmithRenderer renderer) {
			super(renderer);
		}

		@Override
		public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, BlacksmithRenderState state, float yRot, float xRot) {
			if (state.isInvisible) {
				return;
			}

			float pulse = 0.72F + 0.28F * Mth.sin(state.ageInTicks * 0.07F);
			this.submit(poseStack, collector, state, GLOW, ARGB.white(pulse));

			if (state.hasIron) {
				// White hot after a blow, a dull red when it has been lying there
				float heat = state.heat;
				this.submit(poseStack, collector, state, HOT, ARGB.colorFromFloat(0.55F + 0.45F * heat, 0.8F + 0.2F * heat, 0.22F + 0.78F * heat * heat, heat * heat * heat));
			}
		}

		private void submit(PoseStack poseStack, SubmitNodeCollector collector, BlacksmithRenderState state, Identifier texture, int color) {
			collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(texture), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color, null, state.outlineColor);
		}
	}

	/** What he holds out, just above his hands. */
	private static final class Gift extends RenderLayer<BlacksmithRenderState, BlacksmithModel> {
		private static final float SIZE = 0.85F;

		private Gift(BlacksmithRenderer renderer) {
			super(renderer);
		}

		@Override
		public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, BlacksmithRenderState state, float yRot, float xRot) {
			if (state.gift.isEmpty() || state.giving <= 0.02F) {
				return;
			}

			Vector3f at = BlacksmithModel.gift(state.hold);
			float size = SIZE * state.giving;
			poseStack.pushPose();
			poseStack.translate(at.x / 16.0F, (at.y - 4.2F + Mth.sin(state.ageInTicks * 0.09F) * 0.5F) / 16.0F, at.z / 16.0F);
			// Models are upside down
			poseStack.rotateDegrees(Axis.XP, 180.0F);
			poseStack.rotateDegrees(Axis.YP, Mth.sin(state.ageInTicks * 0.05F) * 12.0F);
			// Pickaxes stand on their handles at an angle. Here it lies across both hands
			poseStack.rotateDegrees(Axis.ZP, 38.0F);
			poseStack.scale(size, size, size);
			state.gift.submit(poseStack, collector, LightCoordsUtil.withBlock(lightCoords, 15), OverlayTexture.NO_OVERLAY, state.outlineColor);
			poseStack.popPose();
		}
	}
}
