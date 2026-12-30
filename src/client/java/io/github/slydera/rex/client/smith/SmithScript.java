package io.github.slydera.rex.client.smith;

import java.util.List;

import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Shopkeeper.Gesture;

/** What Bram, the blacksmith, says. */
final class SmithScript extends ShopScript {
	private static final List<Answer> TOPICS = List.of(
			answer("topic.natura", "natura"), answer("topic.tree", "tree"), answer("topic.layers", "layers"), answer("topic.self", "self"), answer("topic.nothing", "again"));

	SmithScript() {
		super(Shop.SMITH);
		// The first talk
		this.ask("first", List.of(
				line("hello.1", Gesture.TALK, Shot.ARRIVE),
				line("hello.2", Gesture.TALK, Shot.SHOULDER)),
				answer("hello.who", "hello.who"), answer("hello.work", "hello.work"), answer("hello.smell", "hello.smell"));
		this.tell("hello.who", "kingdom", line("hello.who.1", Gesture.TALK, Shot.CLOSE));
		this.tell("hello.work", "kingdom", line("hello.work.1", Gesture.POINT, Shot.CLOSE));
		this.tell("hello.smell", "kingdom", line("hello.smell.1", Gesture.LAUGH, Shot.CLOSE));

		this.ask("kingdom", List.of(
				line("kingdom.1", Gesture.EXPLAIN, Shot.WIDE),
				line("kingdom.2", Gesture.EXPLAIN, Shot.ANVIL),
				line("kingdom.3", Gesture.TALK, Shot.SHOULDER)),
				answer("kingdom.where", "kingdom.where"), answer("kingdom.why", "kingdom.why"));
		this.tell("kingdom.where", "ravager", line("kingdom.where.1", Gesture.THINK, Shot.CLOSE), line("fire.1", Gesture.TALK, Shot.HEARTH));
		this.tell("kingdom.why", "ravager", line("kingdom.why.1", Gesture.LAUGH, Shot.CLOSE), line("fire.1", Gesture.TALK, Shot.HEARTH));

		this.ask("ravager", List.of(
				line("ravager.1", Gesture.POINT, Shot.PLAYER),
				line("ravager.2", Gesture.EXPLAIN, Shot.ANVIL),
				line("ravager.3", Gesture.THINK, Shot.SHOULDER)),
				answer("ravager.take", "ravager.take"), answer("ravager.luck", "ravager.luck"), answer("ravager.buy", "ravager.buy"));
		this.tell("ravager.take", "materials", line("ravager.take.1", Gesture.LAUGH, Shot.CLOSE));
		this.tell("ravager.luck", "materials", line("ravager.luck.1", Gesture.EXPLAIN, Shot.CLOSE));
		this.tell("ravager.buy", "materials", line("ravager.buy.1", Gesture.LAUGH, Shot.CLOSE));
		this.tell("materials", RECIPES,
				line("materials.1", Gesture.EXPLAIN, Shot.ANVIL),
				line("materials.2", Gesture.TALK, Shot.HEARTH),
				line("materials.3", Gesture.POINT, Shot.BOTH));

		// All later ones. They begin with a greeting
		this.ask("again", List.of(line("again.1", Gesture.TALK, Shot.SHOULDER)), VISIT);
		this.ask("topics", List.of(line("topics.1", Gesture.LAUGH, Shot.SHOULDER)), TOPICS);
		this.tell("natura", "again", line("natura.1", Gesture.EXPLAIN, Shot.WIDE), line("natura.2", Gesture.TALK, Shot.CLOSE), line("natura.3", Gesture.THINK, Shot.BOTH));
		this.tell("tree", "again", line("tree.1", Gesture.EXPLAIN, Shot.ANVIL), line("tree.2", Gesture.TALK, Shot.HEARTH), line("tree.3", Gesture.POINT, Shot.CLOSE));
		this.tell("layers", "again", line("layers.1", Gesture.EXPLAIN, Shot.BOTH), line("layers.2", Gesture.TALK, Shot.ANVIL), line("layers.3", Gesture.THINK, Shot.CLOSE));
		this.tell("self", "again", line("self.1", Gesture.TALK, Shot.HEARTH), line("self.2", Gesture.LAUGH, Shot.CLOSE), line("self.3", Gesture.EXPLAIN, Shot.WIDE));
		this.tell("bye", LEAVE, line("bye.1", Gesture.POINT, Shot.BOTH));
	}
}
