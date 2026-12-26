package io.github.slydera.rex.client.ore;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.ShaderPacks;
import io.github.slydera.rex.ore.OreBlock;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The live effects around the ores: glow, rings, sparks, smoke, flames. They come from {@code ore_effects.json}, which
 * {@code art/ores/finish.py} collects from the models, and are drawn in every frame for the ores close to the player.
 */
public final class OreEffects extends SimplePreparableReloadListener<Map<String, List<OreEffect>>> {
	private static final Logger LOGGER = LoggerFactory.getLogger("rex");
	/** In blocks. From the first distance on they fade, and at the second they are gone. */
	private static final float FADE_FROM = 28.0F;
	private static final float FADE_TO = 40.0F;
	/** The closest and rarest ones win when there are more than this in view, and the last of them are faint. */
	private static final int MOST = 96;
	private static final int FAINT = 16;
	/** Up to here ores have all of their sparks, and further away fewer. */
	private static final float ALL_SPARKS = 10.0F;
	/** How far effects reach from the middle of the block. */
	private static final double REACH = 1.4;

	private static final OreFinder FINDER = new OreFinder();
	private static final Long2ObjectMap<OreView> VIEWS = new Long2ObjectOpenHashMap<>();
	private static final SubmitNodeStorage OVER_SHADERS = new SubmitNodeStorage();
	private static Map<String, List<OreEffect>> effects = Map.of();
	/** What {@link #drawOverShaders} has to draw in this frame. */
	private static CustomFeatureRenderer.@Nullable Submit forShaders;

	/** An ore to draw in this frame. {@code middle} is seen from the camera. */
	private record Shown(OreView view, Vector3f middle, float distance, float seen) {
		/** Lower is more important. The rarer an ore, the more effects it has. */
		float rank() {
			return this.distance / (4.0F + this.view.effects.size());
		}
	}

	private OreEffects() {
	}

