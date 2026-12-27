package io.github.slydera.rex.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.slydera.rex.EquipPickaxe;
import io.github.slydera.rex.OwnedPickaxes;
import io.github.slydera.rex.PickaxeBond;
import io.github.slydera.rex.client.pickaxes.PickaxesKey;
import io.github.slydera.rex.client.pickaxes.PickaxesScreen;
import io.github.slydera.rex.settings.Pickaxe;
import io.github.slydera.rex.settings.RexSettings;
import io.github.slydera.rex.settings.Settings;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.locale.Language;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Opens the pickaxes menu with its key, before and after the player owns a pickaxe, and takes screenshots to look at by eye. */
public class PickaxesClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		for (Pickaxe pickaxe : Pickaxe.values()) {
			for (String text : new String[] {"about", "get"}) {
				check(context, Language.getInstance().has("pickaxe.rex." + pickaxe.id + "." + text), "No text " + text + " for " + pickaxe);
			}
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamemode survival @a");
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(20);
			singleplayer.getConnection().waitForChunksRender();
			press(context, InputConstants.KEY_P);
			check(context, isOpen(context), "P did not open the menu");
			check(context, !owns(context), "The pickaxe is owned too early");
			context.waitTicks(20);
			context.takeScreenshot("pickaxes_not_owned");

			// No pickaxe without cheats, whatever is clicked or sent
			check(context, !canEquip(context), "The button works without cheats");
			click(context, "StyledButton");
			context.runOnClient(c -> ClientPlayNetworking.send(new EquipPickaxe(Pickaxe.PRISM_OF_CHAOS.id)));
			context.waitTicks(10);
			context.takeScreenshot("pickaxes_needs_cheats");
			check(context, carried(context) == 0, "A pickaxe was given without cheats");

			// The open menu notices when cheats are turned on, as after the warning of the admin panel
			server.runOnServer(s -> {
				s.getWorldData().setAllowCommands(true);
				s.getPlayerList().getPlayers().forEach(s.getPlayerList()::sendPlayerPermissionLevel);
			});
			context.waitTicks(5);
			check(context, canEquip(context), "The button is off with cheats");
			context.takeScreenshot("pickaxes_can_equip");

			server.runCommand("item replace entity @a hotbar.0 with minecraft:torch 5");
			context.waitTicks(3);
			click(context, "StyledButton");
			click(context, "StyledButton");
			context.waitTicks(15);
			check(context, carried(context) == 1, "There are " + carried(context) + " pickaxes after two clicks");
			check(context, context.computeOnClient(c -> c.player.getMainHandItem().is(Pickaxe.PRISM_OF_CHAOS.item()) && c.player.getInventory().countItem(Items.TORCH) == 5), "The pickaxe is not in the hand, or something is gone");
			check(context, owns(context), "The pickaxe is not owned");
			check(context, !canEquip(context), "A second pickaxe can be equipped");
			context.takeScreenshot("pickaxes_owned");

			// Dropped on the ground and equipped again, there is still only one in the world
			context.setScreen(() -> null);
			context.getInput().pressKey(options -> options.keyDrop);
			context.waitTicks(5);
			check(context, carried(context) == 0 && onGround(server) == 1, "The pickaxe was not dropped");
			press(context, InputConstants.KEY_P);
			click(context, "StyledButton");
			context.waitTicks(5);
			check(context, carried(context) == 1 && onGround(server) == 0, "There are " + carried(context) + " pickaxes in the inventory and " + onGround(server) + " on the ground");

			// Somebody else's: slow, without the circle, and its tooltip says whose it is
			context.setScreen(() -> null);
			server.runCommand("clear @a");
			server.runCommand("item replace entity @a weapon.mainhand with rex:prism_of_chaos[rex:bond={owner:[I;1,2,3,4],name:\"SomeFriend\",number:0}]");
			context.waitTicks(10);
			check(context, context.computeOnClient(c -> c.player.getMainHandItem().is(Pickaxe.PRISM_OF_CHAOS.item()) && c.player.getMainHandItem().getDestroySpeed(Blocks.STONE.defaultBlockState()) == 1.0F
					&& !PickaxeBond.works(c.player, c.player.getMainHandItem()) && c.player.blockInteractionRange() < 5.0), "Somebody else's pickaxe works");
			context.takeScreenshot("pickaxes_of_a_friend");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(3);
			double[] place = context.computeOnClient(PickaxesClientGameTest::selectedSlot);
			context.getInput().setCursorPos(place[0], place[1]);
			context.waitTicks(3);
			context.takeScreenshot("pickaxes_of_a_friend_tooltip");
			context.setScreen(() -> null);
			press(context, InputConstants.KEY_P);
			check(context, canEquip(context), "Somebody else's pickaxe is in the way");

