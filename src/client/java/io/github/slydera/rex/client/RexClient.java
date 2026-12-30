package io.github.slydera.rex.client;

import io.github.slydera.rex.client.backpack.BackpackClient;
import io.github.slydera.rex.client.gear.GearClient;
import io.github.slydera.rex.client.index.OreIndexKey;
import io.github.slydera.rex.client.loom.LoomClient;
import io.github.slydera.rex.client.mine.MineClient;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.client.ore.OreEffects;
import io.github.slydera.rex.client.panel.PanelClient;
import io.github.slydera.rex.client.pickaxes.PickaxesKey;
import io.github.slydera.rex.client.smith.SmithClient;
import io.github.slydera.rex.client.ui.ModelView;
import io.github.slydera.rex.client.ui.Popup;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

public class RexClient implements ClientModInitializer {
	public static final String NAMESPACE = "rex";

	@Override
	public void onInitializeClient() {
		SpecialModelRenderers.ID_MAPPER.put(id("prism_mesh"), PrismMeshRenderer.Unbaked.MAP_CODEC);
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(id("prism_meshes"), new PrismMeshes());
		OreEffects.init(id("ore"), id("ore_effects"));
		ChaotizeKey.init();
		ChargeCircle.init();
		BlockName.init();
		HandsFree.init();
		Popup.init();
		ModelView.init();
		BackpackClient.init();
		MineClient.init();
		LoomClient.init();
		PanelClient.init();
		PlayerOptions.init();
		PickaxesKey.init();
		OreIndexKey.init();
		SmithClient.init();
		GearClient.init();
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(NAMESPACE, path);
	}
}
