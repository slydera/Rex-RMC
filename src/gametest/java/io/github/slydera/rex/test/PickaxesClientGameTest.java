package io.github.slydera.rex.test;

import java.util.ArrayList;
import java.util.List;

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
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Opens the pickaxes menu with its key, before and after a pickaxe is unlocked, and takes screenshots to look at by eye. */
public class PickaxesClientGameTest implements FabricClientGameTest {
	private static final Pickaxe PRISM = Pickaxe.PRISM_OF_CHAOS;
	private static final Pickaxe RAVAGER = Pickaxe.STONE_RAVAGER;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (ClientTests.skips(this)) {
			return;
		}

		for (Pickaxe pickaxe : Pickaxe.values()) {
			check(context, Language.getInstance().has("pickaxe.rex." + pickaxe.id + ".about"), "No text about " + pickaxe);
		}

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamemode survival @a");
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(20);
			singleplayer.getConnection().waitForChunksRender();
			press(context, InputConstants.KEY_P);
			check(context, isOpen(context), "P did not open the menu");
			context.waitTicks(20);
			context.takeScreenshot("pickaxes_all_locked");
			context.getInput().resizeWindow(640, 480);
			context.runOnClient(c -> c.options.guiScale().set(2));
			context.waitTicks(5);
			context.takeScreenshot("pickaxes_all_locked_smallest");
			context.runOnClient(c -> c.options.guiScale().set(0));
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(5);

			// No pickaxe while they are locked, whatever is clicked or sent, and also with cheats
			server.runOnServer(s -> {
				s.getWorldData().setAllowCommands(true);
				s.getPlayerList().getPlayers().forEach(player -> s.getPlayerList().sendPlayerPermissionLevel(player));
			});
			context.waitTicks(5);

			for (Pickaxe pickaxe : Pickaxe.values()) {
				check(context, !row(context, pickaxe).active, pickaxe + " can be clicked");
				check(context, says(context, pickaxe).equals("???, Locked"), "The row of the locked " + pickaxe + " says " + says(context, pickaxe));
				click(context, pickaxe);
				context.waitTicks(3);
				check(context, !shows(context, "PickaxeStage") && !shows(context, "PickaxeInfo") && !shows(context, "StyledButton"), "One can look at " + pickaxe);
				context.runOnClient(c -> ClientPlayNetworking.send(new EquipPickaxe(pickaxe.id)));
			}

			// Nor with the keyboard
			context.getInput().pressKey(InputConstants.KEY_TAB);
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitTicks(10);
			check(context, isOpen(context) && !shows(context, "PickaxeStage"), "The keyboard can choose a locked pickaxe");
			check(context, context.computeOnClient(c -> c.player.getInventory().isEmpty()), "A locked pickaxe was given");

