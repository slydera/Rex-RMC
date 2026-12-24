package io.github.slydera.rex.mine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import io.github.slydera.rex.RexMod;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * Lets saves follow new versions of the islands. Chunks are only ever made once, so when a blueprint has changed, the old
 * ones are moved to a backup folder next to them, before the server opens them.
 */
public final class MineSaves {
	private static final String MARKER = "rex_blueprint.txt";
	private static final List<String> CHUNK_FOLDERS = List.of("region", "entities", "poi");

	private MineSaves() {
	}

	static void updateAll(Path save) {
		for (MineWorld world : MineWorld.values()) {
			try {
				update(DimensionType.getStorageFolder(world.level, save), world.blueprint().id());
			} catch (IOException e) {
				RexMod.LOGGER.error("Could not renew the saved chunks of {}, the old island stays", world.id, e);
			}
		}
	}

	/**
	 * @param folder the saved dimension
	 * @return whether old chunks were moved away
	 */
	public static boolean update(Path folder, String blueprint) throws IOException {
		Path marker = folder.resolve(MARKER);

		if (Files.exists(marker) && Files.readString(marker).strip().equals(blueprint)) {
			return false;
		}

		List<Path> old = CHUNK_FOLDERS.stream().map(folder::resolve).filter(Files::isDirectory).toList();

		if (!old.isEmpty()) {
			Path backup = folder.resolveSibling(folder.getFileName() + "_backup");
			delete(backup);
			Files.createDirectories(backup);

			for (Path path : old) {
				Files.move(path, backup.resolve(path.getFileName()));
			}

			RexMod.LOGGER.info("The island in {} is new, the old one is now in {}", folder, backup);
		}

		Files.createDirectories(folder);
		Files.writeString(marker, blueprint);
		return !old.isEmpty();
	}

	private static void delete(Path folder) throws IOException {
		if (!Files.exists(folder)) {
			return;
		}

		try (Stream<Path> paths = Files.walk(folder)) {
			for (Path path : paths.sorted((a, b) -> b.compareTo(a)).toList()) {
				Files.delete(path);
			}
		}
	}
}
