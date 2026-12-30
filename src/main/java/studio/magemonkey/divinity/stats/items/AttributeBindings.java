package studio.magemonkey.divinity.stats.items;

import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import studio.magemonkey.codex.api.meta.NBTAttribute;
import studio.magemonkey.codex.compat.VersionManager;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.stats.EntityStats;
import studio.magemonkey.divinity.stats.items.api.ItemLoreStat;
import studio.magemonkey.divinity.stats.items.attributes.api.CustomStat;
import studio.magemonkey.divinity.stats.items.attributes.api.TypedStat;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BiFunction;

/** Index of opt-in bindings. Values remain in their original StatBonus/BonusMap. */
public final class AttributeBindings {
    private static final Map<String, List<CustomStat>> BINDINGS = new LinkedHashMap<>();
    private static Map<String, Attribute> minecraftAttributes;
    private AttributeBindings() {}

    public static void clear() { BINDINGS.clear(); minecraftAttributes = null; }
    public static void register(CustomStat stat) {
        if (!stat.getAttribute().isEmpty())
            BINDINGS.computeIfAbsent(stat.getAttribute(), k -> new ArrayList<>()).add(stat);
    }
    public static void change(CustomStat stat, String target) {
        BINDINGS.values().forEach(list -> list.remove(stat));
        BINDINGS.values().removeIf(List::isEmpty);
        stat.setAttribute(target);
        register(stat);
        EntityStats.invalidateAllSnapshots();
    }
    public static List<CustomStat> sources(String target) {
        return BINDINGS.getOrDefault(target, Collections.emptyList());
    }
    public static Set<String> targets() { return Collections.unmodifiableSet(BINDINGS.keySet()); }
    public static boolean has(String target) { return BINDINGS.containsKey(target); }

    public static String target(ItemLoreStat<?> stat) {
        if (stat instanceof studio.magemonkey.divinity.stats.items.attributes.DamageAttribute)
            return "divinity:damage:" + stat.getId();
        if (stat instanceof studio.magemonkey.divinity.stats.items.attributes.DefenseAttribute)
            return "divinity:defense:" + stat.getId();
        if (stat instanceof studio.magemonkey.divinity.stats.items.attributes.FabledAttribute)
            return "fabled:" + stat.getId();
        return "divinity:" + stat.getId();
    }

    /** Use Bukkit's live registry, with existing Codex identifiers preserved for the original attributes. */
    public static Map<String, Attribute> minecraftAttributes() {
        if (minecraftAttributes != null) return minecraftAttributes;
        Map<String, Attribute> result = new LinkedHashMap<>();
        for (NBTAttribute nbt : NBTAttribute.values()) {
            if (nbt.getAttribute() != null) result.put(minecraftTarget(nbt), nbt.getAttribute());
        }
        try {
            for (Attribute attribute : Registry.ATTRIBUTE) {
                NamespacedKey key = ((Keyed) attribute).getKey();
                if (!key.getNamespace().equals("minecraft") || result.containsValue(attribute)) continue;
                result.put(key.toString(), attribute);
            }
        } catch (LinkageError ignored) {
            // Older server APIs have no live attribute registry; retain the existing Codex attributes.
        }
        minecraftAttributes = Collections.unmodifiableMap(result);
        return minecraftAttributes;
    }

    public static String minecraftTarget(NBTAttribute nbt) {
        return "minecraft:" + nbt.name().toLowerCase(Locale.ROOT);
    }
    public static NBTAttribute legacy(Attribute attribute) {
        for (NBTAttribute nbt : NBTAttribute.values()) if (attribute.equals(nbt.getAttribute())) return nbt;
        return null;
    }
    public static String normalize(String value) {
        String target = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (target.isEmpty()) return "";
        if (target.startsWith("minecraft:")) {
            Map<String, Attribute> entries = minecraftAttributes();
            if (entries.containsKey(target)) return target;
            // Accept registry spelling as an alias for the seven existing Codex attributes.
            for (Map.Entry<String, Attribute> e : entries.entrySet())
                if (((Keyed) e.getValue()).getKey().toString().equals(target)) return e.getKey();
        } else if (target.startsWith("divinity:damage:")) {
            if (ItemStats.getDamageById(target.substring("divinity:damage:".length())) != null) return target;
        } else if (target.startsWith("divinity:defense:")) {
            if (ItemStats.getDefenseById(target.substring("divinity:defense:".length())) != null) return target;
        } else if (target.startsWith("divinity:")) {
            TypedStat.Type type = TypedStat.Type.getByName(target.substring("divinity:".length()));
            if (type != null && ItemStats.getStat(type) != null) return target;
        } else if (target.startsWith("fabled:") && target.length() > 7 && target.indexOf(':', 7) < 0) {
            // Hooks may not be initialized when configurations load. Application resolves the real Fabled id.
            return target;
        }
        throw new IllegalArgumentException("Unavailable attribute: " + value);
    }

