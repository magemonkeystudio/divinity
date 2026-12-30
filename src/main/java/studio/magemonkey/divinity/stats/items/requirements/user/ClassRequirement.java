package studio.magemonkey.divinity.stats.items.requirements.user;

import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import studio.magemonkey.codex.config.api.ILangMsg;
import studio.magemonkey.codex.hooks.Hooks;
import studio.magemonkey.codex.util.DataUT;
import studio.magemonkey.codex.util.StringUT;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.Perms;
import studio.magemonkey.divinity.config.EngineCfg;
import studio.magemonkey.divinity.hooks.EHook;
import studio.magemonkey.divinity.hooks.HookClass;
import studio.magemonkey.divinity.hooks.external.FabledHook;
import studio.magemonkey.divinity.stats.items.ItemTags;
import studio.magemonkey.divinity.stats.items.requirements.ItemRequirements;
import studio.magemonkey.divinity.stats.items.requirements.api.DynamicUserRequirement;
import studio.magemonkey.divinity.utils.LoreUT;

import java.util.ArrayList;
import java.util.List;

public class ClassRequirement extends DynamicUserRequirement<String[]> {

    /**
     * Reads one item level of the class requirement. It is either the list "Warrior,Cleric"
     * or a section with "mode" and "classes".
     */
    @NotNull
    public static String[] readConfig(@NotNull ConfigurationSection cfg, @NotNull String path) {
        ConfigurationSection section = cfg.getConfigurationSection(path);
        if (section == null) {
            String raw = cfg.getString(path, "");
            return raw.isEmpty() ? new String[0] : raw.split(",");
        }
        try {
            List<?> raw = section.getList("classes");
            if (raw == null || raw.size() != section.getMapList("classes").size()) {
                throw new IllegalArgumentException("'classes' must be a list of classes");
            }
            return ClassConditions.fromConfig(section.getString("mode", "OR"), section.getMapList("classes"))
                    .encode();
        } catch (IllegalArgumentException e) {
            Divinity.getInstance().warn("Invalid class requirement at " + path + ": " + e.getMessage());
            return ClassConditions.invalid();
        }
    }

    @Nullable
    public static FabledHook getFabledHook() {
        Object hook = Divinity.getInstance().getHook(EHook.SKILL_API);
        if (!(hook instanceof FabledHook)) return null;
        FabledHook fabled = (FabledHook) hook;
        return fabled.isFabledLoaded() ? fabled : null;
    }

    public static boolean isExtended(@Nullable ItemStack item) {
        ClassRequirement requirement = ItemRequirements.getUserRequirement(ClassRequirement.class);
        if (requirement == null || item == null || item.getType().isAir()) return false;
        return ClassConditions.isExtended(requirement.getRaw(item));
    }

    /** Whether the extended class requirement of the item, if it has one, is met. */
    public static boolean allowsExtended(@Nullable Player player, @NotNull ItemStack item) {
        if (player == null || item.getType().isAir()) return true;
        ClassRequirement requirement = ItemRequirements.getUserRequirement(ClassRequirement.class);
        if (requirement == null) return true;
        String[] value = requirement.getRaw(item);
        return !ClassConditions.isExtended(value) || Hooks.isNPC(player)
                || player.hasPermission(requirement.getBypassPermission()) || requirement.canUse(player, value);
    }

    public ClassRequirement(
            @NotNull String name,
            @NotNull String format
    ) {
        super(
                "class",
                name,
                format,
                ItemTags.PLACEHOLDER_REQ_USER_CLASS,
                ItemTags.TAG_REQ_USER_CLASS,
                DataUT.STRING_ARRAY);

        // Legacy keys
        this.keys.add(NamespacedKey.fromString("prorpgitems:item_user_class"));
        this.keys.add(NamespacedKey.fromString("prorpgitems:qrpg_item_user_classclass"));
        this.keys.add(NamespacedKey.fromString("quantumrpg:qrpg_item_user_classclass"));
    }

    @Override
    @NotNull
    public Class<String[]> getParameterClass() {
        return String[].class;
    }

    @Override
    @NotNull
    public String getBypassPermission() {
        return Perms.BYPASS_REQ_USER_CLASS;
    }

    @Override
    public boolean canUse(@NotNull Player player, @Nullable String[] value) {
        if (ClassConditions.isExtended(value)) {
            FabledHook hook = getFabledHook();
            if (hook == null) return false;
            try {
                return ClassConditions.decode(value)
                        .matches(e -> hook.getClassLevel(player, e.name(), e.subclasses()));
            } catch (IllegalArgumentException e) {
                return false;
            }
        }

        HookClass classPlugin = EngineCfg.HOOK_PLAYER_CLASS_PLUGIN;
        if (classPlugin == null) return true;

        if (value == null || value.length == 0) return true;

        String playerClass = classPlugin.getClass(player);
        for (String reqClass : value) {
            if (playerClass.equalsIgnoreCase(reqClass)) {
                return true;
            }
        }
        return false;
    }

    @Override
    @NotNull
    public String formatValue(@NotNull ItemStack item, @NotNull String[] value) {
        if (value.length == 0 || value[0].isEmpty()) return "";
        if (ClassConditions.isExtended(value)) return formatExtended(value);

        String sep   = EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_SEPAR;
        String color = EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_COLOR;

        return LoreUT.getStrSeparated(value,
                sep,
                color,
                EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_MAX,
                EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_NEWLINE);
    }

    private String formatExtended(String[] value) {
        ClassConditions conditions;
        try {
            conditions = ClassConditions.decode(value);
        } catch (IllegalArgumentException e) {
            return StringUT.color(EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_INVALID);
        }
        String separator = conditions.getMode() == ClassConditions.Mode.AND
                ? EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_AND
                : EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_OR;
        List<String> result = new ArrayList<>();
        FabledHook hook = getFabledHook();
        for (ClassConditions.Entry e : conditions.getEntries()) {
            String levels = e.anyLevel() ? "" : (e.min() == e.max()
                    ? EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_SINGLE
                    : EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_RANGE)
                    .replace("%min%", String.valueOf(e.min()))
                    .replace("%max%", String.valueOf(e.max()));
            result.add(EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_ENTRY
                    .replace("%class%", hook == null ? e.name() : hook.getClassDisplayName(e.name()))
                    .replace("%level%", levels.isEmpty() ? "" : " " + levels)
                    .replace("%subclasses%",
                            e.subclasses() ? EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_SUBCLASSES : ""));
        }
        return StringUT.color(LoreUT.getStrSeparated(result.toArray(new String[0]), separator,
                EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_COLOR,
                EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_MAX,
                EngineCfg.LORE_STYLE_REQ_USER_CLASS_FORMAT_NEWLINE));
    }

    @Override
    @NotNull
    public ILangMsg getDenyMessage(@NotNull Player p, @NotNull ItemStack src) {
        return Divinity.getInstance().lang().Module_Item_Interact_Error_Class;
    }
}
