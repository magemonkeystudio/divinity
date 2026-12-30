package studio.magemonkey.divinity.config;

import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import studio.magemonkey.codex.api.items.ItemType;
import studio.magemonkey.codex.config.api.IConfigTemplate;
import studio.magemonkey.codex.config.api.JYML;
import studio.magemonkey.codex.util.StringUT;
import studio.magemonkey.codex.util.actions.ActionManipulator;
import studio.magemonkey.codex.util.constants.JStrings;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.stats.items.ItemStats;
import studio.magemonkey.divinity.stats.items.AttributeBindings;
import studio.magemonkey.divinity.stats.items.attributes.api.CustomStat;
import studio.magemonkey.divinity.manager.EntityManager;
import studio.magemonkey.divinity.stats.EntityStats;
import org.bukkit.Bukkit;
import studio.magemonkey.divinity.stats.items.api.DuplicableItemLoreStat;
import studio.magemonkey.divinity.stats.items.attributes.*;
import studio.magemonkey.divinity.stats.items.attributes.api.SimpleStat;
import studio.magemonkey.divinity.stats.items.attributes.api.StatSign;
import studio.magemonkey.divinity.stats.items.attributes.api.TypedStat;
import studio.magemonkey.divinity.stats.items.attributes.stats.BleedStat;
import studio.magemonkey.divinity.stats.items.attributes.stats.DurabilityStat;
import studio.magemonkey.divinity.stats.tiers.Tier;
import studio.magemonkey.divinity.types.ItemGroup;
import studio.magemonkey.divinity.types.ItemSubType;

import java.util.*;

public class Config extends IConfigTemplate {

    public Config(@NotNull Divinity plugin) {
        super(plugin);
    }

    private static Map<String, Tier>        TIERS_MAP;
    private static Map<String, ItemSubType> ITEM_SUB_TYPES;

    @Override
    public void load() {
        String path = "tiers.";
        Config.TIERS_MAP = new LinkedHashMap<>();
        for (String tierId : cfg.getSection("tiers")) {
            String path2     = "tiers." + tierId + ".";
            String tierColor = cfg.getString(path2 + "color", "&f");
            String tierName  = cfg.getString(path2 + "name", tierId);

            Tier tier = new Tier(tierId, tierName, tierColor);
            TIERS_MAP.put(tier.getId(), tier);
        }


        for (ItemGroup itemGroup : ItemGroup.values()) {
            path = "item-groups." + itemGroup.name() + ".";

            itemGroup.setName(cfg.getString(path + "name", itemGroup.name()));
            itemGroup.setMaterials(cfg.getStringSet(path + "materials"));
        }


        ITEM_SUB_TYPES = new HashMap<>();
        for (String typeId : cfg.getSection("item-sub-types")) {
            path = "item-sub-types." + typeId + ".";
            String name = cfg.getString(path + "name", typeId);

            ItemSubType ist = new ItemSubType(typeId, name, cfg.getStringSet(path + "materials"));
            ITEM_SUB_TYPES.put(ist.getId(), ist);
        }
    }

    public void setupAttributes() {
        this.setupDamages();
        this.setupDefense();
        this.setupStats();
        this.setupCustomStats();
        this.setupHand();
        this.setupAmmo();
        this.setupSockets();
    }

