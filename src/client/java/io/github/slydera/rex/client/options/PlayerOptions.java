package io.github.slydera.rex.client.options;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.slydera.rex.RexMod;
import io.github.slydera.rex.settings.PlayerChoices;
import io.github.slydera.rex.settings.Setting;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Keeps what this player has chosen in {@code config/rex.json}, so that it holds in every world and on every server. Servers
 * remember their part of it as well, and are told all of it when the player joins.
 */
public final class PlayerOptions {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("rex.json");
	/** Only what the player has clicked, also if they have set it back since: another world may still have it the other way. */
	private static final Map<Option, Boolean> CHOSEN = new EnumMap<>(Option.class);

	private PlayerOptions() {
	}

	public static void init() {
		load();
		OptionsKey.init();
		ClientPlayNetworking.registerGlobalReceiver(PlayerChoices.Open.TYPE, (payload, context) -> context.client().gui.setScreen(new OptionsScreen()));
		// Not when joining, as the server says a moment later what it can receive
		ServerboundPlayChannelEvents.REGISTER.register((listener, sender, client, channels) -> {
			if (channels.contains(PlayerChoices.Choose.TYPE.id())) {
				client.execute(() -> tell(CHOSEN));
			}
		});
	}

	public static void choose(Collection<Option> options, boolean on) {
		Map<Option, Boolean> choices = new EnumMap<>(Option.class);
		options.stream().filter(Option::hasSwitch).forEach(option -> choices.put(option, on));
		choose(choices);
	}

	private static void choose(Map<Option, Boolean> choices) {
		choices.forEach(Option::show);
		CHOSEN.putAll(choices);
		save();
		tell(choices);
	}

	/** Everything as it is at first. */
	public static void reset() {
		Map<Option, Boolean> choices = new EnumMap<>(Option.class);

		for (Option option : Option.values()) {
			if (option.hasSwitch()) {
				choices.put(option, option.normal);
			}

			option.keys().forEach(key -> key.setKey(key.getDefaultKey()));
		}

		choose(choices);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	/** After an operator has changed their own settings in the admin panel, those hold and not what was chosen here before. */
	public static void forget(Predicate<Setting> which) {
		if (CHOSEN.keySet().removeIf(option -> option.setting != null && which.test(option.setting))) {
			save();
		}
	}

	private static void tell(Map<Option, Boolean> choices) {
		Map<String, Boolean> settings = new HashMap<>();
		choices.forEach((option, on) -> {
			if (option.setting != null) {
				settings.put(option.setting.id, on);
			}
		});

		if (!settings.isEmpty() && ClientPlayNetworking.canSend(PlayerChoices.Choose.TYPE)) {
			ClientPlayNetworking.send(new PlayerChoices.Choose(settings));
		}
	}

	private static void load() {
		try {
			JsonObject json = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();

			for (Option option : Option.values()) {
				JsonElement on = json.get(option.id);

				if (on != null) {
					CHOSEN.put(option, on.getAsBoolean());

					if (option.setting == null) {
						option.show(on.getAsBoolean());
					}
				}
			}
		} catch (NoSuchFileException e) {
			// Nothing chosen yet
		} catch (IOException | JsonParseException | IllegalStateException | UnsupportedOperationException e) {
			RexMod.LOGGER.warn("Could not read {}, so settings start as normal", FILE, e);
		}
	}

	private static void save() {
		JsonObject json = new JsonObject();
		CHOSEN.forEach((option, on) -> json.addProperty(option.id, on));

		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new GsonBuilder().setPrettyPrinting().create().toJson(json));
		} catch (IOException e) {
			RexMod.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
