package io.github.slydera.rex.client.smith;

import io.github.slydera.rex.smith.Shopkeeper;
import io.github.slydera.rex.smith.SmithPayloads;
import io.github.slydera.rex.smith.Ware;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Everything about the shops that a player sees. */
public final class SmithClient {
	private SmithClient() {
	}

	public static void init() {
		KeeperRenderer.init();
		SmithBlockRenderer.init();
		SmithTalk.init();
		SmithMenus.init();
		PinnedRecipe.init();
		Shopkeeper.onTalk((player, keeper) -> SmithTalk.start(keeper));
		ClientPlayNetworking.registerGlobalReceiver(SmithPayloads.Forged.TYPE, (payload, context) -> {
			Ware ware = Ware.byId(payload.ware());

			if (ware != null) {
				SmithTalk.forged(ware);
			}
		});
	}
}
