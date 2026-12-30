package io.github.slydera.rex.test;

import java.util.List;
import java.util.Objects;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.Backpack;
import io.github.slydera.rex.OwnedWares;
import io.github.slydera.rex.client.AutoWalk;
import io.github.slydera.rex.client.options.Option;
import io.github.slydera.rex.client.options.PlayerOptions;
import io.github.slydera.rex.client.pickaxes.PickaxesScreen;
import io.github.slydera.rex.client.smith.PinnedRecipe;
import io.github.slydera.rex.client.smith.RecipeScreen;
import io.github.slydera.rex.client.smith.SmithTalk;
import io.github.slydera.rex.client.smith.WelcomeScreen;
import io.github.slydera.rex.mine.MineWorld;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.smith.ShopRoom;
import io.github.slydera.rex.smith.Smith;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/** The whole way of a new player in the real house: in at the door, the talk, the pinned recipe, the craft, and the first tunnel. */
public class SmithJourneyClientGameTest implements FabricClientGameTest {
	private static final ShopRoom SMITHY = ShopRoom.ALL.getFirst();
	/** In the rock of the first layer. */
	private static final BlockPos ROCK = new BlockPos(108, MineWorld.NATURA.blueprint().layerTop() - 30, 0);
	private static final int DIG_TICKS = 100;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			context.getInput().resizeWindow(1920, 1080);
			server.runCommand("gamerule minecraft:send_command_feedback false");
			server.runCommand("gamerule minecraft:advance_time false");
			server.runCommand("gamemode survival @a");
			server.runCommand("time set 3000");
			server.runCommand("mine unlock @a");
			server.runCommand("execute as @a run mine join natura");
			context.waitFor(c -> c.level != null && MineWorld.of(c.level) == MineWorld.NATURA && c.gui.screen() == null, 1200);
			server.runCommand("execute in rex:natura run tp @a %f %f %f 180 0".formatted(SMITHY.keeper().x, SMITHY.keeper().y, SMITHY.keeper().z + 15.0));
			context.waitTicks(20);
			MineClientGameTest.waitForChunks(context, singleplayer.getConnection());
			context.takeScreenshot("journey_01_outside");

			walkIn(context);
			context.waitTicks(15);
			context.takeScreenshot("journey_02_welcome");
			click(context, "Talk to");
			check(context, context.computeOnClient(c -> SmithTalk.isRunning()), "The button did not start the talk");
			talk(context);
			check(context, isOpen(context, RecipeScreen.class), "The recipes did not open after the talk");
			context.waitTicks(20);
			context.takeScreenshot("journey_04_recipe");
			click(context, "Pin to screen");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(10);
			check(context, context.computeOnClient(c -> c.gui.screen() == null && PinnedRecipe.bounds() != null), "The recipe is not on the screen");
			context.takeScreenshot("journey_05_pinned");

			walkOut(context);
			context.takeScreenshot("journey_06_outside_pinned");
			server.runOnServer(s -> Smith.giveMaterials(s.getPlayerList().getPlayers().getFirst(), Pickaxe.STONE_RAVAGER));
			context.waitTicks(4);
			context.takeScreenshot("journey_07_complete_glow");
			context.waitTicks(40);
			context.takeScreenshot("journey_08_complete");

			// This time without holding a key
			context.runOnClient(c -> PlayerOptions.choose(List.of(Option.AUTO_WALK), true));
			context.getInput().pressKey(AutoWalk.KEY);
			context.waitFor(c -> c.gui.screen() instanceof WelcomeScreen, 200);
			context.waitTicks(15);
			check(context, !context.computeOnClient(c -> AutoWalk.isWalking()), "Auto walk goes on into the wall");
			context.runOnClient(c -> PlayerOptions.choose(List.of(Option.AUTO_WALK), false));
			context.takeScreenshot("journey_09_welcome_ready");
			click(context, "Recipes");
			context.waitTicks(20);
			context.takeScreenshot("journey_10_ready");
			click(context, "CRAFT");
			context.waitFor(c -> SmithTalk.isRunning(), 40);
			check(context, context.computeOnClient(c -> OwnedWares.has(c.player, Pickaxe.STONE_RAVAGER)), "The pickaxe was not made");
			context.waitTicks(28);
			context.takeScreenshot("journey_11_forging");
			context.waitTicks(100);
			context.takeScreenshot("journey_12_forged");
			context.waitFor(c -> !SmithTalk.isRunning(), 400);
			context.waitTicks(5);
			context.takeScreenshot("journey_13_after");

