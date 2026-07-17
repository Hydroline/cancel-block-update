package phoupraw.mcmod.cancelblockupdate.common.config;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public enum CBURule {
    MAIN("main", false),
    NO_BLOCK_UPDATE("no-block-update", true),
    NO_BLOCK_SCHEDULE("no-block-schedule", true),
    NO_FLUID_SCHEDULE("no-fluid-schedule", true),
    NO_PLACE_LIMIT("no-place-limit", true),
    NO_REPLACE("no-replace", true);

    public static final List<CBURule> REGION_RULES = Arrays.stream(values())
      .filter(rule -> rule != MAIN)
      .toList();

    private final String name;
    private final boolean regionRule;

    CBURule(String name, boolean regionRule) {
        this.name = name;
        this.regionRule = regionRule;
    }

    public String nameForCommand() {
        return name;
    }

    public boolean isRegionRule() {
        return regionRule;
    }

    public static Optional<CBURule> fromName(String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(rule -> rule.name.equals(normalized)).findFirst();
    }
}
