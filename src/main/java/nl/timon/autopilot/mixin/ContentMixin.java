package nl.timon.autopilot.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import nl.timon.autopilot.AutoPilot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ContentMixin {
    @Inject(method="handleTakeItemEntity",at=@At("HEAD"))
    private void autopilot$pickup(net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket packet,CallbackInfo ci){
        if(net.minecraft.client.Minecraft.getInstance().isSameThread())
            AutoPilot.pickup(packet.getPlayerId(),packet.getItemId(),packet.getAmount());
    }
    @Inject(method="handleContainerContent",at=@At("RETURN"))
    private void autopilot$content(ClientboundContainerSetContentPacket packet,CallbackInfo ci){
        AutoPilot.synced(packet.containerId());
    }
}
