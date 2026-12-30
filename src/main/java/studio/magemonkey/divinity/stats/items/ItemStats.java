package studio.magemonkey.divinity.stats.items;

import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import studio.magemonkey.codex.api.meta.NBTAttribute;
import studio.magemonkey.codex.compat.VersionManager;
import studio.magemonkey.codex.core.Version;
import studio.magemonkey.codex.modules.IModule;
import studio.magemonkey.codex.util.DataUT;
import studio.magemonkey.divinity.stats.items.requirements.user.ClassRequirement;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.config.EngineCfg;
import studio.magemonkey.divinity.modules.api.QModuleDrop;
import studio.magemonkey.divinity.stats.EntityStats;
import studio.magemonkey.divinity.stats.bonus.BonusCalculator;
import java.util.function.BiFunction;
import studio.magemonkey.divinity.stats.items.api.DuplicableItemLoreStat;
import studio.magemonkey.divinity.stats.items.api.DynamicStat;
import studio.magemonkey.divinity.stats.items.api.ItemLoreStat;
import studio.magemonkey.divinity.stats.items.attributes.*;
import studio.magemonkey.divinity.stats.items.attributes.SocketAttribute.Type;
import studio.magemonkey.divinity.stats.items.attributes.api.SimpleStat;
import studio.magemonkey.divinity.stats.items.attributes.api.TypedStat;
import studio.magemonkey.divinity.stats.items.attributes.stats.DurabilityStat;
import studio.magemonkey.divinity.utils.ItemUtils;

import java.util.*;

public class ItemStats {