    private void setupDamages() {
        JYML cfg;
        try {
            cfg = JYML.loadOrExtract(plugin, "/item_stats/damage.yml");
        } catch (InvalidConfigurationException e) {
            this.plugin.error("Failed to load damage config (" + this.plugin.getName()
                    + "/item_stats/damage.yml): Configuration error");
            e.printStackTrace();
            return;
        }

        for (String dmgId : cfg.getSection("")) {
            if (DuplicableItemLoreStat.endsWithDigit(dmgId)) {
                plugin.error("Invalid damage type id '" + dmgId + "': ids must not end with a digit, so it was not loaded. Rename it; items that already use the old id are not migrated.");
                continue;
            }
            String path = dmgId + ".";

            int               dmgPriority = cfg.getInt(path + "priority");
            String            dmgName     = StringUT.color(cfg.getString(path + "name", dmgId));
            String            dmgFormat   = StringUT.color(cfg.getString(path + "format", "%name%: &f%value%"));
            ActionManipulator dmgActions  = new ActionManipulator(plugin, cfg, path + "on-hit-actions");

            Set<String> dmgCauses = new HashSet<>();
            for (String sName : cfg.getStringList(path + "attached-damage-causes")) {
                dmgCauses.add(sName.toUpperCase());
            }

            Map<String, Double> dmgBiomeMod = new HashMap<>();
            for (String sName : cfg.getSection(path + "biome-damage-modifier")) {
                double bMod = cfg.getDouble(path + "biome-damage-modifier." + sName);
                dmgBiomeMod.put(sName.toUpperCase(), bMod);
            }

            Map<String, Double> dmgEntityMod = new HashMap<>();
            for (String eType : cfg.getSection(path + "entity-type-modifier")) {
                double dMod = cfg.getDouble(path + "entity-type-modifier." + eType);
                dmgEntityMod.put(eType.toUpperCase(), dMod);
            }

            Map<String, Double> mythicFactionMod = new HashMap<>();
            for (String eType : cfg.getSection(path + "mythic-mob-faction-modifier")) {
                double dMod = cfg.getDouble(path + "mythic-mob-faction-modifier." + eType);
                mythicFactionMod.put(eType.toLowerCase(), dMod);
            }

            DamageAttribute damageAttribute = new DamageAttribute(
                    dmgId,
                    dmgName,
                    dmgFormat,
                    dmgPriority,
                    dmgActions,
                    dmgCauses,
                    dmgBiomeMod,
                    dmgEntityMod,
                    mythicFactionMod
            );

            damageAttribute.setSigns(loadSigns(cfg, path, "-min"), loadSigns(cfg, path, "-max"));

            // Optional, and only used on Minecraft 1.20.4 and newer
            damageAttribute.setAttachedDamageTypes(cfg.getStringList(path + "attached-damage-types"));

            ItemStats.registerDamage(damageAttribute);
        }
        cfg.saveChanges();
    }

    private void setupDefense() {
        JYML cfg;
        try {
            cfg = JYML.loadOrExtract(plugin, "/item_stats/defense.yml");
        } catch (InvalidConfigurationException e) {
            this.plugin.error("Failed to load defense config (" + this.plugin.getName()
                    + "/item_stats/defense.yml): Configuration error");
            e.printStackTrace();
            return;
        }

        for (String defId : cfg.getSection("")) {
            if (DuplicableItemLoreStat.endsWithDigit(defId)) {
                plugin.error("Invalid defense type id '" + defId + "': ids must not end with a digit, so it was not loaded. Rename it; items that already use the old id are not migrated.");
                continue;
            }
            String path = defId + ".";

            cfg.addMissing(path + "protection-factor", 0.25D);
            cfg.saveChanges();

            int    defPriority = cfg.getInt(path + "priority");
            String defFormat   = StringUT.color(cfg.getString(path + "format", "&6▸ %name%: &f%value%"));
            String defName     = StringUT.color(cfg.getString(path + "name", defId));

            Set<String> defDamages = new HashSet<>();
            for (String s : cfg.getStringList(path + "block-damage-types")) {
                defDamages.add(s.toLowerCase());
            }
            double defProtFactor = cfg.getDouble(path + "protection-factor", 0.25D);

            DefenseAttribute defenseAttribute = new DefenseAttribute(
                    defId,
                    defName,
                    defFormat,
                    defPriority,
                    defDamages,
                    defProtFactor);

            defenseAttribute.setSigns(loadSigns(cfg, path, ""));
            ItemStats.registerDefense(defenseAttribute);
        }
        cfg.saveChanges();
    }

    private void setupStats() {
        JYML cfg;
        try {
            cfg = JYML.loadOrExtract(plugin, "/item_stats/stats.yml");
        } catch (InvalidConfigurationException e) {
            this.plugin.error("Failed to load stats config (" + this.plugin.getName()
                    + "/item_stats/stats.yml): Configuration error");
            e.printStackTrace();
            return;
        }

        cfg.addMissing("ARMOR_TOUGHNESS.enabled", true);
        cfg.addMissing("ARMOR_TOUGHNESS.name", "Armor Toughness");
        cfg.addMissing("ARMOR_TOUGHNESS.format", "&9▸ %name%: &f%value% %condition%");
        cfg.addMissing("ARMOR_TOUGHNESS.capacity", 100.0);
        cfg.save();

        for (SimpleStat.Type statType : TypedStat.Type.values()) {
            String path2 = statType.name() + ".";
            StatSign signs = statType != TypedStat.Type.DURABILITY && cfg.isConfigurationSection(statType.name())
                    ? loadSigns(cfg, path2, "") : StatSign.DEFAULT;
            if (!cfg.getBoolean(path2 + "enabled")) {
                continue;
            }

            String statName   = StringUT.color(cfg.getString(path2 + "name", statType.name()));
            String statFormat = StringUT.color(cfg.getString(path2 + "format", "&a▸ %name%: &f%value%"));
            double statCap    = cfg.getDouble(path2 + "capacity", -1D);

            TypedStat stat;
            if (statType == TypedStat.Type.DURABILITY) {
                stat = new DurabilityStat(statName, statFormat, statCap);
            } else if (statType == TypedStat.Type.BLEED_RATE) {
                String  formula  = cfg.getString(path2 + "settings.damage", "%damage% * 0.5");
                boolean ofMax    = cfg.getBoolean(path2 + "settings.of-max-health");
                double  duration = cfg.getDouble(path2 + "settings.duration", 10);
                String          typeName = cfg.getString(path2 + "settings.damage-type");
                DamageAttribute type     = typeName == null ? null : ItemStats.getDamageById(typeName);
                if (typeName != null && type == null) {
                    this.plugin.warn("Unknown damage type '" + typeName + "' for " + statType.name()
                            + " in stats.yml. Bleeding will have no damage type of its own.");
                }
                String dmgType = type == null ? null : type.getId();
                stat = new BleedStat(statName, statFormat, statCap, formula, ofMax, duration, dmgType);
            } else {
                stat = new SimpleStat(statType, statName, statFormat, statCap);
            }

            if (stat instanceof SimpleStat) ((SimpleStat) stat).setSigns(signs);
            ItemStats.registerStat(stat);
        }
        cfg.saveChanges();
    }

