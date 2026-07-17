package phoupraw.mcmod.cancelblockupdate.common;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.slf4j.Logger;
import phoupraw.mcmod.cancelblockupdate.common.config.CBURule;
import phoupraw.mcmod.cancelblockupdate.common.config.CBUState;
import phoupraw.mcmod.cancelblockupdate.common.constant.CBUBlockTags;
import phoupraw.mcmod.cancelblockupdate.common.constant.CBUFluidTags;

public final class CancelBlockUpdate {
    public static final String MOD_ID = "cancelblockupdate";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static boolean isEnabled(LevelReader world) {
        return world instanceof ServerLevel serverLevel && CBUState.get(serverLevel).global(serverLevel, CBURule.MAIN);
    }

    public static boolean isNoUpdate(LevelReader world, BlockPos pos, BlockState state) {
        return world instanceof ServerLevel serverLevel
          && CBUState.get(serverLevel).effective(serverLevel, pos, CBURule.NO_BLOCK_UPDATE)
          && !state.is(CBUBlockTags.UPDATE);
    }

    public static boolean isNoSchedule(LevelReader world, BlockPos pos, BlockState state) {
        return world instanceof ServerLevel serverLevel
          && CBUState.get(serverLevel).effective(serverLevel, pos, CBURule.NO_BLOCK_SCHEDULE)
          && !state.is(CBUBlockTags.SCHEDULE);
    }

    public static boolean isNoSchedule(LevelReader world, BlockPos pos, FluidState state) {
        return world instanceof ServerLevel serverLevel
          && CBUState.get(serverLevel).effective(serverLevel, pos, CBURule.NO_FLUID_SCHEDULE)
          && !state.is(CBUFluidTags.SCHEDULE);
    }

    public static boolean isNoPlaceLimit(LevelReader world, BlockPos pos, BlockState state) {
        return world instanceof ServerLevel serverLevel
          && CBUState.get(serverLevel).effective(serverLevel, pos, CBURule.NO_PLACE_LIMIT)
          && !state.is(CBUBlockTags.LIMIT_PLACE);
    }

    public static boolean isNoReplace(Level world, BlockPos pos, BlockState previous, BlockState next) {
        return world instanceof ServerLevel serverLevel
          && CBUState.get(serverLevel).effective(serverLevel, pos, CBURule.NO_REPLACE)
          && !previous.is(CBUBlockTags.REPLACED)
          && !next.is(CBUBlockTags.REPLACING);
    }

    private CancelBlockUpdate() {
    }
}
