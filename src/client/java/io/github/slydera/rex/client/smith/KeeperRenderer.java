package io.github.slydera.rex.client.smith;

import java.util.function.Function;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.BlacksmithEntity;
import io.github.slydera.rex.smith.Shopkeeper;
import io.github.slydera.rex.smith.Shopkeeper.Gesture;
import io.github.slydera.rex.smith.TinkerEntity;
import io.github.slydera.rex.smith.Ware;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

/** Draws the shopkeepers. {@link SmithAct} decides what they do, {@link KeeperModel} bends them that way. */
final class KeeperRenderer extends MobRenderer<Shopkeeper, KeeperRenderState, KeeperModel> {
	/** From here on players see the name, as long as nobody talks to them. */
	private static final double NAME_DISTANCE = 8.0;

	private final Identifier texture;
	private final Identifier glow;
	private final Identifier hot;
	private final int nameColor;

	/** @param name of the textures and the shape */
	private KeeperRenderer(EntityRendererProvider.Context context, String name, KeeperModel model, int nameColor) {
		super(context, model, 0.6F);
		this.texture = RexMod.id("textures/entity/" + name + ".png");
		this.glow = RexMod.id("textures/entity/" + name + "_glow.png");
		this.hot = RexMod.id("textures/entity/" + name + "_hot.png");
		this.nameColor = nameColor;
		this.addLayer(new Lights(this));
		this.addLayer(new Gift(this));
	}

	static void init() {
		register("blacksmith", BlacksmithEntity.TYPE, BlacksmithShape::create, BlacksmithModel::new, 0xF2D3A2);
		register("tinker", TinkerEntity.TYPE, TinkerShape::create, TinkerModel::new, 0xA9EDE4);
		SmithAct.init();
	}

	private static void register(String name, EntityType<? extends Shopkeeper> type, ModelLayerRegistry.TexturedLayerDefinitionProvider shape, Function<ModelPart, KeeperModel> model, int nameColor) {
		ModelLayerLocation layer = new ModelLayerLocation(RexMod.id(name), "main");
		ModelLayerRegistry.registerModelLayer(layer, shape);
		EntityRenderers.register(type, context -> new KeeperRenderer(context, name, model.apply(context.bakeLayer(layer)), nameColor));
	}

	@Override
	public KeeperRenderState createRenderState() {
		return new KeeperRenderState();
	}

	@Override
	public Identifier getTextureLocation(KeeperRenderState state) {
		return this.texture;
	}

	@Override
	public void extractRenderState(Shopkeeper smith, KeeperRenderState state, float partialTick) {
		super.extractRenderState(smith, state, partialTick);
		// Mobs turn their whole body after a while. They stay at the workbench, and SmithAct turns the head and shoulders
		state.bodyRot = smith.getYRot(partialTick);
		state.hasRedOverlay = false;
		SmithAct.of(smith).show(state, partialTick);
		state.giftLies = Ware.of(smith.shown()) instanceof Pickaxe;
		this.itemModelResolver.updateForLiving(state.gift, smith.shown(), ItemDisplayContext.FIXED, smith);
	}

	@Override
	protected void scale(KeeperRenderState state, PoseStack poseStack) {
		poseStack.scale(SmithAct.SCALE, SmithAct.SCALE, SmithAct.SCALE);
	}

	/** The hammer and the anvil are far outside of where they can be hit. */
	@Override
	protected AABB getBoundingBoxForCulling(Shopkeeper smith, float partialTick) {
		return super.getBoundingBoxForCulling(smith, partialTick).inflate(1.0);
	}

	@Override
	protected boolean shouldShowName(Shopkeeper smith, double distanceToCameraSq) {
		return smith.gesture() == Gesture.WORK && distanceToCameraSq < Mth.square(NAME_DISTANCE) && !Minecraft.getInstance().gui.hud.isHidden();
	}

	@Override
	protected Component getNameTag(Shopkeeper smith) {
		return smith.getDisplayName().copy().withColor(this.nameColor);
	}

	/** What shines by itself: a badge and the marks on the tools, and what they work on with the light of the blows. */
	private static final class Lights extends RenderLayer<KeeperRenderState, KeeperModel> {
		private final KeeperRenderer renderer;

		private Lights(KeeperRenderer renderer) {
			super(renderer);
			this.renderer = renderer;
		}

		@Override
		public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, KeeperRenderState state, float yRot, float xRot) {
			if (state.isInvisible) {
				return;
			}

			float pulse = 0.72F + 0.28F * Mth.sin(state.ageInTicks * 0.07F);
			this.submit(poseStack, collector, state, this.renderer.glow, ARGB.white(pulse));

			if (state.hasIron) {
				this.submit(poseStack, collector, state, this.renderer.hot, this.getParentModel().light(state.heat));
			}
		}

		private void submit(PoseStack poseStack, SubmitNodeCollector collector, KeeperRenderState state, Identifier texture, int color) {
			collector.order(1).submitModel(this.getParentModel(), state, poseStack, RenderTypes.eyes(texture), LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color, null, state.outlineColor);
		}
	}

	/** What they hold out, just above their hands. */
	private static final class Gift extends RenderLayer<KeeperRenderState, KeeperModel> {
		private static final float SIZE = 0.85F;

		private Gift(KeeperRenderer renderer) {
			super(renderer);
		}

		@Override
		public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, KeeperRenderState state, float yRot, float xRot) {
			if (state.gift.isEmpty() || state.giving <= 0.02F) {
				return;
			}

			Vector3f at = KeeperModel.gift(state.hold);
			float size = SIZE * state.giving;
			poseStack.pushPose();
			poseStack.translate(at.x / 16.0F, (at.y - 4.2F + Mth.sin(state.ageInTicks * 0.09F) * 0.5F) / 16.0F, at.z / 16.0F);
			// Models are upside down
			poseStack.rotateDegrees(Axis.XP, 180.0F);
			poseStack.rotateDegrees(Axis.YP, Mth.sin(state.ageInTicks * 0.05F) * 12.0F);

			if (state.giftLies) {
				// Pickaxes stand on their handles at an angle. Here it lies across both hands
				poseStack.rotateDegrees(Axis.ZP, 38.0F);
			}

			poseStack.scale(size, size, size);
			state.gift.submit(poseStack, collector, LightCoordsUtil.withBlock(lightCoords, 15), OverlayTexture.NO_OVERLAY, state.outlineColor);
			poseStack.popPose();
		}
	}
}