    private StatSign loadSigns(JYML cfg, String path, String suffix) {
        String positive = path + "sign.positive" + suffix;
        String negative = path + "sign.negative" + suffix;
        cfg.addMissing(positive, "default");
        cfg.addMissing(negative, "default");
        return new StatSign(StringUT.color(cfg.getString(positive, "default")),
                StringUT.color(cfg.getString(negative, "default")));
    }

    private void setupCustomStats() {
        java.io.File dir = new java.io.File(plugin.getDataFolder(), "item_stats_custom");
        dir.mkdirs();
        java.io.File[] files = dir.listFiles((d, n) -> n.endsWith(".yml"));
        if (files == null) return;
        if (files.length == 0) {
            try {
                JYML.loadOrExtract(plugin, "/item_stats_custom/defaultgroup.yml");
            } catch (InvalidConfigurationException e) {
                plugin.warn("Failed to load default custom stats: defaultgroup.yml");
                e.printStackTrace();
            }
            files = dir.listFiles((d, n) -> n.endsWith(".yml"));
            if (files == null) return;
        }
        Arrays.sort(files);
        for (java.io.File file : files) {
            String group = file.getName().substring(0, file.getName().length()-4).toLowerCase(Locale.ROOT);
            if (!group.matches("[a-z0-9_]+")) continue;
            JYML y;
            try { y = new JYML(file); y.load(file); } catch (Exception e) { plugin.warn("Invalid custom stats: " + file.getName()); continue; }
            ItemStats.registerCustomGroup(group, y.getString("group-name", "&e" + group));
            for (String key : y.getKeys(false)) {
                if (!key.equals("group-name")) {
                    if (y.isConfigurationSection(key)) {
                        y.addMissing(key + ".attribute", "");
                        y.addMissing(key + ".sign.positive", "default");
                        y.addMissing(key + ".sign.negative", "default");
                    }
                    registerCustomStat(group, key, y);
                }
            }
            y.saveChanges();
        }
    }

    private void registerCustomStat(String group, String key, org.bukkit.configuration.ConfigurationSection y) {
        String id = "custom_" + key.toLowerCase(Locale.ROOT);
        if (DuplicableItemLoreStat.endsWithDigit(id)) {
            plugin.error("Invalid custom stat id '" + id + "': ids must not end with a digit, so it was not loaded. Rename it; items that already use the old id are not migrated.");
            return;
        }
        if (!id.matches("[a-z0-9_]+") || ItemStats.getCustomStat(id) != null || !y.getBoolean(key+".enabled", true)) return;
        CustomStat stat = new CustomStat(id,
                y.getString(key+".name", key), y.getString(key+".format", "&f%name% %value%"),
                y.getDouble(key+".capacity", -1), y.getBoolean(key+".percent", false), y.getBoolean(key+".can-be-negative", true),
                StringUT.color(y.getString(key+".sign.positive", "default")),
                StringUT.color(y.getString(key+".sign.negative", "default")));
        try {
            stat.setAttribute(AttributeBindings.normalize(y.getString(key + ".attribute", "")));
        } catch (IllegalArgumentException e) {
            plugin.warn("Invalid attribute binding for " + id + ": " + e.getMessage());
        }
        ItemStats.registerCustom(group, stat);
    }

