package phoupraw.mcmod.cancelblockupdate.common.constant;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import phoupraw.mcmod.cancelblockupdate.common.CancelBlockUpdate;

public final class CBUFluidTags {
    public static final TagKey<Fluid> UPDATE = of("update");
    public static final TagKey<Fluid> SCHEDULE = of("schedule");

    private static TagKey<Fluid> of(String path) {
        return TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath(CancelBlockUpdate.MOD_ID, path));
    }

    private CBUFluidTags() {
    }
}
