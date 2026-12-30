package io.github.slydera.rex.client.smith;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Shopkeeper;
import io.github.slydera.rex.smith.Ware;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The talks with the shopkeepers: the camera, what they say and what the player answers. */
public final class SmithTalk {
	/** Minecraft's camera, which doesn't let others move it. */
	public interface Movable {
		void rex$move(Vec3 pos, float yaw, float pitch, boolean body);
	}

	private SmithTalk() {
	}

	static void init() {
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			if (scene() instanceof ForgeScreen forge) {
				forge.draw(context);
			}
		});
	}

	/** Starts the talk that fits: the long one for strangers, a short one for everybody else. The menu opens after it. */
	public static void start(Shopkeeper keeper) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;

		if (player != null && player.isAlive() && !player.isSpectator() && client.gui.screen() == null) {
			client.gui.setScreen(new TalkScreen(keeper, player));
		}
	}

	/** Shows how it is made, after the server has said that it is done. */
	static void forged(Ware ware) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;

		if (player != null && player.isAlive() && !isRunning()) {
			Shopkeeper keeper = ware.shop().nearest(player);

			if (keeper != null) {
				client.gui.setScreen(new ForgeScreen(keeper, player, ware));
			}
		}
	}

	/** Whether one is on, so that nothing else opens or shows on the screen. */
	public static boolean isRunning() {
		return scene() != null;
	}

	private static @Nullable SceneScreen scene() {
		Minecraft client = Minecraft.getInstance();
		// The game asks before it has a screen
		return client.gui != null && client.gui.screen() instanceof SceneScreen scene ? scene : null;
	}

	/** Called for every frame, after Minecraft has put its camera into the player's eyes or behind them. */
	public static void film(Camera camera, Movable movable, float partialTick) {
		SceneScreen scene = scene();

		if (scene != null && camera.entity() == scene.player) {
			SceneScreen.Pose pose = scene.film(new SceneScreen.Pose(camera.position(), camera.yRot(), camera.xRot(), camera.isDetached()), partialTick);
			movable.rex$move(pose.pos(), pose.yaw(), pose.pitch(), pose.body());
		}
	}

	/** The angle of view that it needs. */
	public static float fov(float natural, float partialTick) {
		SceneScreen scene = scene();
		return scene == null ? natural : scene.fov(natural, partialTick);
	}

	/**
	 * What is on the screen, for the tests.
	 *
	 * @param line     that the shopkeeper says, or empty while they work
	 * @param complete whether all of it is there
	 * @param answers  the middle of each answer that can be clicked, in the game's own pixels
	 */
	public record Moment(int ticks, String line, boolean complete, List<int[]> answers) {
	}

	/** Null without a scene. */
	public static @Nullable Moment moment() {
		return scene() instanceof SceneScreen scene ? scene.moment() : null;
	}

	/** Every text that a talk needs, by its key in the language file. */
	public static Set<String> texts() {
		return Arrays.stream(Shop.values()).flatMap(shop -> ShopScript.of(shop).texts().stream()).collect(Collectors.toCollection(TreeSet::new));
	}
}
