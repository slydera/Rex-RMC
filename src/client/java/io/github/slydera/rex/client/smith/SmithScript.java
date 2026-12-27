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

import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.client.backpack.ClientBackpack;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.SettingValues;
import io.github.slydera.rex.smith.BlacksmithEntity.Gesture;
import io.github.slydera.rex.smith.PickaxeRecipe;
import io.github.slydera.rex.smith.Smith;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;

/**
 * What the blacksmith says, what the player can answer, and what the camera shows. The words are in the language file, as
 * {@code talk.rex.smith.<line>}. For more to talk about, add a part, and an answer that leads to it.
 */
final class SmithScript {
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

	private static final Map<String, Part> PARTS = new HashMap<>();
	private static final List<Answer> TOPICS = List.of(
			answer("topic.natura", "natura"), answer("topic.tree", "tree"), answer("topic.layers", "layers"), answer("topic.self", "self"), answer("topic.nothing", "again"));
	private static final List<Answer> VISIT = List.of(answer("show", RECIPES), answer("stories", "topics"), answer("bye", "bye"));
	/** How many there are of each kind. */
	private static final Map<String, Integer> GREETINGS = Map.of("greet.plain", 3, "greet.empty", 2, "greet.pinned", 3, "greet.complete", 2, "greet.owned", 3);
	/** The greeting of the last visit, so that the next one is another. */
	private static String lastGreeting = "";

	static {
		// The first talk
		ask("first", List.of(
				line("hello.1", Gesture.TALK, Shot.ARRIVE),
				line("hello.2", Gesture.TALK, Shot.SHOULDER)),
				answer("hello.who", "hello.who"), answer("hello.work", "hello.work"), answer("hello.smell", "hello.smell"));
		tell("hello.who", "kingdom", line("hello.who.1", Gesture.TALK, Shot.CLOSE));
		tell("hello.work", "kingdom", line("hello.work.1", Gesture.POINT, Shot.CLOSE));
		tell("hello.smell", "kingdom", line("hello.smell.1", Gesture.LAUGH, Shot.CLOSE));

		ask("kingdom", List.of(
				line("kingdom.1", Gesture.EXPLAIN, Shot.WIDE),
				line("kingdom.2", Gesture.EXPLAIN, Shot.ANVIL),
				line("kingdom.3", Gesture.TALK, Shot.SHOULDER)),
				answer("kingdom.where", "kingdom.where"), answer("kingdom.why", "kingdom.why"));
		tell("kingdom.where", "ravager", line("kingdom.where.1", Gesture.THINK, Shot.CLOSE), line("fire.1", Gesture.TALK, Shot.HEARTH));
		tell("kingdom.why", "ravager", line("kingdom.why.1", Gesture.LAUGH, Shot.CLOSE), line("fire.1", Gesture.TALK, Shot.HEARTH));

		ask("ravager", List.of(
				line("ravager.1", Gesture.POINT, Shot.PLAYER),
				line("ravager.2", Gesture.EXPLAIN, Shot.ANVIL),
				line("ravager.3", Gesture.THINK, Shot.SHOULDER)),
				answer("ravager.take", "ravager.take"), answer("ravager.luck", "ravager.luck"), answer("ravager.buy", "ravager.buy"));
		tell("ravager.take", "materials", line("ravager.take.1", Gesture.LAUGH, Shot.CLOSE));
		tell("ravager.luck", "materials", line("ravager.luck.1", Gesture.EXPLAIN, Shot.CLOSE));
		tell("ravager.buy", "materials", line("ravager.buy.1", Gesture.LAUGH, Shot.CLOSE));
		tell("materials", RECIPES,
				line("materials.1", Gesture.EXPLAIN, Shot.ANVIL),
				line("materials.2", Gesture.TALK, Shot.HEARTH),
				line("materials.3", Gesture.POINT, Shot.BOTH));

		// All later ones. They begin with a greeting
		ask("again", List.of(line("again.1", Gesture.TALK, Shot.SHOULDER)), VISIT);
		ask("topics", List.of(line("topics.1", Gesture.LAUGH, Shot.SHOULDER)), TOPICS);
		tell("natura", "again", line("natura.1", Gesture.EXPLAIN, Shot.WIDE), line("natura.2", Gesture.TALK, Shot.CLOSE), line("natura.3", Gesture.THINK, Shot.BOTH));
		tell("tree", "again", line("tree.1", Gesture.EXPLAIN, Shot.ANVIL), line("tree.2", Gesture.TALK, Shot.HEARTH), line("tree.3", Gesture.POINT, Shot.CLOSE));
		tell("layers", "again", line("layers.1", Gesture.EXPLAIN, Shot.BOTH), line("layers.2", Gesture.TALK, Shot.ANVIL), line("layers.3", Gesture.THINK, Shot.CLOSE));
		tell("self", "again", line("self.1", Gesture.TALK, Shot.HEARTH), line("self.2", Gesture.LAUGH, Shot.CLOSE), line("self.3", Gesture.EXPLAIN, Shot.WIDE));
		tell("bye", LEAVE, line("bye.1", Gesture.POINT, Shot.BOTH));
	}

