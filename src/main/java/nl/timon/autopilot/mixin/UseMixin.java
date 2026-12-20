package nl.timon.autopilot.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import nl.timon.autopilot.AutoPilot;

@Mixin(MultiPlayerGameMode.class)
abstract class UseMixin {
    @Inject(method="useItemOn",at=@At("RETURN"))
    private void autopilot$used(LocalPlayer player,InteractionHand hand,BlockHitResult hit,
                                CallbackInfoReturnable<InteractionResult> ci) {
        AutoPilot.used(hit.getBlockPos(),ci.getReturnValue().consumesAction());
    }
}