			// Without it the button works again, but not when there is no room
			server.runCommand("clear @a");
			context.waitTicks(5);
			check(context, canEquip(context), "The button is still off without the pickaxe");
			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> {
				for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
					player.getInventory().setItem(slot, new ItemStack(Items.TORCH, 64));
				}
			}));
			context.waitTicks(5);
			check(context, !canEquip(context), "The button works with a full inventory");
			context.takeScreenshot("pickaxes_no_room");
			server.runCommand("clear @a");
			context.waitTicks(5);
			click(context, "StyledButton");
			context.waitTicks(5);
			check(context, carried(context) == 1, "The pickaxe could not be equipped again");

			for (EquipPickaxe.Answer answer : EquipPickaxe.Answer.values()) {
				String key = "gui.rex.pickaxes.equip." + answer.id;
				check(context, Language.getInstance().has(key) && Language.getInstance().has(key + ".about"), "No text for " + answer);
			}

			untranslated(context);

			// Further down, and turned by hand
			double[] info = middle(context, "PickaxeInfo");
			context.getInput().setCursorPos(info[0], info[1]);
			context.waitTick();

			for (int i = 1; i <= 3; i++) {
				context.getInput().scroll(-8.0);
				context.waitTicks(8);
				context.takeScreenshot("pickaxes_abilities_" + i);
			}

			double[] stage = middle(context, "PickaxeStage");
			context.getInput().setCursorPos(stage[0], stage[1]);
			context.waitTick();
			context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTick();
			context.getInput().setCursorPos(stage[0] + 60, stage[1] + 60);
			context.waitTick();
			context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.getInput().scroll(3.0);
			context.waitTicks(2);
			context.takeScreenshot("pickaxes_turned");

			// A click on the pickaxe shows it off again
			click(context, "PickaxeRow");
			context.waitTicks(4);
			context.takeScreenshot("pickaxes_clicked");

			// What an operator changes shows at once
			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> {
				RexSettings.setFor(player, Settings.REFRACTION_CHANCE, 5.0);
				RexSettings.setFor(player, Settings.BURST_CHANCE, 0.0);
				RexSettings.setFor(player, Settings.PICKAXE_LUCK, 12.5);
			}));
			context.waitTicks(20);
			context.takeScreenshot("pickaxes_changed");
			press(context, InputConstants.KEY_P);
			check(context, !isOpen(context), "P did not close the menu");

			// Owned for good, also without it and after dying
			server.runCommand("clear @a");
			server.runCommand("gamerule minecraft:immediate_respawn true");
			server.runCommand("kill @a");
			context.waitFor(c -> c.player != null && c.player.isAlive() && c.player.tickCount < 20 && c.gui.screen() == null);
			context.waitTicks(20);
			check(context, owns(context), "The pickaxe is no longer owned after dying");
			check(context, !context.computeOnClient(c -> OwnedPickaxes.carries(c.player, Pickaxe.PRISM_OF_CHAOS)), "The pickaxe is still there");

			// Letters in the chat are only letters
			context.getInput().pressKey(options -> options.keyChat);
			context.waitTicks(3);
			press(context, InputConstants.KEY_P);
			check(context, !isOpen(context), "P opened the menu from the chat");
			context.setScreen(() -> null);

			// In a world that is open to LAN, P would show Minecraft's list of players
			context.runOnClient(c -> c.getSingleplayerServer().publishServer(MinecraftServer.MultiplayerScope.LAN, false, 0));
			context.waitTicks(5);
			press(context, InputConstants.KEY_P);
			check(context, isOpen(context), "P did not open the menu in a world that is open to LAN");
			context.waitTicks(3);
			check(context, isOpen(context), "Something else opened over the menu");
			context.setScreen(() -> null);

			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> RexSettings.resetFor(player, setting -> true)));
			// The smallest window that Minecraft allows for, and large ones
			resized(context, 640, 480, 2);
			resized(context, 1920, 1080, 2);
			resized(context, 1920, 1080, 4);
			context.runOnClient(c -> c.options.guiScale().set(0));
			context.getInput().resizeWindow(1280, 720);
		}
	}

	private static void resized(ClientGameTestContext context, int width, int height, int scale) {
		context.getInput().resizeWindow(width, height);
		context.runOnClient(c -> c.options.guiScale().set(scale));
		context.waitTicks(3);
		press(context, InputConstants.KEY_P);
		context.waitTicks(20);
		context.takeScreenshot("pickaxes_" + width + "_scale_" + scale);
		context.setScreen(() -> null);
	}

	private static void press(ClientGameTestContext context, int key) {
		context.getInput().pressKey(key);
		context.waitTicks(3);
	}

	/** The first part of the menu of this class. */
	private static void click(ClientGameTestContext context, String type) {
		double[] middle = middle(context, type);
		context.getInput().setCursorPos(middle[0], middle[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
	}

	/** Whether the button that gives the pickaxe is on. */
	private static boolean canEquip(ClientGameTestContext context) {
		return context.computeOnClient(c -> find(c.gui.screen().children(), "StyledButton").active);
	}

	private static int onGround(TestServerContext server) {
		return server.computeOnServer(s -> {
			int count = 0;

			for (Entity entity : s.overworld().getAllEntities()) {
				count += entity instanceof ItemEntity item && item.getItem().is(Pickaxe.PRISM_OF_CHAOS.item()) ? 1 : 0;
			}

			return count;
		});
	}

	/** The middle of the slot in the player's hand on the inventory screen, in pixels of the window. */
	private static double[] selectedSlot(Minecraft client) {
		Slot slot = client.player.inventoryMenu.getSlot(InventoryMenu.USE_ROW_SLOT_START + client.player.getInventory().getSelectedSlot());
		double scale = client.getWindow().getGuiScale();
		double left = (client.getWindow().getGuiScaledWidth() - 176) / 2.0;
		double top = (client.getWindow().getGuiScaledHeight() - 166) / 2.0;
		return new double[] {(left + slot.x + 8) * scale, (top + slot.y + 8) * scale};
	}

	private static int carried(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.player.getInventory().countItem(Pickaxe.PRISM_OF_CHAOS.item()));
	}

	private static boolean owns(ClientGameTestContext context) {
		return context.computeOnClient(c -> OwnedPickaxes.has(c.player, Pickaxe.PRISM_OF_CHAOS));
	}

	private static boolean isOpen(ClientGameTestContext context) {
		return context.computeOnClient(c -> c.gui.screen() instanceof PickaxesScreen);
	}

	/** Every text of the menu has to be in the language file. */
	private static void untranslated(ClientGameTestContext context) {
		for (String key : new String[] {"chaotization", "refraction", "shotgun", "prism_beam", "burst", "pyramid"}) {
			check(context, Language.getInstance().has("ability.rex." + key) && Language.getInstance().has("ability.rex." + key + ".about"), "No text for " + key);
		}

		check(context, Language.getInstance().has(PickaxesKey.KEY.getName()), "The key has no name");
	}

	/** Of the first part of the menu of this class, in pixels of the window. */
	private static double[] middle(ClientGameTestContext context, String type) {
		return context.computeOnClient(c -> {
			AbstractWidget widget = find(c.gui.screen().children(), type);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
		});
	}

	private static AbstractWidget find(Iterable<? extends GuiEventListener> all, String type) {
		for (GuiEventListener one : all) {
			if (one instanceof AbstractWidget widget && one.getClass().getSimpleName().equals(type)) {
				return widget;
			} else if (one instanceof ContainerEventHandler container) {
				AbstractWidget found = find(container.children(), type);

				if (found != null) {
					return found;
				}
			}
		}

		return null;
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("pickaxes_failed");
			throw new AssertionError(problem);
		}
	}
}