    public void createCustomGroup(String group) {
        java.io.File dir = new java.io.File(plugin.getDataFolder(), "item_stats_custom");
        java.io.File file = new java.io.File(dir, group + ".yml");
        if (!group.matches("[a-z0-9_]+") || ItemStats.getCustomGroups().containsKey(group) || file.exists())
            throw new IllegalArgumentException();
        JYML cfg;
        try {
            cfg = new JYML(file);
        } catch (InvalidConfigurationException e) {
            throw new IllegalArgumentException(e);
        }
        String displayName = "&e" + group;
        cfg.set("group-name", displayName);
        cfg.save();
        if (!file.isFile()) throw new IllegalArgumentException();
        ItemStats.registerCustomGroup(group, displayName);
    }

    public void createCustomStat(String group, String key, String displayName) {
        if (!group.matches("[a-z0-9_]+") || !key.matches("[a-z0-9_]+") || !ItemStats.getCustomGroups().containsKey(group)
                || DuplicableItemLoreStat.endsWithDigit(key)
                || ItemStats.getAttribute("custom_" + key) != null) throw new IllegalArgumentException();
        java.io.File dir = new java.io.File(plugin.getDataFolder(), "item_stats_custom");
        java.io.File[] files = dir.listFiles((d, n) -> n.endsWith(".yml"));
        if (files == null) throw new IllegalArgumentException();
        java.io.File target = null;
        for (java.io.File file : files) {
            org.bukkit.configuration.file.YamlConfiguration existing = new org.bukkit.configuration.file.YamlConfiguration();
            try { existing.load(file); } catch (Exception e) { throw new IllegalArgumentException(e); }
            for (String id : existing.getKeys(false)) if (id.equalsIgnoreCase(key)) throw new IllegalArgumentException();
            if (file.getName().equalsIgnoreCase(group + ".yml")) target = file;
        }
        if (target == null) throw new IllegalArgumentException();
        JYML cfg;
        try {
            cfg = new JYML(target);
            cfg.load(target);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
        cfg.set(key + ".enabled", true);
        cfg.set(key + ".name", displayName);
        cfg.set(key + ".format", "&f%name% %value%");
        cfg.set(key + ".capacity", -1);
        cfg.set(key + ".percent", false);
        cfg.set(key + ".can-be-negative", true);
        cfg.set(key + ".attribute", "");
        cfg.set(key + ".sign.positive", "default");
        cfg.set(key + ".sign.negative", "default");
        cfg.save();
        registerCustomStat(group, key, cfg);
    }

    /** Binding belongs to the global custom stat definition, not to an individual generator. */
    public void setCustomAttribute(String id, String attribute) {
        if (!(ItemStats.getCustomStat(id) instanceof CustomStat)) throw new IllegalArgumentException(id);
        CustomStat stat = (CustomStat) ItemStats.getCustomStat(id);
        String target = AttributeBindings.normalize(attribute);
        for (Map.Entry<String, List<TypedStat>> group : ItemStats.getCustomGroups().entrySet()) {
            if (!group.getValue().contains(stat)) continue;
            java.io.File[] files = new java.io.File(plugin.getDataFolder(), "item_stats_custom")
                    .listFiles((dir, name) -> name.equalsIgnoreCase(group.getKey() + ".yml"));
            if (files == null || files.length != 1) throw new IllegalArgumentException(id);
            try {
                JYML y = new JYML(files[0]);
                y.load(files[0]);
                for (String key : y.getKeys(false)) {
                    if (!("custom_" + key).equalsIgnoreCase(id)) continue;
                    y.set(key + ".attribute", target);
                    y.save();
                    AttributeBindings.change(stat, target);
                    for (var player : Bukkit.getOnlinePlayers()) {
                        EntityManager.refreshBoundEquipment(player);
                        EntityStats.get(player).updateAll();
                    }
                    return;
                }
            } catch (Exception e) {
                throw new IllegalArgumentException("Could not update " + id, e);
            }
        }
        throw new IllegalArgumentException("Unknown custom stat: " + id);
    }

    private void setupHand() {
        JYML cfg;
        try {
            cfg = JYML.loadOrExtract(plugin, "/item_stats/hand.yml");
        } catch (InvalidConfigurationException e) {
            this.plugin.error("Failed to load hand config (" + this.plugin.getName()
                    + "/item_stats/hand.yml): Configuration error");
            e.printStackTrace();
            return;
        }

        for (HandAttribute.Type handType : HandAttribute.Type.values()) {
            String path2 = handType.name() + ".";
            if (!cfg.getBoolean(path2 + "enabled")) {
                continue;
            }

            String handName   = StringUT.color(cfg.getString(path2 + "name", handType.name()));
            String handFormat = StringUT.color(cfg.getString(path2 + "format", "&7Hand: &f%name%"));

            HandAttribute hand = new HandAttribute(handType, handName, handFormat);
            ItemStats.registerHand(hand);
        }
    }

    private void setupAmmo() {
        JYML cfg;
        try {
            cfg = JYML.loadOrExtract(plugin, "/item_stats/ammo.yml");
        } catch (InvalidConfigurationException e) {
            this.plugin.error("Failed to load ammo config (" + this.plugin.getName()
                    + "/item_stats/ammo.yml): Configuration error");
            e.printStackTrace();
            return;
        }

        for (AmmoAttribute.Type ammoType : AmmoAttribute.Type.values()) {
            String path2 = ammoType.name() + ".";
            if (!cfg.getBoolean(path2 + "enabled")) {
                continue;
            }

            String ammoName   = StringUT.color(cfg.getString(path2 + "name", ammoType.name()));
            String ammoFormat = StringUT.color(cfg.getString(path2 + "format", "&7Ammo Type: &f%name%"));

            AmmoAttribute ammo = new AmmoAttribute(ammoType, ammoName, ammoFormat);
            ItemStats.registerAmmo(ammo);
        }
    }

    private void setupSockets() {
        JYML cfg;
        try {
            cfg = JYML.loadOrExtract(plugin, "/item_stats/sockets.yml");
        } catch (InvalidConfigurationException e) {
            this.plugin.error("Failed to load sockets config (" + this.plugin.getName()
                    + "/item_stats/sockets.yml): Configuration error");
            e.printStackTrace();
            return;
        }

        for (SocketAttribute.Type type : SocketAttribute.Type.values()) {
            String path = type.name() + ".";

            for (String catId : cfg.getSection(path + "categories")) {
                if (DuplicableItemLoreStat.endsWithDigit(catId)) {
                    plugin.error("Invalid socket category id '" + catId + "': ids must not end with a digit, so it was not loaded. Rename it; items that already use the old id are not migrated.");
                    continue;
                }
                String path2             = path + "categories." + catId + ".";
                String catTierId         = cfg.getString(path2 + "tier", JStrings.DEFAULT);
                String catName           = cfg.getString(path2 + "name", catId);
                String catFormatMain     = cfg.getString(path2 + "format.main", "%value%");
                String catFormatValEmpty = cfg.getString(path2 + "format.value.empty", "%TIER_COLOR%□ <%name%>");
                String catFormatValFill  = cfg.getString(path2 + "format.value.filled", "%TIER_COLOR%▣ &7%value%");

                Tier catTier = Config.getTier(catTierId);
                if (catTier == null) {
                    plugin.error("Invalid tier '" + catTierId + "' for Socket Attribute '" + catId + "' !");
                    continue;
                }

                SocketAttribute socket = new SocketAttribute(
                        type,

                        catId,
                        catName,
                        catFormatMain,

                        catTier,

                        catFormatValEmpty,
                        catFormatValFill);

                ItemStats.registerSocket(socket);
            }
        }
    }

    @Nullable
    public static Tier getTier(@NotNull String id) {
        return TIERS_MAP.get(id.toLowerCase());
    }

    @NotNull
    public static Collection<Tier> getTiers() {
        return TIERS_MAP.values();
    }

    @NotNull
    public static Set<String> getSubTypeIds() {
        return new HashSet<>(ITEM_SUB_TYPES.keySet());
    }

    @Nullable
    public static ItemSubType getSubTypeById(@NotNull String id) {
        return ITEM_SUB_TYPES.get(id.toLowerCase());
    }

    @Nullable
    public static ItemSubType getItemSubType(@NotNull ItemStack item) {
        return ITEM_SUB_TYPES.values().stream().filter(itemSubType -> itemSubType.isItemOfThis(item))
                .findFirst().orElse(null);
    }

    @Deprecated
    @Nullable
    public static ItemSubType getItemSubType(@NotNull Material material) {
        return getItemSubType(material.name());
    }

    @Nullable
    public static ItemSubType getItemSubType(@NotNull String mat) {
        return ITEM_SUB_TYPES.values().stream().filter(type -> type.isItemOfThis(mat)).findFirst().orElse(null);
    }

    @NotNull
    public static Set<ItemType> getAllRegisteredMaterials() {
        Set<ItemType> set = new HashSet<>();

        for (ItemGroup group : ItemGroup.values()) {
            set.addAll(group.getMaterials());
        }

        return set;
    }
}