package phoupraw.mcmod.cancelblockupdate.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import phoupraw.mcmod.cancelblockupdate.common.CancelBlockUpdate;

@Mixin(FluidState.class)
abstract class MFluidState {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void cancelScheduledTick(Level level, BlockPos pos, CallbackInfo ci) {
        if (CancelBlockUpdate.isNoSchedule(level, pos, (FluidState) (Object) this)) {
            ci.cancel();
        }
    }
}
