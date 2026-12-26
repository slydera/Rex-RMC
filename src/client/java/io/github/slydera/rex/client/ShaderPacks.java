package io.github.slydera.rex.client;

import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;

/** Whether the player uses a shader pack. Those need the mod Iris, which we work without too. */
public final class ShaderPacks {
	private static final boolean HAS_IRIS = FabricLoader.getInstance().isModLoaded("iris");

	private ShaderPacks() {
	}

	/** Can change at any time, as players switch shaders on and off with a key. */
	public static boolean inUse() {
		return HAS_IRIS && Iris.inUse();
	}

	/** Whether the world is being drawn for its shadows, before the real picture. */
	static boolean inShadows() {
		return HAS_IRIS && Iris.inShadows();
	}

	/** On its own, so that Java never looks for Iris when it isn't there. */
	private static final class Iris {
		static boolean inUse() {
			return IrisApi.getInstance().isShaderPackInUse();
		}

		static boolean inShadows() {
			return IrisApi.getInstance().isRenderingShadowPass();
		}
	}
}