			// The open menu notices when one is unlocked
			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> OwnedPickaxes.add(player, RAVAGER)));
			context.waitTicks(5);
			check(context, shows(context, "PickaxeStage") && canEquip(context), "The unlocked pickaxe can't be equipped");
			context.waitTicks(20);
			context.takeScreenshot("pickaxes_can_equip");
			click(context, PRISM);
			context.waitTicks(3);
			check(context, says(context, RAVAGER).equals("Stone Ravager, Unlocked") && says(context, PRISM).equals("???, Locked"), "The rows say " + says(context, RAVAGER) + " and " + says(context, PRISM));
			check(context, !row(context, PRISM).active && RAVAGER.displayName().getString().equals(title(context)), "One can look at the Prism of Chaos");

			server.runCommand("item replace entity @a hotbar.0 with minecraft:torch 5");
			context.waitTicks(3);
			click(context, "StyledButton");
			click(context, "StyledButton");
			context.waitTicks(15);
			check(context, carried(context) == 1, "There are " + carried(context) + " pickaxes after two clicks");
			check(context, context.computeOnClient(c -> c.player.getMainHandItem().is(RAVAGER.item()) && c.player.getInventory().countItem(Items.TORCH) == 5), "The pickaxe is not in the hand, or something is gone");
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
			server.runCommand("item replace entity @a weapon.mainhand with rex:stone_ravager[rex:bond={owner:[I;1,2,3,4],name:\"SomeFriend\",number:0}]");
			context.waitTicks(10);
			check(context, context.computeOnClient(c -> c.player.getMainHandItem().is(RAVAGER.item()) && c.player.getMainHandItem().getDestroySpeed(Blocks.STONE.defaultBlockState()) == 1.0F
					&& !PickaxeBond.works(c.player, c.player.getMainHandItem())), "Somebody else's pickaxe works");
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
			click(context, RAVAGER);
			context.waitTicks(4);
			context.takeScreenshot("pickaxes_clicked");

			// What an operator changes shows at once
			server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(player -> {
				RexSettings.setFor(player, Settings.RAVAGER_LUCK, 12.5);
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
			check(context, !context.computeOnClient(c -> OwnedPickaxes.carries(c.player, RAVAGER)), "The pickaxe is still there");

			// The Prism of Chaos is unlocked by taking it from the creative inventory, and stays so in survival without it
			check(context, saysInMenu(context, PRISM).equals("???, Locked"), "The Prism of Chaos was unlocked before");
			server.runCommand("gamemode creative @a");
			context.waitTicks(3);
			context.runOnClient(c -> c.gameMode.handleCreativeModeItemAdd(PRISM.stack(), InventoryMenu.USE_ROW_SLOT_START));
			context.waitTicks(15);
			check(context, saysInMenu(context, PRISM).equals("Prism of Chaos, Unlocked"), "The Prism of Chaos is " + saysInMenu(context, PRISM));
			server.runCommand("gamemode survival @a");
			server.runCommand("clear @a");
			context.waitTicks(15);
			press(context, InputConstants.KEY_P);
			click(context, PRISM);
			context.waitTicks(20);
			context.takeScreenshot("pickaxes_prism_unlocked");
			check(context, PRISM.displayName().getString().equals(title(context)) && canEquip(context), "The Prism of Chaos can't be equipped");
			press(context, InputConstants.KEY_P);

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
		click(context, middle(context, type));
	}

	/** Its row in the list, whether it is locked or not. */
	private static void click(ClientGameTestContext context, Pickaxe pickaxe) {
		click(context, middle(context, pickaxe));
	}

	private static void click(ClientGameTestContext context, double[] middle) {
		context.getInput().setCursorPos(middle[0], middle[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
	}

	private static AbstractWidget row(ClientGameTestContext context, Pickaxe pickaxe) {
		return context.computeOnClient(c -> row(c, pickaxe));
	}

	private static AbstractWidget row(Minecraft client, Pickaxe pickaxe) {
		List<AbstractWidget> rows = new ArrayList<>();
		find(client.gui.screen().children(), "PickaxeRow", rows);
		return rows.get(pickaxe.ordinal());
	}

	/** The same with the menu closed before and after. */
	private static String saysInMenu(ClientGameTestContext context, Pickaxe pickaxe) {
		press(context, InputConstants.KEY_P);
		String says = says(context, pickaxe);
		press(context, InputConstants.KEY_P);
		return says;
	}

	/** What its row tells the narrator. */
	private static String says(ClientGameTestContext context, Pickaxe pickaxe) {
		return context.computeOnClient(c -> row(c, pickaxe).getMessage().getString());
	}

	private static double[] middle(ClientGameTestContext context, Pickaxe pickaxe) {
		return context.computeOnClient(c -> middle(c, row(c, pickaxe)));
	}

	private static boolean shows(ClientGameTestContext context, String type) {
		return context.computeOnClient(c -> find(c.gui.screen().children(), type) != null);
	}

	/** The name of the pickaxe that the menu shows. */
	private static String title(ClientGameTestContext context) {
		return context.computeOnClient(c -> find(c.gui.screen().children(), "PickaxeStage").getMessage().getString());
	}

	/** Whether the button that gives the pickaxe is on. */
	private static boolean canEquip(ClientGameTestContext context) {
		return context.computeOnClient(c -> find(c.gui.screen().children(), "StyledButton").active);
	}

	private static int onGround(TestServerContext server) {
		return server.computeOnServer(s -> {
			int count = 0;

			for (Entity entity : s.overworld().getAllEntities()) {
				count += entity instanceof ItemEntity item && item.getItem().is(RAVAGER.item()) ? 1 : 0;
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
		return context.computeOnClient(c -> c.player.getInventory().countItem(RAVAGER.item()));
	}

	private static boolean owns(ClientGameTestContext context) {
		return context.computeOnClient(c -> OwnedPickaxes.has(c.player, RAVAGER));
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
		return context.computeOnClient(c -> middle(c, find(c.gui.screen().children(), type)));
	}

	private static double[] middle(Minecraft client, AbstractWidget widget) {
		double scale = client.getWindow().getGuiScale();
		return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getY() + widget.getHeight() / 2.0) * scale};
	}

	private static AbstractWidget find(Iterable<? extends GuiEventListener> all, String type) {
		List<AbstractWidget> found = new ArrayList<>();
		find(all, type, found);
		return found.isEmpty() ? null : found.getFirst();
	}

	private static void find(Iterable<? extends GuiEventListener> all, String type, List<AbstractWidget> found) {
		for (GuiEventListener one : all) {
			if (one instanceof AbstractWidget widget && one.getClass().getSimpleName().equals(type)) {
				found.add(widget);
			} else if (one instanceof ContainerEventHandler container) {
				find(container.children(), type, found);
			}
		}
	}

	private static void check(ClientGameTestContext context, boolean good, String problem) {
		if (!good) {
			context.takeScreenshot("pickaxes_failed");
			throw new AssertionError(problem);
		}
	}
}