			context.getInput().pressKey(InputConstants.KEY_P);
			context.waitTicks(5);
			check(context, isOpen(context, PickaxesScreen.class), "P did not open the pickaxes");
			click(context, "Stone Ravager");
			context.waitTicks(20);
			context.takeScreenshot("journey_14_pickaxes");
			click(context, "EQUIP PICKAXE");
			context.waitTicks(5);
			context.setScreen(() -> null);
			check(context, context.computeOnClient(c -> c.player.getMainHandItem().is(Pickaxe.STONE_RAVAGER.item())), "The pickaxe is not in the hand");
			context.waitTicks(20);
			context.takeScreenshot("journey_15_in_hand");
			dig(context, server);
			context.getInput().resizeWindow(1280, 720);
		}
	}

	private static void walkIn(ClientGameTestContext context) {
		context.runOnClient(c -> {
			c.player.setYRot(180.0F);
			c.player.setXRot(0.0F);
		});
		context.getInput().holdKey(options -> options.keyUp);
		context.waitFor(c -> c.gui.screen() instanceof WelcomeScreen, 200);
		context.getInput().releaseKey(options -> options.keyUp);
	}

	private static void walkOut(ClientGameTestContext context) {
		context.runOnClient(c -> {
			c.player.setYRot(180.0F);
			c.player.setXRot(0.0F);
		});
		context.getInput().holdKey(options -> options.keyDown);
		context.waitFor(c -> c.player.getZ() > SMITHY.inside().maxZ + 6.0, 200);
		context.getInput().releaseKey(options -> options.keyDown);
		context.waitTicks(10);
	}

	/** Reads every line, and takes the first of the answers. */
	private static void talk(ClientGameTestContext context) {
		for (int line = 1; context.computeOnClient(c -> SmithTalk.isRunning()); line++) {
			check(context, line < 40, "The talk does not end");
			context.waitFor(c -> SmithTalk.moment() == null || SmithTalk.moment().complete(), 300);

			if (!context.computeOnClient(c -> SmithTalk.isRunning())) {
				return;
			}

			context.waitTicks(10);
			context.takeScreenshot("journey_03_talk_%02d".formatted(line));
			boolean asked = context.computeOnClient(c -> !SmithTalk.moment().answers().isEmpty());
			context.getInput().pressKey(asked ? InputConstants.KEY_1 : InputConstants.KEY_RETURN);
			context.waitTicks(25);
		}
	}

	/** Straight ahead for five seconds, with nothing but forward and attack held down. */
	private static void dig(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.getLevel(MineWorld.NATURA.level);
			level.getChunk(ROCK);
			level.removeBlock(ROCK, false);
			level.removeBlock(ROCK.above(), false);
		});
		server.runCommand("execute in rex:natura run tp @a %d.5 %d %d.5 -90 0".formatted(ROCK.getX(), ROCK.getY(), ROCK.getZ()));
		context.waitTicks(60);
		context.getInput().pressKey(InputConstants.KEY_N);
		context.waitTicks(5);
		double start = context.computeOnClient(c -> c.player.getX());
		context.getInput().holdKey(options -> options.keyAttack);
		context.getInput().holdKey(options -> options.keyUp);
		context.waitTicks(DIG_TICKS);
		context.getInput().releaseKey(options -> options.keyUp);
		context.getInput().releaseKey(options -> options.keyAttack);
		context.waitTicks(3);
		context.takeScreenshot("journey_16_tunnel");
		double way = context.computeOnClient(c -> c.player.getX()) - start;
		long rock = server.computeOnServer(s -> {
			Backpack backpack = Backpack.get(s.getPlayerList().getPlayers().getFirst());
			return backpack.count(Items.STONE) + backpack.count(Items.COBBLESTONE);
		});
		check(context, way > 10.0, "The tunnel is only " + way + " blocks long");
		check(context, rock > way * 1.5, "Only " + rock + " blocks of rock from a tunnel of " + way);
	}

	private static boolean isOpen(ClientGameTestContext context, Class<?> type) {
		return context.computeOnClient(c -> type.isInstance(c.gui.screen()));
	}

	/** The button whose text starts like this. */
	static void click(ClientGameTestContext context, String label) {
		double[] middle = context.computeOnClient(c -> {
			AbstractWidget widget = search(c.gui.screen().children(), label);

			if (widget == null) {
				throw new AssertionError("There is no button " + label);
			}

			double scale = c.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(middle[0], middle[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
	}

	static AbstractWidget button(ClientGameTestContext context, String label) {
		return Objects.requireNonNull(context.computeOnClient(c -> search(c.gui.screen().children(), label)), label);
	}

	private static @Nullable AbstractWidget search(Iterable<? extends GuiEventListener> all, String label) {
		for (GuiEventListener one : all) {
			if (one instanceof ContainerEventHandler container) {
				AbstractWidget found = search(container.children(), label);

				if (found != null) {
					return found;
				}
			} else if (one instanceof AbstractWidget widget && widget.getMessage().getString().startsWith(label)) {
				return widget;
			}
		}

		return null;
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("journey_failed");
			throw new AssertionError(problem);
		}
	}
}
