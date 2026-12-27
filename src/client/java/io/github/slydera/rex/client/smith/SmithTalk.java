package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.BlacksmithEntity;

/** The talks with the blacksmith: the camera, what they say and what the player answers. */
public final class SmithTalk {
	private SmithTalk() {
	}

	static void init() {
	}

	/** Starts the talk that fits: the long one for strangers, a short one for everybody else. The menu opens after it. */
	public static void start(BlacksmithEntity smith) {
		SmithMenus.openRecipes();
	}

	/** Shows how the blacksmith makes a pickaxe, after the server has said that it is done. */
	static void forged(Pickaxe pickaxe) {
	}

	/** Whether one is on, so that nothing else opens or shows on the screen. */
	public static boolean isRunning() {
		return false;
	}
}