	private SmithScript() {
	}

	static Part part(String name) {
		return PARTS.get(name);
	}

	/** The keys of everything that can be said, for the test that looks for missing ones. */
	static Set<String> texts() {
		Set<String> keys = new TreeSet<>(List.of("role", "skip", "leave", "forged", "forged_by", "forged_hint.before", "forged_hint.after"));

		for (Part part : PARTS.values()) {
			part.lines.forEach(line -> keys.add(line.key));
			part.answers.forEach(answer -> keys.add(answer.key));

			if (Stream.concat(part.answers.stream().map(Answer::next), part.answers.isEmpty() ? Stream.of(part.next) : Stream.empty())
					.anyMatch(next -> !PARTS.containsKey(next) && !next.equals(RECIPES) && !next.equals(LEAVE))) {
				throw new IllegalStateException("The talk leads nowhere after " + part.lines.getFirst().key);
			}
		}

		GREETINGS.forEach((key, count) -> keys.addAll(numbered(key, count)));
		return keys.stream().map(key -> "talk.rex.smith." + key).collect(Collectors.toCollection(TreeSet::new));
	}

	/** How a visit begins, unless it is the first one. */
	static Part greeting(LocalPlayer player, RandomSource random) {
		List<String> keys = greetings(player);
		keys.remove(lastGreeting);
		lastGreeting = keys.get(random.nextInt(keys.size()));
		Gesture gesture = lastGreeting.startsWith("greet.complete") || lastGreeting.startsWith("greet.empty") ? Gesture.LAUGH : Gesture.TALK;
		return new Part(List.of(line(lastGreeting, gesture, Shot.SHOULDER)), VISIT, "");
	}

	/** Those that fit how far the player is. */
	private static List<String> greetings(LocalPlayer player) {
		SettingValues settings = RexSettings.shown();
		List<PickaxeRecipe> open = PickaxeRecipe.ALL.stream().filter(recipe -> !OwnedPickaxes.has(player, recipe.pickaxe())).toList();

		if (open.stream().anyMatch(recipe -> recipe.isComplete(settings, player.getInventory(), ClientBackpack::count))) {
			return greet("greet.complete");
		}

		List<String> keys = greet("greet.plain");

		if (OwnedPickaxes.has(player, Pickaxe.STONE_RAVAGER)) {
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

	private static void ask(String name, List<Line> lines, Answer... answers) {
		ask(name, lines, Arrays.asList(answers));
	}

	private static void ask(String name, List<Line> lines, List<Answer> answers) {
		PARTS.put(name, new Part(lines, answers, ""));
	}

	private static void tell(String name, String next, Line... lines) {
		PARTS.put(name, new Part(Arrays.asList(lines), List.of(), next));
	}

	private static Line line(String key, Gesture gesture, Shot shot) {
		return new Line(key, gesture, shot);
	}

	private static Answer answer(String key, String next) {
		return new Answer("answer." + key, next);
	}
}
