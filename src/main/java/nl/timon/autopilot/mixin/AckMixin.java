package nl.timon.autopilot.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import nl.timon.autopilot.AutoPilot;

@Mixin(ClientLevel.class)
abstract class AckMixin {
    @Inject(method = "handleBlockChangedAck", at = @At("RETURN"))
    private void autopilot$ack(int sequence, CallbackInfo ci) {
        AutoPilot.acknowledge((ClientLevel)(Object)this, sequence);
    }
    @Inject(method = "setServerVerifiedBlockState", at = @At("RETURN"))
    private void autopilot$verified(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, int flags, CallbackInfo ci) {
        AutoPilot.verified((ClientLevel)(Object)this, pos, state);
    }
}
