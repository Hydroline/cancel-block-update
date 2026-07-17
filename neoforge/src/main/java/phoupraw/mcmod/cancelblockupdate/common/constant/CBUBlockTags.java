package phoupraw.mcmod.cancelblockupdate.common.constant;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import phoupraw.mcmod.cancelblockupdate.common.CancelBlockUpdate;

public final class CBUBlockTags {
    public static final TagKey<Block> UPDATE = of("update");
    public static final TagKey<Block> SCHEDULE = of("schedule");
    public static final TagKey<Block> LIMIT_PLACE = of("limit_place");
    public static final TagKey<Block> REPLACING = of("replacing");
    public static final TagKey<Block> REPLACED = of("replaced");

    private static TagKey<Block> of(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(CancelBlockUpdate.MOD_ID, path));
    }

    private CBUBlockTags() {
    }
}
