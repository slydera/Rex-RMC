package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.BlacksmithEntity;
import io.github.slydera.rex.smith.SmithPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Everything about the blacksmith that a player sees. */
public final class SmithClient {
	private SmithClient() {
	}

	public static void init() {
		BlacksmithRenderer.init();
		SmithBlockRenderer.init();
		SmithTalk.init();
		SmithMenus.init();
		PinnedRecipe.init();
		BlacksmithEntity.onTalk((player, smith) -> SmithTalk.start(smith));
		ClientPlayNetworking.registerGlobalReceiver(SmithPayloads.Forged.TYPE, (payload, context) -> {
			Pickaxe pickaxe = Pickaxe.byId(payload.pickaxe());

			if (pickaxe != null) {
				SmithTalk.forged(pickaxe);
			}
		});
	}
}
