package io.github.slydera.rex.client.smith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.client.backpack.ClientBackpack;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Shopkeeper.Gesture;
import io.github.slydera.rex.smith.Smith;
import io.github.slydera.rex.smith.WareRecipe;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;

/**
 * What a shopkeeper says, what the player can answer, and what the camera shows. The words are in the language file, as
 * {@code talk.rex.<shop>.<line>}. For more to talk about, add a part, and an answer that leads to it.
 */
abstract class ShopScript {
	/** Instead of the name of a part: the talk is over, with the recipes after it or without. */
	static final String RECIPES = "recipes";
	static final String LEAVE = "leave";

	record Line(String key, Gesture gesture, Shot shot) {
	}

	/** @param next the part that comes after it */
	record Answer(String key, String next) {
	}

	/** Lines, and then either answers or the next part. */
	record Part(List<Line> lines, List<Answer> answers, String next) {
	}

	protected static final List<Answer> VISIT = List.of(answer("show", RECIPES), answer("stories", "topics"), answer("bye", "bye"));
	/** How many there are of each kind. */
	private static final Map<String, Integer> GREETINGS = Map.of("greet.plain", 3, "greet.empty", 2, "greet.pinned", 3, "greet.complete", 2, "greet.owned", 3);
	/** After everything that they are made with. */
	private static final Map<Shop, ShopScript> ALL = Map.of(Shop.SMITH, new SmithScript(), Shop.GEAR, new TinkerScript());
	/** The greeting of the last visit, so that the next one is another. */
	private String lastGreeting = "";
	private final Shop shop;
	private final Map<String, Part> parts = new HashMap<>();

	protected ShopScript(Shop shop) {
		this.shop = shop;
	}

	static ShopScript of(Shop shop) {
		return ALL.get(shop);
	}

	Part part(String name) {
		return this.parts.get(name);
	}

	/** The keys of everything that can be said, for the test that looks for missing ones. */
	Set<String> texts() {
		Set<String> keys = new TreeSet<>(List.of("role", "skip", "leave", "forged", "forged_by", "forged_hint.before", "forged_hint.after"));

		for (Part part : this.parts.values()) {
			part.lines.forEach(line -> keys.add(line.key));
			part.answers.forEach(answer -> keys.add(answer.key));

			if (Stream.concat(part.answers.stream().map(Answer::next), part.answers.isEmpty() ? Stream.of(part.next) : Stream.empty())
					.anyMatch(next -> !this.parts.containsKey(next) && !next.equals(RECIPES) && !next.equals(LEAVE))) {
				throw new IllegalStateException("The talk leads nowhere after " + part.lines.getFirst().key);
			}
		}

		GREETINGS.forEach((key, count) -> keys.addAll(numbered(key, count)));
		return keys.stream().map(key -> "talk.rex." + this.shop.id + "." + key).collect(Collectors.toCollection(TreeSet::new));
	}

	/** How a visit begins, unless it is the first one. */
	Part greeting(LocalPlayer player, RandomSource random) {
		List<String> keys = this.greetings(player);
		keys.remove(this.lastGreeting);
		this.lastGreeting = keys.get(random.nextInt(keys.size()));
		Gesture gesture = this.lastGreeting.startsWith("greet.complete") || this.lastGreeting.startsWith("greet.empty") ? Gesture.LAUGH : Gesture.TALK;
		return new Part(List.of(line(this.lastGreeting, gesture, Shot.SHOULDER)), VISIT, "");
	}

	/** Those that fit how far the player is. */
	private List<String> greetings(LocalPlayer player) {
		SettingValues settings = RexSettings.shown();
		List<WareRecipe> all = WareRecipe.of(this.shop);
		List<WareRecipe> open = all.stream().filter(recipe -> !OwnedWares.has(player, recipe.ware())).toList();

		if (open.stream().anyMatch(recipe -> recipe.isComplete(settings, player.getInventory(), ClientBackpack::count))) {
			return greet("greet.complete");
		}

		List<String> keys = greet("greet.plain");

		if (open.size() < all.size()) {
			keys.addAll(greet("greet.owned"));
		} else if (open.stream().flatMap(recipe -> recipe.materials().stream()).allMatch(material -> material.owned(player.getInventory(), ClientBackpack::count) == 0)) {
			return greet("greet.empty");
		} else if (open.stream().anyMatch(Smith.state(player)::isPinned)) {
			keys.addAll(greet("greet.pinned"));
		}

		return keys;
	}

	private static List<String> greet(String key) {
		return numbered(key, GREETINGS.get(key));
	}

	private static List<String> numbered(String key, int count) {
		List<String> keys = new ArrayList<>();

		for (int i = 1; i <= count; i++) {
			keys.add(key + "." + i);
		}

		return keys;
	}

	protected final void ask(String name, List<Line> lines, Answer... answers) {
		this.ask(name, lines, Arrays.asList(answers));
	}

	protected final void ask(String name, List<Line> lines, List<Answer> answers) {
		this.parts.put(name, new Part(lines, answers, ""));
	}

	protected final void tell(String name, String next, Line... lines) {
		this.parts.put(name, new Part(Arrays.asList(lines), List.of(), next));
	}

	protected static Line line(String key, Gesture gesture, Shot shot) {
		return new Line(key, gesture, shot);
	}

	protected static Answer answer(String key, String next) {
		return new Answer("answer." + key, next);
	}
}
