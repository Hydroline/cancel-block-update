package phoupraw.mcmod.cancelblockupdate.common.config;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import phoupraw.mcmod.cancelblockupdate.common.CancelBlockUpdate;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class CBUState extends SavedData {
    public static final String STORAGE_KEY = CancelBlockUpdate.MOD_ID + "_state";
    public static final GameRules.Key<GameRules.BooleanValue> RULE_OFF = GameRules.register(
      CancelBlockUpdate.MOD_ID + ":off", GameRules.Category.UPDATES, GameRules.BooleanValue.create(false));
    public static final GameRules.Key<GameRules.BooleanValue> RULE_REPLACE = GameRules.register(
      CancelBlockUpdate.MOD_ID + ":replace", GameRules.Category.UPDATES, GameRules.BooleanValue.create(false));
    public static final SavedData.Factory<CBUState> TYPE = new SavedData.Factory<>(CBUState::new, CBUState::fromTag, null);
    private static final String REGIONS_KEY = "Regions";

    /** Loads this class early so the gamerules are registered before worlds are created. */
    public static void initializeGameRules() {
    }

    private final EnumMap<CBURule, Boolean> globalRules = new EnumMap<>(CBURule.class);
    private final Map<String, Region> regions = new LinkedHashMap<>();

    public CBUState() {
        globalRules.put(CBURule.MAIN, true);
        for (CBURule rule : CBURule.REGION_RULES) {
            globalRules.put(rule, false);
        }
    }

    public static CBUState get(ServerLevel world) {
        ServerLevel overworld = world.getServer().overworld();
        return overworld.getDataStorage().computeIfAbsent(TYPE, STORAGE_KEY);
    }

    private static CBUState fromTag(CompoundTag tag, HolderLookup.Provider provider) {
        CBUState state = new CBUState();
        for (CBURule rule : CBURule.values()) {
            String key = "Global_" + rule.nameForCommand();
            if (tag.contains(key)) {
                state.globalRules.put(rule, tag.getBoolean(key));
            }
        }

        ListTag regionList = tag.getList(REGIONS_KEY, Tag.TAG_COMPOUND);
        for (Tag element : regionList) {
            if (element instanceof CompoundTag regionTag) {
                Region region = Region.fromTag(regionTag);
                if (region != null) {
                    state.regions.put(region.name(), region);
                }
            }
        }
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("Version", 1);
        for (Map.Entry<CBURule, Boolean> entry : globalRules.entrySet()) {
            tag.putBoolean("Global_" + entry.getKey().nameForCommand(), entry.getValue());
        }

        ListTag regionList = new ListTag();
        for (Region region : regions.values()) {
            regionList.add(region.toTag());
        }
        tag.put(REGIONS_KEY, regionList);
        return tag;
    }

    public boolean global(CBURule rule) {
        return globalRules.getOrDefault(rule, false);
    }

    public boolean global(ServerLevel world, CBURule rule) {
        if (rule == CBURule.MAIN) {
            return !world.getGameRules().getBoolean(RULE_OFF);
        }
        if (rule == CBURule.NO_REPLACE) {
            return !world.getGameRules().getBoolean(RULE_REPLACE);
        }
        return global(rule);
    }

    public void setGlobal(CBURule rule, boolean value) {
        globalRules.put(rule, value);
        setDirty();
    }

    public void setGlobal(ServerLevel world, CBURule rule, boolean value) {
        if (rule == CBURule.MAIN) {
            world.getGameRules().getRule(RULE_OFF).set(!value, world.getServer());
        } else if (rule == CBURule.NO_REPLACE) {
            world.getGameRules().getRule(RULE_REPLACE).set(!value, world.getServer());
        } else {
            setGlobal(rule, value);
        }
    }

    public boolean effective(ServerLevel world, BlockPos pos, CBURule rule) {
        if (rule == CBURule.MAIN) {
            return global(world, CBURule.MAIN);
        }
        if (!global(world, CBURule.MAIN)) {
            return false;
        }

        Region region = find(world, pos);
        if (region != null) {
            Boolean localValue = region.rule(rule);
            if (localValue != null) {
                return localValue;
            }
        }
        return global(rule);
    }

    public Region find(ServerLevel world, BlockPos pos) {
        String dimension = world.dimension().location().toString();
        for (Region region : regions.values()) {
            if (region.dimension().equals(dimension) && region.contains(pos)) {
                return region;
            }
        }
        return null;
    }

    public Collection<Region> regions() {
        return Collections.unmodifiableCollection(regions.values());
    }

    public Region region(String name) {
        return regions.get(name);
    }

    public boolean addRegion(Region region) {
        if (regions.containsKey(region.name())) {
            return false;
        }
        for (Region existing : regions.values()) {
            if (existing.overlaps(region)) {
                return false;
            }
        }
        regions.put(region.name(), region);
        setDirty();
        return true;
    }

    public boolean removeRegion(String name) {
        if (regions.remove(name) == null) {
            return false;
        }
        setDirty();
        return true;
    }

    public boolean redefineRegion(String name, Region replacement) {
        if (!regions.containsKey(name)) {
            return false;
        }
        for (Region existing : regions.values()) {
            if (!existing.name().equals(name) && existing.overlaps(replacement)) {
                return false;
            }
        }
        regions.put(name, replacement);
        setDirty();
        return true;
    }

    public boolean setRegionRule(String name, CBURule rule, Boolean value) {
        Region region = regions.get(name);
        if (region == null || !rule.isRegionRule()) {
            return false;
        }
        region.setRule(rule, value);
        setDirty();
        return true;
    }

    public static final class Region {
        private final String name;
        private final String dimension;
        private final int minX;
        private final int minY;
        private final int minZ;
        private final int maxX;
        private final int maxY;
        private final int maxZ;
        private final EnumMap<CBURule, Boolean> rules = new EnumMap<>(CBURule.class);

        private Region(String name, String dimension, BlockPos first, BlockPos second, boolean freezeByDefault) {
            this.name = name;
            this.dimension = dimension;
            this.minX = Math.min(first.getX(), second.getX());
            this.minY = Math.min(first.getY(), second.getY());
            this.minZ = Math.min(first.getZ(), second.getZ());
            this.maxX = Math.max(first.getX(), second.getX());
            this.maxY = Math.max(first.getY(), second.getY());
            this.maxZ = Math.max(first.getZ(), second.getZ());
            for (CBURule rule : CBURule.REGION_RULES) {
                rules.put(rule, freezeByDefault ? true : null);
            }
        }

        public static Region frozen(String name, String dimension, BlockPos first, BlockPos second) {
            return new Region(name, dimension, first, second, true);
        }

        public Region resized(BlockPos first, BlockPos second) {
            Region replacement = new Region(name, dimension, first, second, false);
            replacement.rules.putAll(rules);
            return replacement;
        }

        private static Region fromTag(CompoundTag tag) {
            if (!tag.contains("Name") || !tag.contains("Dimension")) {
                return null;
            }
            BlockPos first = new BlockPos(tag.getInt("MinX"), tag.getInt("MinY"), tag.getInt("MinZ"));
            BlockPos second = new BlockPos(tag.getInt("MaxX"), tag.getInt("MaxY"), tag.getInt("MaxZ"));
            Region region = new Region(tag.getString("Name"), tag.getString("Dimension"), first, second, true);
            for (CBURule rule : CBURule.REGION_RULES) {
                String key = "Rule_" + rule.nameForCommand();
                if (tag.contains(key)) {
                    byte value = tag.getByte(key);
                    region.rules.put(rule, value < 0 ? null : value != 0);
                }
            }
            return region;
        }

        private CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Name", name);
            tag.putString("Dimension", dimension);
            tag.putInt("MinX", minX);
            tag.putInt("MinY", minY);
            tag.putInt("MinZ", minZ);
            tag.putInt("MaxX", maxX);
            tag.putInt("MaxY", maxY);
            tag.putInt("MaxZ", maxZ);
            for (CBURule rule : CBURule.REGION_RULES) {
                Boolean value = rules.get(rule);
                tag.putByte("Rule_" + rule.nameForCommand(), value == null ? (byte) -1 : (byte) (value ? 1 : 0));
            }
            return tag;
        }

        public String name() { return name; }
        public String dimension() { return dimension; }
        public int minX() { return minX; }
        public int minY() { return minY; }
        public int minZ() { return minZ; }
        public int maxX() { return maxX; }
        public int maxY() { return maxY; }
        public int maxZ() { return maxZ; }
        public Boolean rule(CBURule rule) { return rules.get(rule); }
        public void setRule(CBURule rule, Boolean value) { rules.put(rule, value); }

        public boolean contains(BlockPos pos) {
            return pos.getX() >= minX && pos.getX() <= maxX
              && pos.getY() >= minY && pos.getY() <= maxY
              && pos.getZ() >= minZ && pos.getZ() <= maxZ;
        }

        public boolean overlaps(Region other) {
            return dimension.equals(other.dimension)
              && minX <= other.maxX && maxX >= other.minX
              && minY <= other.maxY && maxY >= other.minY
              && minZ <= other.maxZ && maxZ >= other.minZ;
        }
    }
}
