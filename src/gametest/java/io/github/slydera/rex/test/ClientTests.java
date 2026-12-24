package io.github.slydera.rex.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;

/** Runs only some of the client tests: {@code ./gradlew runClientGameTest -PclientTest=MineClientGameTest}. */
final class ClientTests {
	private static final String ONLY = System.getProperty("rex.clientTest", "");

	private ClientTests() {
	}

	static boolean skips(FabricClientGameTest test) {
		return !ONLY.isEmpty() && !test.getClass().getSimpleName().equals(ONLY);
	}
}
