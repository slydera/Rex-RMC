package io.github.slydera.rex;

import io.github.slydera.rex.cave.Caves;
import io.github.slydera.rex.gear.WornGear;
import io.github.slydera.rex.loom.Loom;
import io.github.slydera.rex.mine.Mines;
import io.github.slydera.rex.ore.OreRolls;
import io.github.slydera.rex.ore.Ores;
import io.github.slydera.rex.settings.AdminPanel;
import io.github.slydera.rex.settings.PlayerChoices;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.smith.Smith;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RexMod implements ModInitializer {
	public static final String MOD_ID = "rex";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		RexItems.init();
		Ores.init();
		Mines.init();
		Loom.init();
		OreRolls.init();
		Caves.init();
		Smith.init();
		WornGear.init();
		RexSettings.init();
		AdminPanel.init();
		PlayerChoices.init();
		PrismState.init();
		OwnedWares.init();
		WareBond.init();
		EquipPickaxe.init();
		TunnelMining.init();
		BlockMiner.init();
		AbilityManager.init();
		Chaotization.init();
		// After the abilities, so that it sends what they mined in the same tick
		Backpack.init();
		RexCommand.init();
	}
}