    public static List<BiFunction<Boolean, Double, Double>> itemBonuses(
            String target, ItemStack item, Player player) {
        return itemBonuses(target, item, player, 0);
    }

    public static List<BiFunction<Boolean, Double, Double>> itemBonuses(
            String target, ItemStack item, Player player, int section) {
        if (!has(target)) return Collections.emptyList();
        List<BiFunction<Boolean, Double, Double>> result = new ArrayList<>();
        for (CustomStat stat : sources(target)) {
            // Existing damage ranges cannot be silently converted into a scalar after a binding change.
            if (stat.hasRange(item, player)) continue;
            result.addAll(section == 0 ? stat.get(item, player) : stat.getBoundarySection(item, player, 0, section));
        }
        return result;
    }

    /** Both boundaries use the same original SimpleStat bonus collection; percent is collected once. */
    public static List<BiFunction<Boolean, double[], double[]>> rangeBonuses(
            String target, ItemStack item, Player player) {
        return rangeBonuses(target, item, player, 0);
    }

    public static List<BiFunction<Boolean, double[], double[]>> rangeBonuses(
            String target, ItemStack item, Player player, int section) {
        if (!has(target)) return Collections.emptyList();
        List<BiFunction<Boolean, double[], double[]>> result = new ArrayList<>();
        for (CustomStat stat : sources(target)) {
            List<BiFunction<Boolean, Double, Double>> min = section == 0 ? stat.get(item, player)
                    : stat.getBoundarySection(item, player, 0, section);
            List<BiFunction<Boolean, Double, Double>> max = section == 0 ? stat.getBoundary(item, player, 1)
                    : stat.getBoundarySection(item, player, 1, section);
            if (min.isEmpty() && max.isEmpty()) continue;
            result.add((percent, input) -> {
                double lo = input[0];
                for (var f : min) lo = f.apply(percent, lo);
                if (percent) return new double[]{lo};
                double hi = input.length == 2 ? input[1] : input[0];
                for (var f : max) hi = f.apply(false, hi);
                return new double[]{lo, hi};
            });
        }
        return result;
    }

    private static NamespacedKey marker() {
        return new NamespacedKey(Divinity.getInstance(), "custom_binding_refresh");
    }
    private static NamespacedKey durabilityMarker() {
        return new NamespacedKey(Divinity.getInstance(), "custom_durability_binding");
    }
    public static boolean durabilityMarked(ItemStack item) {
        ItemMeta meta = item == null ? null : item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(durabilityMarker(), PersistentDataType.BYTE);
    }
    public static void markDurability(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || durabilityMarked(item)) return;
        meta.getPersistentDataContainer().set(durabilityMarker(), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
    }
    public static boolean marked(ItemStack item) {
        ItemMeta meta = item == null ? null : item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(marker(), PersistentDataType.BYTE);
    }
    public static boolean needsRefresh(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        if (marked(item)) return true;
        for (List<CustomStat> list : BINDINGS.values())
            for (CustomStat stat : list)
                if (stat.getAmount(item) > 0 || !stat.get(item, null).isEmpty()) return true;
        return false;
    }
    public static void mark(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || marked(item)) return;
        meta.getPersistentDataContainer().set(marker(), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
    }

    /** Stable identifier for attributes outside Codex's fixed enum. */
    public static UUID modifierId(Attribute attribute, EquipmentSlot slot) {
        return UUID.nameUUIDFromBytes(("divinity:custom-binding:" + ((Keyed) attribute).getKey()
                + ":" + (slot == null ? "entity" : slot.name())).getBytes(StandardCharsets.UTF_8));
    }
    public static boolean owns(AttributeModifier modifier, UUID id) {
        if (id == null) return false;
        try {
            if (id.equals(modifier.getUniqueId())) return true;
        } catch (Exception ignored) {}
        String key = VersionManager.getCompat().getAttributeKey(modifier);
        return id.toString().equals(key) || ("minecraft:" + id).equals(key);
    }
}
