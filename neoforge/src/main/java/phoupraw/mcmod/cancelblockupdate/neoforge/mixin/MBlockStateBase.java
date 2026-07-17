package phoupraw.mcmod.cancelblockupdate.neoforge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import phoupraw.mcmod.cancelblockupdate.common.CancelBlockUpdate;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class MBlockStateBase {
    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
    private void cancelUpdateShape(Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos,
                                   BlockPos neighborPos, CallbackInfoReturnable<BlockState> cir) {
        BlockState self = (BlockState) (Object) this;
        if (CancelBlockUpdate.isNoUpdate(level, pos, self)) {
            cir.setReturnValue(self);
        }
    }

    @Inject(method = "handleNeighborChanged", at = @At("HEAD"), cancellable = true)
    private void cancelNeighborChanged(Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving,
                                       CallbackInfo ci) {
        if (CancelBlockUpdate.isNoUpdate(level, pos, (BlockState) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "updateNeighbourShapes(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;I)V", at = @At("HEAD"), cancellable = true)
    private void cancelUpdateNeighbourShapes(LevelAccessor level, BlockPos pos, int flags, CallbackInfo ci) {
        if (CancelBlockUpdate.isNoUpdate(level, pos, (BlockState) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "updateIndirectNeighbourShapes(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;I)V", at = @At("HEAD"), cancellable = true)
    private void cancelUpdateIndirectNeighbourShapes(LevelAccessor level, BlockPos pos, int flags, CallbackInfo ci) {
        if (CancelBlockUpdate.isNoUpdate(level, pos, (BlockState) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void cancelScheduledTick(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (CancelBlockUpdate.isNoSchedule(level, pos, (BlockState) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "canSurvive", at = @At("HEAD"), cancellable = true)
    private void passCanSurvive(LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (CancelBlockUpdate.isNoPlaceLimit(level, pos, (BlockState) (Object) this)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "canBeReplaced(Lnet/minecraft/world/item/context/BlockPlaceContext;)Z", at = @At("HEAD"), cancellable = true)
    private void setCanBeReplaced(BlockPlaceContext context, CallbackInfoReturnable<Boolean> cir) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState self = (BlockState) (Object) this;
        BlockState previous = level.getBlockState(pos);
        if (!self.isAir() && !previous.getShape(level, pos).isEmpty()
          && CancelBlockUpdate.isNoReplace(level, pos, previous, self)) {
            cir.setReturnValue(false);
        }
    }
}
