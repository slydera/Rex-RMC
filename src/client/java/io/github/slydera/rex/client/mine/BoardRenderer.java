package io.github.slydera.rex.client.mine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.slydera.rex.client.PrismMesh;
import io.github.slydera.rex.client.PrismMeshRenderer;
import io.github.slydera.rex.client.PrismMeshes;
import io.github.slydera.rex.mine.MineBlocks;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.mine.TeleportBoard;
import io.github.slydera.rex.mine.TeleportBoardBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Draws the Teleportation Board: its frame from art/teleport_board/build.py, and on the screen a button with the rock and the name of each layer. */
final class BoardRenderer implements BlockEntityRenderer<TeleportBoardBlockEntity, BoardRenderer.State> {
	private static final int VIEW_DISTANCE = 192;
	/** In blocks. Text and blocks fade from the first distance on, and at the second they are gone. */
	private static final float FADE_FROM = 36.0F;
	private static final float FADE_TO = 48.0F;
	private static final float FLASH_MILLIS = 450.0F;
	/** Degrees per second, for the block of the button that the player looks at. */
	private static final float TURNING = 45.0F;

	private static final String LEAVES = "teleport_board_leaves_";
	/** In degrees to each side. */
	private static final float SWAY = 2.2F;

	private static final int GREEN = 0x79E065;
	private static final int BRIGHT = 0xD6FFC2;
	private static final int SCREEN = 0xFF09100B;
	private static final int TILE_TOP = 0xFF1A2B1C;
	private static final int TILE_BOTTOM = 0xFF0D170F;
	private static final float TITLE_SIZE = 0.33F;
	private static final float BACK_SIZE = 0.215F;
	private static final float NAME_SIZE = 0.2F;
	private static final float BLOCK_SIZE = 0.455F;
	/** The names are a bit below the middle, so that the top of the block stays free. */
	private static final float NAME_DOWN = 0.07F;
	private static final int SPARKS = 9;

	/** How a button moves. All of it is smooth, however many pictures the game draws in a second. */
	private static final class Motion {
		/** From 0 to 1 while the player looks at it. */
		private float hovered;
		private float turn;

		void step(boolean looks, float seconds) {
			this.hovered = Mth.lerp(1.0F - (float) Math.exp(-seconds * (looks ? 14.0F : 8.0F)), this.hovered, looks ? 1.0F : 0.0F);

			if (looks) {
				this.turn = (this.turn + TURNING * this.hovered * seconds) % 90.0F;
			} else {
				// On to the next side, as they all look alike
				float rest = this.turn < 20.0F ? 0.0F : 90.0F;
				this.turn = Mth.lerp(1.0F - (float) Math.exp(-seconds * 6.0F), this.turn, rest) % 90.0F;
			}
		}
	}

	private static final class Motions {
		private final List<Motion> buttons = new ArrayList<>();
		private long lastFrame = Util.getMillis();
	}

	/** @param flash from 1 to 0 after it was pressed */
	private record Look(TeleportBoard.Button button, float hovered, float turn, float flash) {
	}

	static final class State extends BlockEntityRenderState {
		private MineWorld world = MineWorld.NATURA;
		private float yaw;
		/** From the board to the camera, in the board's own directions. */
		private Vec3 camera = Vec3.ZERO;
		private boolean canGoBack;
		private List<Look> looks = List.of();
	}

	private final Map<TeleportBoardBlockEntity, Motions> motions = new WeakHashMap<>();
	private final Map<BlockState, List<BakedQuad>> blocks = new HashMap<>();

	static void init() {
		// Made anew whenever the resources are, so the blocks it keeps are never out of date
		BlockEntityRenderers.register(MineBlocks.TELEPORT_BOARD_ENTITY, context -> new BoardRenderer());
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TeleportBoardBlockEntity board, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(board, state, partialTicks, camera, breakProgress);
		MineWorld world = MineWorld.of(board.getLevel());
		state.world = world == null ? MineWorld.NATURA : world;
		state.yaw = board.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
		state.camera = TeleportBoard.toBoard(board.getBlockPos(), board.getBlockState(), camera);
		state.canGoBack = MineHud.canGoBack();

		BoardButtons.Target target = BoardButtons.target(Minecraft.getInstance(), partialTicks);
		Motions motions = this.motions.computeIfAbsent(board, any -> new Motions());
		long now = Util.getMillis();
		float seconds = Math.min(now - motions.lastFrame, 250L) / 1000.0F;
		motions.lastFrame = now;
		List<Look> looks = new ArrayList<>();

		for (TeleportBoard.Button button : TeleportBoard.buttons(state.world.layers())) {
			if (looks.size() == motions.buttons.size()) {
				motions.buttons.add(new Motion());
			}

			Motion motion = motions.buttons.get(looks.size());
			motion.step(target != null && target.board().equals(board.getBlockPos()) && target.button().equals(button), seconds);
			float flash = Math.max(0.0F, 1.0F - BoardButtons.sincePress(board.getBlockPos(), button.target()) / FLASH_MILLIS);
			looks.add(new Look(button, motion.hovered, motion.turn, flash * flash));
		}

		state.looks = looks;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float seconds = Util.getMillis() % 86_400_000L / 1000.0F;
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.0F, 0.5F);
		poseStack.rotateDegrees(Axis.YP, -state.yaw);
		PrismMeshRenderer.submit("teleport_board", 0xFFFFFF, 1.0F, poseStack, collector, state.lightCoords);
		int pulse = Math.round(255.0F * (0.88F + 0.12F * Mth.sin(seconds * 1.3F)));
		PrismMeshRenderer.submit("teleport_board_glow", ARGB.color(pulse, pulse, pulse) & 0xFFFFFF, 1.0F, poseStack, collector, LightCoordsUtil.FULL_BRIGHT);
		PrismMeshRenderer.submit("teleport_board_bloom", ARGB.color(pulse, pulse, pulse) & 0xFFFFFF, 1.0F, poseStack, collector, LightCoordsUtil.FULL_BRIGHT);
		leaves(seconds, poseStack, collector, state.lightCoords);

