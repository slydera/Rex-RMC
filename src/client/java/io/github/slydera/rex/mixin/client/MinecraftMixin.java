package io.github.slydera.rex.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.slydera.rex.client.HandsFree;
import io.github.slydera.rex.client.ToggleMining;
import io.github.slydera.rex.client.mine.BoardButtons;
import io.github.slydera.rex.client.mine.MineMusic;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.Music;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Lets one click mine until the next one, presses the buttons of the Teleportation Board, keeps the game from pausing until the player's character has stopped, and plays the songs of the mine worlds. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@WrapOperation(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;startAttack()Z"))
	private boolean rex$toggleMining(Minecraft client, Operation<Boolean> startAttack) {
		return !BoardButtons.attack(client) && ToggleMining.click(client) && startAttack.call(client);
	}

	@ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"),
			slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;rightClickDelay:I")))
	private boolean rex$goOnMining(boolean down) {
		return ToggleMining.holds(down) && !BoardButtons.stopsAttack();
	}

	@WrapWithCondition(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 0))
	private boolean rex$pressBoard(Minecraft client) {
		return !BoardButtons.use(client);
	}

	/** While the button is held. */
	@WrapWithCondition(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;startUseItem()V", ordinal = 1))
	private boolean rex$pressBoardOnce(Minecraft client) {
		return !BoardButtons.stopsUse();
	}

	/** The mouse is free while the player is in another window. */
	@ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;isMouseGrabbed()Z"))
	private boolean rex$goOnWithoutMouse(boolean grabbed) {
		return grabbed || ToggleMining.isMining();
	}

	@ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;isPausing()Z"))
	private boolean rex$goOnBehindScreens(boolean pausing) {
		return pausing && !(HandsFree.isActive() && ((Minecraft) (Object) this).gui.overlay() == null);
	}

	@ModifyReturnValue(method = "getSituationalMusic", at = @At("RETURN"))
	private @Nullable Music rex$playMineMusic(@Nullable Music usual) {
		return MineMusic.choose((Minecraft) (Object) this, usual);
	}
}