	public static void init(Identifier model, Identifier listener) {
		OreModel.register(model);
		OreEffectType.init();
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(listener, new OreEffects());
		ClientTickEvents.END_CLIENT_TICK.register(OreEffects::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(OreEffects::draw);
	}

	public static void blockChanged(ClientLevel level, BlockPos pos, BlockState state) {
		FINDER.changed(level, pos, state);

		if (!(state.getBlock() instanceof OreBlock)) {
			VIEWS.remove(pos.asLong());
		}
	}

	private static void tick(Minecraft minecraft) {
		ClientLevel level = minecraft.level;
		Vec3 camera = minecraft.gameRenderer.mainCamera().position();
		FINDER.tick(level, BlockPos.containing(camera));

		if (level == null) {
			VIEWS.clear();
			return;
		}

		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		long now = level.getGameTime();

		for (LongSet section : FINDER.ores()) {
			for (LongIterator ores = section.iterator(); ores.hasNext(); ) {
				long key = ores.nextLong();
				pos.set(key);

				if (pos.distToCenterSqr(camera) < FADE_TO * FADE_TO && level.getBlockState(pos).getBlock() instanceof OreBlock ore) {
					List<OreEffect> list = effects.getOrDefault(ore.id, List.of());

					if (!list.isEmpty()) {
						VIEWS.computeIfAbsent(key, any -> new OreView(pos.immutable())).tick(level, camera, list, now);
					}
				}
			}
		}

		VIEWS.values().removeIf(view -> view.lastTick != now);
	}

	private static void draw(LevelRenderContext context) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;

		if (level == null || VIEWS.isEmpty() || !Option.ORE_EFFECTS.isOn()) {
			return;
		}

		float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		CameraRenderState camera = context.levelState().cameraRenderState;
		List<Shown> found = find(camera.pos, camera.cullFrustum, partialTick);

		if (found.isEmpty()) {
			return;
		}

		found.sort(Comparator.comparingDouble(Shown::rank));
		boolean tooMany = found.size() > MOST;
		float limit = tooMany ? found.get(MOST).rank() : Float.MAX_VALUE;
		float faint = tooMany ? Math.min(found.get(MOST - FAINT).rank(), limit * 0.999F) : 0.0F;
		// Those further away first, as the closer ones cover them
		List<Shown> shown = new ArrayList<>(found.subList(0, Math.min(found.size(), MOST)));
		shown.sort(Comparator.comparingDouble(ore -> -ore.distance));

		float sparks = switch (minecraft.options.particles().get()) {
			case ALL -> 1.0F;
			case DECREASED -> 0.5F;
			case MINIMAL -> 0.0F;
		};
		// The same time as in the shader, which starts over every 20 minutes
		double seconds = (level.getGameTime() % 24000L + partialTick) / 20.0;
		Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F).rotate(camera.orientation);
		Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F).rotate(camera.orientation);
		SubmitNodeCollector.CustomGeometryRenderer renderer = (pose, buffer) -> {
			OreEffectQuads quads = new OreEffectQuads(buffer, right, up, seconds);

			for (Shown ore : shown) {
				float fade = Math.clamp((FADE_TO - ore.distance) / (FADE_TO - FADE_FROM), 0.0F, 1.0F) * Math.clamp((limit - ore.rank()) / (limit - faint), 0.0F, 1.0F) * ore.seen;
				quads.add(ore.view, ore.middle, fade, sparks * Math.min(1.0F, ALL_SPARKS / ore.distance));
			}
		};

		if (ShaderPacks.inUse()) {
			forShaders = new CustomFeatureRenderer.Submit(context.poseStack().last().copy(), OreEffectType.TYPE, renderer);
			return;
		}

		// After the see-through blocks, together with Minecraft's own particles. submitCustomGeometry would draw it before
		// them, so that what glows inside of glass gets lost.
		if (context.submitNodeCollector().order(0) instanceof SubmitNodeCollection nodes) {
			nodes.afterTerrain.submit(new CustomFeatureRenderer.Submit(context.poseStack().last().copy(), OreEffectType.TYPE, renderer));
		} else {
			context.submitNodeCollector().submitCustomGeometry(context.poseStack(), OreEffectType.TYPE, renderer);
		}
	}

	/**
	 * With a shader pack, Iris draws the world with the pack's own shaders and leaves out everything that has another one,
	 * like our effects. So they go on top of the pack's finished picture. The depth of the world is still there, and
	 * hides them behind blocks, creatures and the player's hand as usual.
	 */
	public static void drawOverShaders(CameraRenderState camera, GpuBufferSlice fog) {
		CustomFeatureRenderer.Submit submit = forShaders;
		forShaders = null;

		if (submit == null) {
			return;
		}

		GameRenderer game = Minecraft.getInstance().gameRenderer;
		RenderTarget screen = game.mainRenderTarget();
		GpuBufferSlice fogBefore = RenderSystem.getShaderFog();
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		modelView.mul(camera.viewRotationMatrix);
		RenderSystem.setShaderFog(fog);
		OVER_SHADERS.order(0).afterTerrain.submit(submit);

		try (FeatureRenderDispatcher.PreparedFrame frame = game.featureRenderDispatcher().prepareFrame(OVER_SHADERS);
				RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Rex ore effects", screen.getColorTextureView(),
						Optional.empty(), screen.getDepthTextureView(), OptionalDouble.empty())) {
			FeatureRenderDispatcher.renderAllFeatures(pass, frame);
		} finally {
			RenderSystem.setShaderFog(fogBefore);
			modelView.popMatrix();
		}
	}

	private static List<Shown> find(Vec3 camera, Frustum frustum, float partialTick) {
		List<Shown> found = new ArrayList<>();

		for (OreView view : VIEWS.values()) {
			float seen = view.seen(partialTick);
			Vec3 middle = Vec3.atCenterOf(view.pos);
			float distance = (float) camera.distanceTo(middle);

			if (seen > 0.0F && distance < FADE_TO && frustum.isVisible(AABB.ofSize(middle, REACH * 2.0, REACH * 2.0, REACH * 2.0))) {
				found.add(new Shown(view, middle.subtract(camera).toVector3f(), distance, seen));
			}
		}

		return found;
	}

	@Override
	protected Map<String, List<OreEffect>> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<String, List<OreEffect>> loaded = new HashMap<>();
		Identifier file = Identifier.fromNamespaceAndPath("rex", "ore_effects.json");

		try (Reader reader = manager.openAsReader(file)) {
			for (Map.Entry<String, JsonElement> ore : GsonHelper.parse(reader).entrySet()) {
				List<OreEffect> list = new ArrayList<>();

				for (JsonElement effect : ore.getValue().getAsJsonArray()) {
					list.add(OreEffect.parse((JsonObject) effect));
				}

				loaded.put(ore.getKey(), List.copyOf(list));
			}
		} catch (Exception e) {
			LOGGER.error("Could not load {}, ores will have no effects", file, e);
		}

		return loaded;
	}

	@Override
	protected void apply(Map<String, List<OreEffect>> loaded, ResourceManager manager, ProfilerFiller profiler) {
		effects = Map.copyOf(loaded);
	}
}