    private static final Map<String, List<TypedStat>> CUSTOM_GROUPS = new LinkedHashMap<>();
    private static final Map<String, String> CUSTOM_GROUP_NAMES = new HashMap<>();
    public static String getCustomGroupName(String group) {
        return CUSTOM_GROUP_NAMES.getOrDefault(group, "&e" + group);
    }
    public static Map<String, List<TypedStat>> getCustomGroups() { return Collections.unmodifiableMap(CUSTOM_GROUPS); }
    public static void registerCustomGroup(String group, String displayName) {
        CUSTOM_GROUPS.computeIfAbsent(group, k -> new ArrayList<>());
        CUSTOM_GROUP_NAMES.put(group, displayName);
    }
    public static void registerCustom(String group, studio.magemonkey.divinity.stats.items.attributes.api.CustomStat stat) {
        CUSTOM_GROUPS.computeIfAbsent(group, k -> new ArrayList<>()).add(stat);
        registerAttribute(stat);
        AttributeBindings.register(stat);
    }
    public static TypedStat getCustomStat(String id) {
        if (id == null) return null;
        ItemLoreStat<?> stat = getAttribute(id.toLowerCase(Locale.ROOT));
        return stat instanceof studio.magemonkey.divinity.stats.items.attributes.api.CustomStat
                ? (studio.magemonkey.divinity.stats.items.attributes.api.CustomStat) stat : null;
    }
    public static Collection<TypedStat> getAllItemStats() {
        List<TypedStat> result = new ArrayList<>(getStats());
        CUSTOM_GROUPS.values().forEach(result::addAll);
        return result;
    }
    private static final Map<String, DamageAttribute>            DAMAGES          = new LinkedHashMap<>();
    private static final Map<String, DefenseAttribute>           DEFENSES         = new LinkedHashMap<>();
    private static final Map<SimpleStat.Type, TypedStat>         STATS            = new HashMap<>();
    private static final Map<AmmoAttribute.Type, AmmoAttribute>  AMMO             = new HashMap<>();
    private static final Map<HandAttribute.Type, HandAttribute>  HANDS            = new HashMap<>();
    private static final Map<Type, Map<String, SocketAttribute>> SOCKETS          = new HashMap<>();
    private static final Map<String, ItemLoreStat<?>>            ATTRIBUTES       = new HashMap<>();
    private static final Map<String, DuplicableItemLoreStat<?>>  MULTI_ATTRIBUTES = new HashMap<>();
    private static final Set<DynamicStat>                        DYNAMIC_STATS    = new HashSet<>();
    private static final Divinity                                plugin           = Divinity.getInstance();
    private static final List<NamespacedKey>                     KEY_ID           =
            List.of(new NamespacedKey(plugin, ItemTags.TAG_ITEM_ID),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "prorpgitems:" + ItemTags.TAG_ITEM_ID.toLowerCase())),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "prorpgitems:qrpg_" + ItemTags.TAG_ITEM_ID.toLowerCase())),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "quantumrpg:qrpg_" + ItemTags.TAG_ITEM_ID.toLowerCase())));
    private static final List<NamespacedKey>                     KEY_MODULE       =
            List.of(new NamespacedKey(plugin, ItemTags.TAG_ITEM_MODULE),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "prorpgitems:" + ItemTags.TAG_ITEM_MODULE.toLowerCase())),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "prorpgitems:qrpg_" + ItemTags.TAG_ITEM_MODULE.toLowerCase())),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "quantumrpg:qrpg_" + ItemTags.TAG_ITEM_MODULE.toLowerCase())));
    private static final List<NamespacedKey>                     KEY_LEVEL        =
            List.of(new NamespacedKey(plugin, ItemTags.TAG_ITEM_LEVEL),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "prorpgitems:" + ItemTags.TAG_ITEM_LEVEL.toLowerCase())),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "prorpgitems:qrpg_" + ItemTags.TAG_ITEM_LEVEL.toLowerCase())),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "quantumrpg:qrpg_" + ItemTags.TAG_ITEM_LEVEL.toLowerCase())));
    private static final List<NamespacedKey>                     KEY_SOCKET       =
            List.of(new NamespacedKey(plugin, ItemTags.TAG_ITEM_SOCKET_RATE),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "prorpgitems:" + ItemTags.TAG_ITEM_SOCKET_RATE.toLowerCase())),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "prorpgitems:qrpg_" + ItemTags.TAG_ITEM_SOCKET_RATE.toLowerCase())),
                    Objects.requireNonNull(NamespacedKey.fromString(
                            "quantumrpg:qrpg_" + ItemTags.TAG_ITEM_SOCKET_RATE.toLowerCase())));
    private static       DamageAttribute                         DAMAGE_DEFAULT;
    private static       DefenseAttribute                        DEFENSE_DEFAULT;

    private static final double DEFAULT_ATTACK_SPEED = 4D;

    // TODO Register logs

    public static void clear() {
        // What was worked out from these stats is no good to anyone once they are gone
        EntityStats.invalidateAllSnapshots();
        DAMAGES.clear();
        DEFENSES.clear();
        STATS.clear();
        DYNAMIC_STATS.removeIf(s -> s instanceof studio.magemonkey.divinity.stats.items.attributes.api.CustomStat);
        CUSTOM_GROUPS.clear();
        AttributeBindings.clear();
        CUSTOM_GROUP_NAMES.clear();
        AMMO.clear();
        HANDS.clear();
        SOCKETS.clear();
        ATTRIBUTES.clear();
        MULTI_ATTRIBUTES.clear();
        DAMAGE_DEFAULT = null;
        DEFENSE_DEFAULT = null;
    }

    public static void registerDamage(@NotNull DamageAttribute dmg) {
        EntityStats.invalidateAllSnapshots();
        DAMAGES.put(dmg.getId(), dmg);
        if (DAMAGE_DEFAULT == null || dmg.getPriority() >= DAMAGE_DEFAULT.getPriority()) {
            DAMAGE_DEFAULT = dmg;
        }
        // Put default damage at the end of list every time when new damage is added.
        else {
            DAMAGES.remove(DAMAGE_DEFAULT.getId());
            DAMAGES.put(DAMAGE_DEFAULT.getId(), DAMAGE_DEFAULT);
        }
        ItemStats.updateDefenseByDefault();
    }

    public static void registerDefense(@NotNull DefenseAttribute def) {
        EntityStats.invalidateAllSnapshots();
        DEFENSES.put(def.getId(), def);
        ItemStats.updateDefenseByDefault();
    }

    public static void registerStat(@NotNull TypedStat stat) {
        if (stat.getCapability() == 0) return; // TODO Log

        EntityStats.invalidateAllSnapshots();
        STATS.put(stat.getType(), stat);
    }

    public static void registerAmmo(@NotNull AmmoAttribute ammo) {
        AMMO.put(ammo.getType(), ammo);
    }


    public static void registerHand(@NotNull HandAttribute hand) {
        HANDS.put(hand.getType(), hand);
    }

    public static void registerDynamicStat(@NotNull DynamicStat stat) {
        DYNAMIC_STATS.add(stat);
    }

    public static Collection<DynamicStat> getDynamicStats() {
        return Collections.unmodifiableSet(DYNAMIC_STATS);
    }

    private static void updateDefenseByDefault() {
        if (DAMAGES.isEmpty()) return;

        for (DamageAttribute dmg : ItemStats.getDamages()) {
            Optional<DefenseAttribute> opt = ItemStats.getDefenses()
                    .stream()
                    .filter(def -> def.isBlockable(dmg))
                    .sorted((def1, def2) -> def2.getPriority() - def1.getPriority())
                    .findFirst();

            if (opt.isPresent()) {
                dmg.setAttachedDefense(opt.get());
                //System.out.println("Attached def: " + opt.get().getId() + " to " + dmg.getId() + " dmg");
            }
        }

        DEFENSE_DEFAULT = ItemStats.getDamageByDefault().getAttachedDefense();
    }

    @NotNull
    public static Collection<DamageAttribute> getDamages() {
        return DAMAGES.values();
    }

    @Nullable
    public static DamageAttribute getDamageById(@NotNull String id) {
        return DAMAGES.get(id.toLowerCase());
    }

    @Nullable
    public static DamageAttribute getDamageByCause(@NotNull DamageCause cause) {
        Optional<DamageAttribute> opt =
                ItemStats.getDamages().stream().filter(dmg -> dmg.isAttached(cause)).sorted((dmg1, dmg2) -> {
                    return dmg2.getPriority() - dmg1.getPriority();
                }).findFirst();

        return opt.isPresent() ? opt.get() : null;
    }

    /**
     * @param damageType the key of a vanilla damage type, such as {@code minecraft:freeze}
     * @return the damage attribute with the highest priority that this vanilla damage type is attached to, or
     * null if none is
     */
    @Nullable
    public static DamageAttribute getDamageByVanillaType(@NotNull String damageType) {
        return ItemStats.getDamages().stream()
                .filter(dmg -> dmg.isAttachedToDamageType(damageType))
                .min((dmg1, dmg2) -> dmg2.getPriority() - dmg1.getPriority())
                .orElse(null);
    }

    @NotNull
    public static DamageAttribute getDamageByDefault() {
        return DAMAGE_DEFAULT;
    }

    public static boolean hasDamage(@NotNull ItemStack item, @Nullable Player player) {
        return ItemStats.getDamages().stream().anyMatch(dmg -> ItemStats.hasDamage(item, player, dmg));
    }

    public static boolean hasDamage(@NotNull ItemStack item, @Nullable Player player, @NotNull String id) {
        DamageAttribute dmgType = getDamageById(id);
        if (dmgType == null) return false;

        return ItemStats.hasDamage(item, player, dmgType);
    }

    public static boolean hasDamage(@NotNull ItemStack item,
                                    @Nullable Player player,
                                    @NotNull DamageAttribute dmgType) {
        return dmgType.getTotal(item, player)[1] > 0;
    }

    public static double getDamageMinOrMax(@NotNull ItemStack item,
                                           @Nullable Player player,
                                           @NotNull String id,
                                           int index) {
        DamageAttribute dmgType = getDamageById(id);
        if (dmgType == null) return 0D;

        return dmgType.getTotal(item, player)[index];
    }

    @NotNull
    public static Collection<DefenseAttribute> getDefenses() {
        return DEFENSES.values();
    }

    @Nullable
    public static DefenseAttribute getDefenseById(@NotNull String id) {
        return DEFENSES.get(id.toLowerCase());
    }

    public static boolean hasDefense(@NotNull ItemStack item, @Nullable Player player, @NotNull String id) {
        DefenseAttribute defType = getDefenseById(id);
        if (defType == null) return false;

        return ItemStats.hasDefense(item, player, defType);
    }

    public static boolean hasDefense(@NotNull ItemStack item,
                                     @Nullable Player player,
                                     @NotNull DefenseAttribute defType) {
        return defType.getTotal(item, player) != 0;
    }

    @Nullable
    public static DefenseAttribute getDefenseByDefault() {
        return DEFENSE_DEFAULT;
    }

    public static double getDefense(@NotNull ItemStack item, @Nullable Player player, @NotNull String id) {
        DefenseAttribute defType = getDefenseById(id);
        if (defType == null) return 0D;

        return defType.getTotal(item, player);
    }

    @NotNull
    public static Collection<TypedStat> getStats() {
        return STATS.values();
    }

    @Nullable
    public static TypedStat getStat(@NotNull SimpleStat.Type type) {
        return STATS.get(type);
    }

    public static double getStat(@NotNull ItemStack item, @Nullable Player player, @NotNull SimpleStat.Type type) {
        return getStat(item, player, type, 0D);
    }

    public static double getStat(@NotNull ItemStack item,
                                 @Nullable Player player,
                                 @NotNull SimpleStat.Type type,
                                 double def) {
        TypedStat stat = getStat(type);
        if (stat instanceof SimpleStat) {
            return ((SimpleStat) stat).getTotal(item, player, def);
        }

        if (stat instanceof DurabilityStat) {
            double[] arr = ((DurabilityStat) stat).getEffective(item);
            return arr == null ? def : arr[0];
        }

        return def;
    }

    @SuppressWarnings({"unchecked"})
    @Nullable
    public static <T extends TypedStat> T getStat(@NotNull Class<T> clazz) {
        for (TypedStat stat : ItemStats.getStats()) {
            Class<? extends TypedStat> clazz2 = stat.getClass();
            if (clazz.isAssignableFrom(clazz2)) {
                return (T) stat;
            }
        }
        return null;
    }

    public static boolean hasStat(@NotNull ItemStack item, @Nullable Player player, @NotNull SimpleStat.Type type) {
        TypedStat stat = ItemStats.getStat(type);
        if (stat == null) return false;

        if (stat instanceof SimpleStat) {
            SimpleStat rs = (SimpleStat) stat;
            double     d  = rs.getTotal(item, player);
            return d != 0D;
        }
        if (stat instanceof DurabilityStat) {
            DurabilityStat rs  = (DurabilityStat) stat;
            double[]       arr = rs.getRaw(item);
            return arr != null && arr.length == 2;// && arr[0] != 0D;
        }

        return false;
    }

    // ----------------------------------------------------------------- //

    private static double minecraftValue(ItemStack item, Player player, NBTAttribute attribute,
                                         TypedStat.Type type, double fallback) {
        List<BiFunction<Boolean, Double, Double>> direct =
                AttributeBindings.itemBonuses(AttributeBindings.minecraftTarget(attribute), item, player);
        TypedStat stat = type == null ? null : getStat(type);
        List<BiFunction<Boolean, Double, Double>> original =
                stat instanceof SimpleStat ? ((SimpleStat) stat).get(item, player) : Collections.emptyList();
        if (direct.isEmpty()) {
            double value = original.isEmpty() ? 0D : BonusCalculator.SIMPLE_FULL.apply(0D, original);
            return value == 0D ? fallback : value;
        }
        List<BiFunction<Boolean, Double, Double>> combined = new ArrayList<>(original);
        combined.addAll(direct);
        // Same existing default for an absent native item stat, not a new damage formula.
        double base = original.isEmpty() ? fallback : 0D;
        return BonusCalculator.SIMPLE_FULL.apply(base, combined);
    }

    public static void updateVanillaAttributes(@NotNull ItemStack item, @Nullable Player player) {
        if (EngineCfg.VANILLA_ONLY_ITEM_STATS) return;

        boolean managed = AttributeBindings.needsRefresh(item);
        if (managed) {
            AttributeBindings.mark(item);
            DurabilityStat durability = getStat(DurabilityStat.class);
            if (durability != null) durability.refreshBinding(item);
        }

        if (!ClassRequirement.allowsExtended(player, item)
                || managed && player != null && !ItemUtils.canUse(item, player, false)) {
            removeAttributes(item);
            return;
        }
        // Previously bound items must also be reconciled when their binding disappears.
        if (managed) removeAttributes(item);

        addAttribute(item, player, NBTAttribute.MAX_HEALTH,
                minecraftValue(item, player, NBTAttribute.MAX_HEALTH, TypedStat.Type.MAX_HEALTH, 0));
        addAttribute(item, player, NBTAttribute.MOVEMENT_SPEED,
                minecraftValue(item, player, NBTAttribute.MOVEMENT_SPEED, TypedStat.Type.MOVEMENT_SPEED, 0));
        addAttribute(item, player, NBTAttribute.ATTACK_SPEED,
                minecraftValue(item, player, NBTAttribute.ATTACK_SPEED, TypedStat.Type.ATTACK_SPEED, 0));
        addAttribute(item, player, NBTAttribute.KNOCKBACK_RESISTANCE,
                minecraftValue(item, player, NBTAttribute.KNOCKBACK_RESISTANCE, TypedStat.Type.KNOCKBACK_RESISTANCE, 0));

        double vanilla = DamageAttribute.getVanillaDamage(item);
        double attack = minecraftValue(item, player, NBTAttribute.ATTACK_DAMAGE, null, vanilla > 1 ? vanilla : 0);
        if (vanilla > 1 || attack != 0) addAttribute(item, player, NBTAttribute.ATTACK_DAMAGE, attack);
        boolean armorItem = ItemUtils.isArmor(item);
        if (armorItem || managed && (AttributeBindings.has("minecraft:armor") || AttributeBindings.has("divinity:armor")
                || AttributeBindings.has("minecraft:armor_toughness") || AttributeBindings.has("divinity:armor_toughness"))) {
            double armor = minecraftValue(item, player, NBTAttribute.ARMOR, TypedStat.Type.ARMOR,
                    armorItem ? DefenseAttribute.getVanillaArmor(item) : 0);
            double toughness = minecraftValue(item, player, NBTAttribute.ARMOR_TOUGHNESS, TypedStat.Type.ARMOR_TOUGHNESS,
                    armorItem ? DefenseAttribute.getVanillaToughness(item) : 0);
            if (armorItem || armor != 0 && (!AttributeBindings.itemBonuses("minecraft:armor", item, player).isEmpty()
                    || !AttributeBindings.itemBonuses("divinity:armor", item, player).isEmpty()))
                addAttribute(item, player, NBTAttribute.ARMOR, armor);
            if (armorItem || toughness != 0 && (!AttributeBindings.itemBonuses("minecraft:armor_toughness", item, player).isEmpty()
                    || !AttributeBindings.itemBonuses("divinity:armor_toughness", item, player).isEmpty()))
                addAttribute(item, player, NBTAttribute.ARMOR_TOUGHNESS, toughness);
        }
        if (managed) {
            for (var entry : AttributeBindings.minecraftAttributes().entrySet()) {
                if (AttributeBindings.legacy(entry.getValue()) != null || !AttributeBindings.has(entry.getKey())) continue;
                double value = BonusCalculator.SIMPLE_FULL.apply(0D,
                        AttributeBindings.itemBonuses(entry.getKey(), item, player));
                addAttribute(item, player, entry.getValue(), null, value);
            }
        }
        ItemMeta im = item.getItemMeta();
        if (im == null) {
            im = Bukkit.getItemFactory().getItemMeta(item.getType());
        }
        if (im == null) return; // e.g. AIR, which doesn't support ItemMeta at all

        // For 1.20.4+, the HIDE_ATTRIBUTES flag doesn't work unless an attribute has been added that's not the default.
        // Note: This only applies to Paper and its forks.
        if (Version.CURRENT.isAtLeast(Version.V1_20_R4)) {
            Attribute moveSpeed = VersionManager.getNms().getAttribute("MOVEMENT_SPEED");
            if (!im.hasAttributeModifiers() || im.getAttributeModifiers(moveSpeed) == null) {
                //noinspection RedundantCast
                im.addAttributeModifier(moveSpeed,
                        new AttributeModifier(((Keyed) moveSpeed).getKey().getKey(), 0, Operation.ADD_NUMBER));
            }
        }

        im.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(im);
    }

    public static boolean hasOwnedToughnessModifier(ItemStack item) {
        Attribute attribute = NBTAttribute.ARMOR_TOUGHNESS.getAttribute();
        ItemMeta meta = item.getItemMeta();
        if (attribute == null || meta == null) return false;
        Collection<AttributeModifier> modifiers = meta.getAttributeModifiers(attribute);
        if (modifiers == null) return false;
        for (AttributeModifier modifier : modifiers)
            for (EquipmentSlot slot : ItemUtils.getItemSlots(item))
                if (AttributeBindings.owns(modifier, NBTAttribute.ARMOR_TOUGHNESS.getUUID(slot))) return true;
        return false;
    }

    /** Removes the modifiers added by {@link #addAttribute}, leaving those of other sources. */
    private static void removeAttributes(@NotNull ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        boolean changed = false;
        if (!meta.hasAttributeModifiers() || meta.getAttributeModifiers() == null) return;
        for (Attribute attribute : new HashSet<>(meta.getAttributeModifiers().keySet())) {
            NBTAttribute att = AttributeBindings.legacy(attribute);
            if (att == null && !AttributeBindings.marked(item)) continue;
            Collection<AttributeModifier> modifiers = meta.getAttributeModifiers(attribute);
            if (modifiers == null) continue;
            for (AttributeModifier modifier : new ArrayList<>(modifiers)) {
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    UUID uuid = att == null ? AttributeBindings.modifierId(attribute, slot) : att.getUUID(slot);
                    if (uuid == null) continue;
                    boolean owned;
                    try {
                        owned = uuid.equals(modifier.getUniqueId());
                    } catch (Exception ex) {
                        owned = false;
                    }
                    if (!owned) {
                        String key = VersionManager.getCompat().getAttributeKey(modifier);
                        owned = uuid.toString().equals(key) || ("minecraft:" + uuid).equals(key);
                    }
                    if (owned) {
                        changed |= meta.removeAttributeModifier(attribute, modifier);
                        break;
                    }
                }
            }
        }
        if (changed) item.setItemMeta(meta);
    }

    private static void addAttribute(@NotNull ItemStack item,
                                     @Nullable Player player,
                                     @NotNull NBTAttribute att,
                                     double value) {
        if (att.getAttribute() == null) return;
        addAttribute(item, player, att.getAttribute(), att, value);
    }

    private static void addAttribute(ItemStack item, Player player, Attribute attribute,
                                     @Nullable NBTAttribute att, double value) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !Double.isFinite(value)) return;
        if (att == null && value == 0D) return;

        // Bows not needed damage tag at all.
        if (att == NBTAttribute.ATTACK_DAMAGE && ItemUtils.isBow(item)) {
            return;
        }

        // Do not add attribute with zero value
        // except the weapons, they will get vanilla speed.
        if (value == 0) {
            boolean isWeapon      = ItemUtils.isWeapon(item);
            boolean isAttackSpeed = att == NBTAttribute.ATTACK_SPEED;

            if (!isAttackSpeed && isWeapon) {
                return;
            }

            double defaultAttackSpeed = SimpleStat.getDefaultAttackSpeed(item, DEFAULT_ATTACK_SPEED);
            double baseAttackSpeed    = getStat(item, player, TypedStat.Type.BASE_ATTACK_SPEED, 4);
            if (baseAttackSpeed == defaultAttackSpeed) {
                return;
            }
        }

        // Fine values
        if (att == NBTAttribute.MOVEMENT_SPEED) {
            value = 0.1 * (1D + value / 100D) - 0.1;
        } else if (att == NBTAttribute.ATTACK_SPEED) {
            value /= 100D;

            // Attack speed the number of full-strength attacks per second.
            // A base value of 4.0 represents 4 attacks per second.

            boolean isArmor = ItemUtils.isArmor(item);
            double weaponModifier =
                    SimpleStat.getDefaultAttackSpeed(item, DEFAULT_ATTACK_SPEED) + DEFAULT_ATTACK_SPEED;
            double baseSpeedModifier = getStat(item, player, TypedStat.Type.BASE_ATTACK_SPEED, weaponModifier);
            double baseSpeed         = baseSpeedModifier - DEFAULT_ATTACK_SPEED;
            if (isArmor) {
                baseSpeed = baseSpeedModifier;
            }

            value = baseSpeed * (1 + value);
        }

        for (EquipmentSlot slot : ItemUtils.getItemSlots(item)) {
            if (slot == EquipmentSlot.OFF_HAND && (att == NBTAttribute.ATTACK_DAMAGE
                    || att == NBTAttribute.ATTACK_SPEED)) continue;
            if (slot != EquipmentSlot.HAND && !ItemUtils.isArmor(item) && att == NBTAttribute.ATTACK_SPEED) continue;

            UUID uuid = att == null ? AttributeBindings.modifierId(attribute, slot) : att.getUUID(slot);
            String name = att == null ? ((Keyed) attribute).getKey().toString() : att.getNmsName();
            AttributeModifier am = new AttributeModifier(uuid, name, value, Operation.ADD_NUMBER, slot);

            if (AttributeBindings.marked(item)) {
                Collection<AttributeModifier> old = meta.getAttributeModifiers(attribute);
                if (old != null) for (AttributeModifier modifier : new ArrayList<>(old))
                    if (AttributeBindings.owns(modifier, uuid)) meta.removeAttributeModifier(attribute, modifier);
            } else {
                meta.removeAttributeModifier(attribute); // Preserve native path for unmodified items.
            }
            meta.addAttributeModifier(attribute, am);
        }
        item.setItemMeta(meta);
    }

    @NotNull
    public static Collection<AmmoAttribute> getAmmos() {
        return AMMO.values();
    }

    @Nullable
    public static AmmoAttribute getAmmo(@NotNull AmmoAttribute.Type type) {
        return AMMO.get(type);
    }

    @Nullable
    public static AmmoAttribute getAmmo(@NotNull ItemStack item) {
        for (AmmoAttribute ammo : getAmmos()) {
            String value = ammo.getRaw(item);
            if (value != null) {
                return ammo;
            }
        }
        return null;
    }

    // ================================================================================== //


    @NotNull
    public static Collection<HandAttribute> getHands() {
        return HANDS.values();
    }

    @Nullable
    public static HandAttribute getHand(@NotNull HandAttribute.Type type) {
        return HANDS.get(type);
    }

    @Nullable
    public static HandAttribute getHand(@NotNull ItemStack item) {
        for (HandAttribute hand : getHands()) {
            String value = hand.getRaw(item);
            if (value != null) {
                return hand;
            }
        }
        return null;
    }

    public static void registerAttribute(@NotNull ItemLoreStat<?> att) {
        ATTRIBUTES.put(att.getId(), att);
    }

    @NotNull
    public static Collection<ItemLoreStat<?>> getAttributes() {
        return ATTRIBUTES.values();
    }

    @Nullable
    public static ItemLoreStat<?> getAttribute(@NotNull String id) {
        return ATTRIBUTES.get(id.toLowerCase());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Nullable
    public static <T extends ItemLoreStat<?>> T getAttribute(@NotNull Class<T> clazz) {
        for (ItemLoreStat<?> stat : ItemStats.getAttributes()) {
            Class<? extends ItemLoreStat> clazz2 = stat.getClass();
            if (clazz.isAssignableFrom(clazz2)) {
                return (T) stat;
            }
        }
        return null;
    }

    // ====================================================== //

    public static void registerSocket(@NotNull SocketAttribute socket) {
        Type                         type = socket.getType();
        Map<String, SocketAttribute> map  = SOCKETS.get(type);
        if (map == null) map = new HashMap<>();

        map.put(socket.getId(), socket);
        SOCKETS.put(type, map);
    }

    @Nullable
    public static SocketAttribute getSocket(@NotNull Type type, @NotNull String id) {
        Map<String, SocketAttribute> map = SOCKETS.get(type);
        if (map == null) return null;

        return map.get(id.toLowerCase());
    }

    @NotNull
    public static Collection<SocketAttribute> getSockets(@NotNull Type type) {
        Map<String, SocketAttribute> map = SOCKETS.get(type);
        if (map == null) return Collections.emptySet();

        return map.values();
    }

    public static void setId(@NotNull ItemStack item, @NotNull String id) {
        DataUT.setData(item, KEY_ID.get(0), id);
    }

    @Nullable
    public static String getId(@NotNull ItemStack item) {
        for (NamespacedKey key : KEY_ID) {
            String data = DataUT.getStringData(item, key);
            if (data != null) return data;
        }
        return null;
    }

    public static void setLevel(@NotNull ItemStack item, int lvl) {
        if (lvl < 1) {
            for (NamespacedKey key : KEY_LEVEL) {
                DataUT.removeData(item, key);
            }
            return;
        }
        DataUT.setData(item, KEY_LEVEL.get(0), lvl);
    }

    public static int getLevel(@NotNull ItemStack item) {
        for (NamespacedKey key : KEY_LEVEL) {
            int data = DataUT.getIntData(item, key);
            if (data != 0) return data;
        }
        return 0;
    }

    // ======================================================== //

    public static void setModule(@NotNull ItemStack item, @NotNull String mod) {
        DataUT.setData(item, KEY_MODULE.get(0), mod);
    }

    @Nullable
    public static QModuleDrop<?> getModule(@NotNull ItemStack item) {
        String data = null;
        for (NamespacedKey key : KEY_MODULE) {
            data = DataUT.getStringData(item, key);
            if (data != null) break;
        }
        if (data == null) return null;

        IModule<?> mod = plugin.getModuleManager().getModule(data);
        if (mod instanceof QModuleDrop<?>) {
            return (QModuleDrop<?>) mod;
        }
        return null;
    }

    public static void setSocketRate(@NotNull ItemStack item, int rate) {
        DataUT.setData(item, KEY_SOCKET.get(0), rate);
    }

    public static int getSocketRate(@NotNull ItemStack item) {
        for (NamespacedKey key : KEY_SOCKET) {
            int data = DataUT.getIntData(item, key);
            if (data != 0) return data;
        }
        return 0;
    }
}
