package io.github.slydera.rex.client.ore;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.slydera.rex.ore.OreBlock;
import io.github.slydera.rex.ore.Ores;
import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteSet;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What floats around each ore, from {@code ore_effects.json}, which {@code art/ores/finish.py} collects from the models. */
public final class OreEffects extends SimplePreparableReloadListener<Map<String, List<OreEffect>>> {
	private static final Logger LOGGER = LoggerFactory.getLogger("rex");
	/** Ores in a wall have fewer sides to show particles on. With this many open ones they show them all. */
	private static final float ALL_SIDES = 3.0F;
	/** The game picks each block about this often, in ticks. Particles start spread over that time, not all at once. */
	private static final int INTERVAL = 50;
	/** Just outside of the block, so that the particle isn't half in it. */
	private static final double SURFACE = 0.55;

	private static Map<String, List<OreEffect>> effects = Map.of();
	private static @Nullable FabricSpriteSet sprites;

	private OreEffects() {
	}

	public static void init(Identifier model, Identifier listener) {
		OreModel.register(model);
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(listener, new OreEffects());
		ParticleProviderRegistry.getInstance().register(Ores.PARTICLE, set -> {
			sprites = set;
			// The type only brings the pictures into the game. The particles need to know their ore.
			return (options, level, x, y, z, xd, yd, zd, random) -> null;
		});
		OreBlock.setEffects(OreEffects::show);
	}

	private static void show(OreBlock block, Level level, BlockPos pos, RandomSource random) {
		Minecraft minecraft = Minecraft.getInstance();
		ParticleStatus status = minecraft.options.particles().get();
		List<OreEffect> shown = effects.getOrDefault(block.id, List.of());

		if (shown.isEmpty() || status == ParticleStatus.MINIMAL || !(level instanceof ClientLevel clientLevel)) {
			return;
		}

		List<Direction> open = new ArrayList<>();

		for (Direction direction : Direction.values()) {
			if (!level.getBlockState(pos.relative(direction)).isSolidRender()) {
				open.add(direction);
			}
		}

		float share = Math.min(1.0F, open.size() / ALL_SIDES) * (status == ParticleStatus.DECREASED ? 0.5F : 1.0F);

		for (OreEffect effect : shown) {
			TextureAtlasSprite sprite = sprite(effect.sprite());

			if (sprite == null || open.isEmpty() || effect.area() == OreEffect.Area.TOP && !open.contains(Direction.UP)) {
				continue;
			}

			float count = effect.count() * share;

			for (int i = Mth.floor(count) + (random.nextFloat() < Mth.frac(count) ? 1 : 0); i > 0; i--) {
				minecraft.particleEngine.add(create(clientLevel, effect, sprite, pos, open.get(random.nextInt(open.size())), random));
			}
		}
	}

	private static OreParticle create(ClientLevel level, OreEffect effect, TextureAtlasSprite sprite, BlockPos pos, Direction side, RandomSource random) {
		Vec3 middle = Vec3.atCenterOf(pos);
		Vec3 inside = middle.add(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5);
		Vec3 start = switch (effect.area()) {
			case CENTER -> middle;
			case INSIDE -> inside;
			case TOP -> inside.with(Direction.Axis.Y, pos.getY() + 1.02);
			case SURFACE -> inside.with(side.getAxis(), middle.get(side.getAxis()) + SURFACE * side.getAxisDirection().getStep());
		};
		Vec3 away = effect.area() == OreEffect.Area.TOP ? Direction.UP.getUnitVec3() : side.getUnitVec3();
		return new OreParticle(level, effect, sprite, middle, start, away, random.nextInt(INTERVAL));
	}

	private static @Nullable TextureAtlasSprite sprite(String name) {
		if (sprites != null) {
			for (TextureAtlasSprite sprite : sprites.getSprites()) {
				if (sprite.contents().name().getPath().equals("ore/" + name)) {
					return sprite;
				}
			}
		}

		return null;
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
			LOGGER.error("Could not load {}, ores will have no particles", file, e);
		}

		return loaded;
	}

	@Override
	protected void apply(Map<String, List<OreEffect>> loaded, ResourceManager manager, ProfilerFiller profiler) {
		effects = Map.copyOf(loaded);
	}
}
