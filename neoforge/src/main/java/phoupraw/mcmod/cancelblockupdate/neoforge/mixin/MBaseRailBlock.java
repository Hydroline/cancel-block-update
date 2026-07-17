package phoupraw.mcmod.cancelblockupdate.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import phoupraw.mcmod.cancelblockupdate.common.CancelBlockUpdate;

@Mixin(BaseRailBlock.class)
abstract class MBaseRailBlock {
    @Inject(method = "updateDir", at = @At("HEAD"), cancellable = true)
    private void cancelRailShape(Level level, BlockPos pos, BlockState state, boolean alwaysPlace,
                                 CallbackInfoReturnable<BlockState> cir) {
        if (CancelBlockUpdate.isNoUpdate(level, pos, state)) {
            cir.setReturnValue(state);
        }
    }
}
