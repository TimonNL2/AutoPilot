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
public interface PredictionMixin {
    @Invoker("getBlockStatePredictionHandler")
    BlockStatePredictionHandler autopilot$predictions();
}
