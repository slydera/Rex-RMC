package io.github.slydera.rex.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.slydera.rex.gear.GearSlot;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Players in creative mode tell the server what they put where, and it only takes that for the slots that Minecraft has. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@Shadow
	public ServerPlayer player;

	@ModifyExpressionValue(method = "handleSetCreativeModeSlot", at = @At(value = "CONSTANT", args = "intValue=45"))
	private int rex$allowGearSlot(int last, @Local(argsOnly = true) ServerboundSetCreativeModeSlotPacket packet) {
		GearSlot gear = GearSlot.of(this.player.inventoryMenu);
		return packet.slotNum() == gear.index && (packet.itemStack().isEmpty() || gear.mayPlace(packet.itemStack())) ? gear.index : last;
	}
}
