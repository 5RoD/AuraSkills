package dev.aurelium.auraskills.common.skill;

import dev.aurelium.auraskills.common.util.data.OptionProvider;

import java.util.Map;

public class SkillOptions extends OptionProvider {

    private final Boolean cachedEnabled;
    private final Integer cachedMaxLevel;
    private final Boolean cachedCheckMultiplierPermissions;

    public SkillOptions(Map<String, Object> optionMap) {
        super(optionMap);
        Object en = optionMap.get("enabled");
        this.cachedEnabled = en instanceof Boolean b ? b : null;
        Object ml = optionMap.get("max_level");
        this.cachedMaxLevel = ml instanceof Integer i ? i : null;
        Object cmp = optionMap.get("check_multiplier_permissions");
        this.cachedCheckMultiplierPermissions = cmp instanceof Boolean b ? b : null;
    }

    public boolean enabled() {
        return cachedEnabled != null ? cachedEnabled : getBoolean("enabled");
    }

    public int maxLevel() {
        return cachedMaxLevel != null ? cachedMaxLevel : getInt("max_level");
    }

    public boolean checkMultiplierPermissions() {
        return cachedCheckMultiplierPermissions != null ? cachedCheckMultiplierPermissions : getBoolean("check_multiplier_permissions");
    }

}
