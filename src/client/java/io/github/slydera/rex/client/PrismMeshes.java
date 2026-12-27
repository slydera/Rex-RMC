package io.github.slydera.rex.client;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

/** Loads every {@code assets/rex/prism_meshes/*.json} on resource reload. */
public final class PrismMeshes extends SimplePreparableReloadListener<Map<String, PrismMesh>> {
	private static final Logger LOGGER = LoggerFactory.getLogger("rex");
	private static final FileToIdConverter FILES = FileToIdConverter.json("prism_meshes");
	private static final Set<String> REPORTED_MISSING = ConcurrentHashMap.newKeySet();
	private static volatile Map<String, PrismMesh> meshes = Map.of();

	/** For meshes that come in any number: whether there is one of that name. */
	public static boolean has(String name) {
		return meshes.containsKey(name);
	}

	/** Returns the mesh, or null (logged once per reload) when there is none of that name. */
	public static @Nullable PrismMesh get(String name) {
		PrismMesh mesh = meshes.get(name);

		if (mesh == null && REPORTED_MISSING.add(name)) {
			LOGGER.warn("Prism mesh '{}' is missing, nothing will be drawn for it", name);
		}

		return mesh;
	}

	@Override
	protected Map<String, PrismMesh> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<String, PrismMesh> loaded = new HashMap<>();

		FILES.listMatchingResources(manager).forEach((file, resource) -> {
			if (!file.getNamespace().equals(RexClient.NAMESPACE)) {
				return;
			}

			try (Reader reader = resource.openAsReader()) {
				loaded.put(FILES.fileToId(file).getPath(), PrismMesh.parse(GsonHelper.parse(reader)));
			} catch (Exception e) {
				LOGGER.error("Could not load prism mesh {}", file, e);
			}
		});

		return loaded;
	}

	@Override
	protected void apply(Map<String, PrismMesh> loaded, ResourceManager manager, ProfilerFiller profiler) {
		meshes = Map.copyOf(loaded);
		REPORTED_MISSING.clear();
	}
}
