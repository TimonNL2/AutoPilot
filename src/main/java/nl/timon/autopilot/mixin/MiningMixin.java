package nl.timon.autopilot.mixin;

import net.minecraft.client.Minecraft;
import nl.timon.autopilot.AutoPilot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MiningMixin {
    // Vanilla cancels progressive mining when the mouse is up. Our controller
    // calls continueDestroyBlock itself, with an explicit, ray-checked target.
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void autopilot$ownBreak(boolean pressed, CallbackInfo ci) {
        if (AutoPilot.ownsBreak()) ci.cancel();
    }
}