		if (state.camera.z > TeleportBoard.SCREEN_FRONT) {
			this.submitScreen(state, seconds, poseStack, collector, camera);
		}

		poseStack.popPose();
	}

	/** They sway in the wind, each group around the point where it grows. */
	private static void leaves(float seconds, PoseStack poseStack, SubmitNodeCollector collector, int light) {
		for (int i = 0; PrismMeshes.has(LEAVES + i); i++) {
			PrismMesh.Part[] parts = PrismMeshes.get(LEAVES + i).parts(PrismMesh.Layer.SOLID);

			if (parts.length == 0) {
				continue;
			}

			Vector3f pivot = parts[0].pivot();
			// Now and then a gust, which runs over the board
			float wind = 0.6F + 0.4F * Mth.sin(seconds * 0.37F - pivot.x * 0.3F);
			poseStack.pushPose();
			poseStack.translate(pivot.x, pivot.y, pivot.z);
			poseStack.rotateDegrees(Axis.ZP, wind * SWAY * Mth.sin(seconds * 1.5F + i * 1.9F));
			poseStack.rotateDegrees(Axis.XP, wind * SWAY * 0.7F * Mth.sin(seconds * 1.1F + i * 2.7F));
			poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
			PrismMeshRenderer.submit(LEAVES + i, 0xFFFFFF, 1.0F, poseStack, collector, light);
			poseStack.popPose();
		}
	}

	private void submitScreen(State state, float seconds, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Vec3 middle = new Vec3(0.0, (TeleportBoard.SCREEN_BOTTOM + TeleportBoard.SCREEN_TOP) / 2.0, TeleportBoard.SCREEN_FRONT);
		float distance = (float) state.camera.distanceTo(middle);
		float pixel = 2.0F * distance / (Math.abs(camera.projectionMatrix.m11()) * Minecraft.getInstance().getWindow().getHeight());
		float seen = Math.clamp((FADE_TO - distance) / (FADE_TO - FADE_FROM), 0.0F, 1.0F);
		BoardCanvas canvas = new BoardCanvas(poseStack, pixel);
		poseStack.pushPose();
		poseStack.translate(0.0F, 0.0F, (float) TeleportBoard.SCREEN_FRONT + 0.004F);

		if (!PrismMeshes.has("teleport_board")) {
			canvas.fill(BoardCanvas.Pass.SOLID, new BoardCanvas.Box(-3.0F, (float) TeleportBoard.SCREEN_BOTTOM, 3.0F, (float) TeleportBoard.SCREEN_TOP, 0.0F), SCREEN, SCREEN);
		}

		if (seen > 0.0F) {
			poseStack.pushPose();
			poseStack.translate(0.0F, 0.0F, 0.02F);
			canvas.text(Component.translatable("gui.rex.board.title").getString(), 0.0F, (float) TeleportBoard.TITLE_Y, TITLE_SIZE, 5.0F, true, ARGB.color(seen, 0xFFFFFF));
			poseStack.popPose();
		}

		for (Look look : state.looks) {
			this.button(state, look, seen, canvas, poseStack);
		}

		if (seen > 0.0F) {
			sparks(canvas, poseStack, seconds, seen);
		}

		poseStack.popPose();
		canvas.submit(collector);
	}

	private void button(State state, Look look, float seen, BoardCanvas canvas, PoseStack poseStack) {
		TeleportBoard.Button button = look.button;
		boolean back = button.target() == TeleportBoard.BACK;
		boolean works = !back || state.canGoBack;
		float hovered = works ? look.hovered : look.hovered * 0.35F;
		int accent = back ? GREEN : state.world.layerColor(button.target());
		float width = (float) (button.x1() - button.x0()) / 2.0F;
		float height = (float) (button.y1() - button.y0()) / 2.0F;
		poseStack.pushPose();
		poseStack.translate((float) (button.x0() + button.x1()) / 2.0F, (float) (button.y0() + button.y1()) / 2.0F, 0.006F + hovered * 0.05F);
		// It gives way when it is pressed
		float size = 1.0F + hovered * (back ? 0.006F : 0.035F) - look.flash * 0.04F;
		poseStack.scale(size, size, 1.0F);

		BoardCanvas.Box box = new BoardCanvas.Box(-width, -height, width, height, 0.07F);
		float light = Math.min(1.0F, hovered * 0.3F + look.flash * 0.6F);
		canvas.fill(BoardCanvas.Pass.SOLID, box, ARGB.srgbLerp(light, TILE_TOP, ARGB.opaque(accent)), ARGB.srgbLerp(light * 0.45F, TILE_BOTTOM, ARGB.opaque(accent)));

		poseStack.translate(0.0F, 0.0F, 0.003F);
		int line = ARGB.srgbLerp(works ? 0.0F : 0.55F, ARGB.opaque(GREEN), TILE_TOP);
		line = ARGB.srgbLerp(hovered, line, ARGB.srgbLerp(0.25F, ARGB.opaque(accent), 0xFFFFFFFF));
		line = ARGB.srgbLerp(look.flash, line, 0xFFFFFFFF);
		canvas.halo(box, 0.09F + 0.05F * hovered, ARGB.color((works ? 0.3F : 0.1F) + 0.35F * hovered + 0.3F * look.flash, line));

		if (!back && seen > 0.0F) {
			canvas.glow(0.0F, 0.0F, width * 1.0F, height * 1.0F, ARGB.color(0.7F * seen, accent));
		}

		poseStack.translate(0.0F, 0.0F, 0.003F);
		canvas.border(box, 0.02F + 0.01F * hovered, line);

		if (seen > 0.0F) {
			if (back) {
				poseStack.translate(0.0F, 0.0F, 0.01F);
				int white = ARGB.srgbLerp(works ? 0.0F : 0.55F, 0xFFFFFFFF, TILE_TOP);
				canvas.text(Component.translatable("gui.rex.board.back").getString(), 0.0F, 0.0F, BACK_SIZE, width * 1.9F, false, ARGB.color(seen, white));
			} else {
				this.layer(state.world, look, hovered, width, seen, canvas, poseStack);
			}
		}

		poseStack.popPose();
	}

	private void layer(MineWorld world, Look look, float hovered, float width, float seen, BoardCanvas canvas, PoseStack poseStack) {
		int layer = look.button.target();
		poseStack.pushPose();
		poseStack.translate(0.0F, 0.0F, 0.045F);
		canvas.block(this.quads(world.blueprint().layerRock(layer)), BLOCK_SIZE * (1.0F + 0.12F * hovered), look.turn, seen, world.layerColor(layer));
		poseStack.popPose();

		poseStack.translate(0.0F, 0.0F, 0.09F);
		String[] lines = Component.translatable("gui.rex.board.button", world.layerName(layer)).getString().split("\n");

		for (int i = 0; i < lines.length; i++) {
			float y = ((lines.length - 1) / 2.0F - i) * NAME_SIZE * 0.92F - NAME_DOWN;
			canvas.text(lines[i], 0.0F, y, NAME_SIZE, width * 1.76F, false, ARGB.color(seen, 0xFFFFFF));
		}
	}

	private List<BakedQuad> quads(BlockState block) {
		return this.blocks.computeIfAbsent(block, any -> {
			List<BlockStateModelPart> parts = new ArrayList<>();
			Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(block).collectParts(RandomSource.create(42L), parts);
			List<BakedQuad> quads = new ArrayList<>();

			for (BlockStateModelPart part : parts) {
				quads.addAll(part.getQuads(null));

				for (Direction side : Direction.values()) {
					quads.addAll(part.getQuads(side));
				}
			}

			return List.copyOf(quads);
		});
	}

	/** Small lights that rise slowly in front of the screen. */
	private static void sparks(BoardCanvas canvas, PoseStack poseStack, float seconds, float seen) {
		for (int i = 0; i < SPARKS; i++) {
			float life = (seconds * (0.05F + 0.02F * (i % 3)) + i * 0.618F) % 1.0F;
			float x = -2.9F + 5.8F * (i * 0.382F % 1.0F) + 0.12F * Mth.sin(seconds * 0.7F + i * 2.0F);
			float y = (float) Mth.lerp(life, TeleportBoard.SCREEN_BOTTOM - 0.1, TeleportBoard.SCREEN_TOP + 0.1);
			float light = Mth.sin(life * Mth.PI) * (0.55F + 0.25F * Mth.sin(seconds * 2.1F + i));
			poseStack.pushPose();
			poseStack.translate(0.0F, 0.0F, 0.22F + 0.05F * (i % 4));
			canvas.spark(x, y, 0.045F, ARGB.color(light * 0.3F * seen, GREEN));
			canvas.spark(x, y, 0.02F, ARGB.color(light * seen, BRIGHT));
			poseStack.popPose();
		}
	}

	/** It is much larger than its block, and shows the way from afar. */
	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return VIEW_DISTANCE;
	}
}
