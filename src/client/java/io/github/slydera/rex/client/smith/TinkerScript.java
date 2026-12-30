package io.github.slydera.rex.client.smith;

import java.util.List;

import io.github.slydera.rex.smith.Shop;
import io.github.slydera.rex.smith.Shopkeeper.Gesture;

/** What Juno, who runs the gear shop, says. */
final class TinkerScript extends ShopScript {
	private static final List<Answer> TOPICS = List.of(
			answer("topic.flying", "flying"), answer("topic.hill", "hill"), answer("topic.bram", "bram"), answer("topic.machines", "machines"), answer("topic.nothing", "again"));

	TinkerScript() {
		super(Shop.GEAR);
		// The first talk
		this.ask("first", List.of(
				line("hello.1", Gesture.THINK, Shot.ARRIVE),
				line("hello.2", Gesture.TALK, Shot.SHOULDER)),
				answer("hello.who", "hello.who"), answer("hello.touch", "hello.touch"), answer("hello.bird", "hello.bird"));
		this.tell("hello.who", "wings", line("hello.who.1", Gesture.TALK, Shot.CLOSE));
		this.tell("hello.touch", "wings", line("hello.touch.1", Gesture.LAUGH, Shot.CLOSE));
		this.tell("hello.bird", "wings", line("hello.bird.1", Gesture.LAUGH, Shot.CLOSE));

		this.ask("wings", List.of(
				line("wings.1", Gesture.EXPLAIN, Shot.WIDE),
				line("wings.2", Gesture.THINK, Shot.CLOSE),
				line("wings.3", Gesture.POINT, Shot.ANVIL)),
				answer("wings.sad", "wings.sad"), answer("wings.fast", "wings.fast"));
		this.tell("wings.sad", "galedrive", line("wings.sad.1", Gesture.LAUGH, Shot.CLOSE));
		this.tell("wings.fast", "galedrive", line("wings.fast.1", Gesture.TALK, Shot.CLOSE));

		this.ask("galedrive", List.of(
				line("galedrive.1", Gesture.POINT, Shot.PLAYER),
				line("galedrive.2", Gesture.EXPLAIN, Shot.ANVIL),
				line("galedrive.3", Gesture.TALK, Shot.SHOULDER)),
				answer("galedrive.take", "galedrive.take"), answer("galedrive.safe", "galedrive.safe"), answer("galedrive.fly", "galedrive.fly"));
		this.tell("galedrive.take", "materials", line("galedrive.take.1", Gesture.LAUGH, Shot.CLOSE));
		this.tell("galedrive.safe", "materials", line("galedrive.safe.1", Gesture.THINK, Shot.CLOSE));
		this.tell("galedrive.fly", "materials", line("galedrive.fly.1", Gesture.TALK, Shot.CLOSE));
		this.tell("materials", RECIPES,
				line("materials.1", Gesture.EXPLAIN, Shot.ANVIL),
				line("materials.2", Gesture.TALK, Shot.HEARTH),
				line("materials.3", Gesture.POINT, Shot.BOTH));

		// All later ones. They begin with a greeting
		this.ask("again", List.of(line("again.1", Gesture.TALK, Shot.SHOULDER)), VISIT);
		this.ask("topics", List.of(line("topics.1", Gesture.LAUGH, Shot.SHOULDER)), TOPICS);
		this.tell("flying", "again", line("flying.1", Gesture.TALK, Shot.CLOSE), line("flying.2", Gesture.EXPLAIN, Shot.WIDE), line("flying.3", Gesture.LAUGH, Shot.CLOSE));
		this.tell("hill", "again", line("hill.1", Gesture.EXPLAIN, Shot.WIDE), line("hill.2", Gesture.THINK, Shot.HEARTH), line("hill.3", Gesture.POINT, Shot.BOTH));
		this.tell("bram", "again", line("bram.1", Gesture.TALK, Shot.CLOSE), line("bram.2", Gesture.LAUGH, Shot.ANVIL), line("bram.3", Gesture.TALK, Shot.BOTH));
		this.tell("machines", "again", line("machines.1", Gesture.EXPLAIN, Shot.HEARTH), line("machines.2", Gesture.LAUGH, Shot.CLOSE), line("machines.3", Gesture.THINK, Shot.ANVIL));
		this.tell("bye", LEAVE, line("bye.1", Gesture.POINT, Shot.BOTH));
	}
}
