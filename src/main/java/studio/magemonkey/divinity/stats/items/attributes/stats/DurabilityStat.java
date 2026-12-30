package studio.magemonkey.divinity.stats.items.attributes.stats;

import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import studio.magemonkey.codex.util.DataUT;
import studio.magemonkey.codex.util.NamespaceResolver;
import studio.magemonkey.codex.util.random.Rnd;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.api.event.DivinityItemDamageEvent;
import studio.magemonkey.divinity.config.EngineCfg;
import studio.magemonkey.divinity.stats.items.ItemTags;
import studio.magemonkey.divinity.stats.items.AttributeBindings;
import studio.magemonkey.divinity.stats.bonus.BonusCalculator;
import studio.magemonkey.codex.util.StringUT;
import java.util.List;
import studio.magemonkey.divinity.stats.items.api.ItemLoreStat;
import studio.magemonkey.divinity.stats.items.attributes.api.SimpleStat;
import studio.magemonkey.divinity.stats.items.attributes.api.TypedStat;

public class DurabilityStat extends ItemLoreStat<double[]> implements TypedStat {
    private double cap;
    private final java.util.Set<ItemStack> refreshing =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public DurabilityStat(@NotNull String name, @NotNull String format, double cap) {
        super(TypedStat.Type.DURABILITY.name(),
                name,
                format,
                "%ITEM_STAT_" + TypedStat.Type.DURABILITY.name() + "%",
                ItemTags.TAG_ITEM_STAT,
                DataUT.DOUBLE_ARRAY);
        this.cap = cap;

        // Legacy keys
        this.keys.add(NamespacedKey.fromString("prorpgitems:item_stat_durability"));
        this.keys.add(NamespacedKey.fromString("prorpgitems:qrpg_item_stat_durability"));
        this.keys.add(NamespacedKey.fromString("quantumrpg:qrpg_item_stat_durability"));
    }

    @Override
    @NotNull
    public Class<double[]> getParameterClass() {
        return double[].class;
    }

    @Override
    @NotNull
    public SimpleStat.Type getType() {
        return TypedStat.Type.DURABILITY;
    }

    @Override
    public double getCapability() {
        return this.cap;
    }

    @Override
    public void setCapability(double cap) {
        this.cap = cap;
    }

    @Override
    @NotNull
    public SimpleStat.ItemType getItemType() {
        return TypedStat.Type.DURABILITY.getItemType();
    }

    @Override
    public boolean isPercent() {
        return TypedStat.Type.DURABILITY.isPercent();
    }

    @Override
    public boolean canBeNegative() {
        return TypedStat.Type.DURABILITY.canBeNegative();
    }

    @Override
    @Deprecated
    public boolean isMainItem(@NotNull ItemStack item) {
        return true;
    }

    @Override
    @Nullable
    public SimpleStat.Type getDependStat() {
        return null;
    }

    /** Raw storage stays [current, original maximum]; the bonus is never written back as the base. */
    private double maximum(ItemStack item, double base) {
        if (base <= 0) return base; // Preserve unbreakable and legacy zero states.
        var bonuses = AttributeBindings.itemBonuses("divinity:durability", item, null);
        if (bonuses.isEmpty()) return base;
        double value = BonusCalculator.SIMPLE_FULL.apply(base, bonuses);
        return Double.isFinite(value) ? Math.max(0D, value) : base;
    }

    @Nullable
    public double[] getEffective(ItemStack item) {
        double[] raw = getRaw(item);
        if (raw == null || raw[1] <= 0) return raw;
        double max = maximum(item, raw[1]);
        if (max == raw[1] && !AttributeBindings.durabilityMarked(item)) return raw;
        return new double[]{Math.min(raw[0], max), max};
    }

    public boolean setCurrent(ItemStack item, double current) {
        double[] raw = getRaw(item);
        if (raw == null) return false;
        return add(item, new double[]{current, raw[1]}, -1);
    }

    @Override
    public boolean add(ItemStack item, double[] raw, int line) {
        if (raw[1] > 0 && (AttributeBindings.durabilityMarked(item)
                || !AttributeBindings.itemBonuses("divinity:durability", item, null).isEmpty())) {
            AttributeBindings.markDurability(item);
            double max = maximum(item, raw[1]);
            boolean result = super.add(item, new double[]{Math.min(raw[0], max), raw[1]}, line);
            if (result && max > 0) syncVanillaBar(item, Math.min(raw[0], max), max);
            return result;
        }
        return super.add(item, raw, line);
    }

    /** Re-render only when the stored current or displayed maximum actually changed.
     * The original add() updates attributes again; the updated lore terminates the refresh. */
    public void refreshBinding(ItemStack item) {
        double[] raw = getRaw(item);
        if (raw == null || raw[1] <= 0) return;
        if (!AttributeBindings.durabilityMarked(item)
                && AttributeBindings.itemBonuses("divinity:durability", item, null).isEmpty()) return;
        AttributeBindings.markDurability(item);
        double[] effective = getEffective(item);
        int index = getLoreIndex(item);
        ItemMeta meta = item.getItemMeta();
        List<String> lore = meta == null ? null : meta.getLore();
        if (lore == null || index < 0 || index >= lore.size()) return;
        double current = effective[0];
        if (current != raw[0] || !lore.get(index).equals(StringUT.colorFix(getFormat(item, new double[]{current, raw[1]})).split("\n")[0])) {
            if (!refreshing.add(item)) return;
            try {
                add(item, new double[]{current, raw[1]}, index);
            } finally {
                refreshing.remove(item);
            }
        }
    }

    public boolean isUnbreakable(@NotNull ItemStack item) {
        double[] arr = this.getRaw(item);
        if (arr != null) {
            return arr[1] == -1;
        } else {
            return false;
        }
    }

    public boolean isDamaged(@NotNull ItemStack item) {
        if (this.isUnbreakable(item)) {
            return false;
        }
        double[] durability = this.getEffective(item);
        return durability != null && durability[0] < durability[1];
    }

    public boolean isBroken(@NotNull ItemStack item) {
        double[] durability = this.getEffective(item);
        return durability != null && durability[0] == 0 && !EngineCfg.ATTRIBUTES_DURABILITY_BREAK_ITEMS;
    }

    public boolean reduceDurability(@NotNull LivingEntity li, @NotNull ItemStack item, int amount) {
        if (!(li instanceof Player) && !EngineCfg.ATTRIBUTES_DURABILITY_REDUCE_FOR_MOBS) return false;
        if (this.isUnbreakable(item)) return false;

        ItemMeta meta = item.getItemMeta();

        // Vanilla unbreaking formula
        final Enchantment unbreaking =
                NamespaceResolver.getEnchantment("UNBREAKING", "DURABILITY"); // UNBREAKING/DURABILITY
        if (meta != null && meta.hasEnchant(unbreaking)) {
            double lvl    = meta.getEnchantLevel(unbreaking);
            double chance = (100D / (lvl + 1D));
            if (Rnd.get(true) < chance) {
                return false;
            }
        }

        double[] durability = this.getEffective(item);
        if (durability == null) return false;
        double current = durability[0];
        // Stop if item is already broken
        if (current == 0) return false;

        // Custom item damage event
        DivinityItemDamageEvent eve = new DivinityItemDamageEvent(item, li);
        Divinity.getInstance().getPluginManager().callEvent(eve);
        if (eve.isCancelled()) return false;

        double max  = durability[1];
        double lose = current - Math.min(amount, current);

        if (lose <= 0) {
            if (EngineCfg.ATTRIBUTES_DURABILITY_BREAK_ITEMS) {
                item.setAmount(0);
                li.getWorld().playSound(li.getLocation(), Sound.BLOCK_ANVIL_PLACE, 0.8f, 0.8f);
                return false;
            }
        }

        boolean result = this.setCurrent(item, lose);

        if (result) {
            syncVanillaBar(item, lose, max);
        }

        return result;

    }

    @Override
    @NotNull
    public String formatValue(@NotNull ItemStack item, double[] values) {
        if (!AttributeBindings.durabilityMarked(item)
                && AttributeBindings.itemBonuses("divinity:durability", item, null).isEmpty())
            return EngineCfg.getDurabilityFormat((int) values[0], (int) values[1]);
        double max = maximum(item, values[1]);
        return EngineCfg.getDurabilityFormat((int) (max >= 0 ? Math.min(values[0], max) : values[0]), (int) max);
    }

    /**
     * Syncs the durability stat with the vanilla durability bar. Should be called after any change to the durability stat.
     * Note: This method assumes that the durability stat is already updated with the new values before calling it.
     *
     * @param item the item that needs updating
     * @param current the current durability value on the item
     * @param maxCustom the max value possible to be set for the item
     */
    public void syncVanillaBar(@NotNull ItemStack item, double current, double maxCustom) {
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof Damageable)) return;

        Damageable damageable = (Damageable) meta;

        int maxVanilla = item.getType().getMaxDurability();
        if (maxVanilla <= 0 || maxCustom <= 0) return;

        double percent       = current / maxCustom;
        // Scale the vanilla value to the custom percentage
        int    vanillaDamage = (int) ((1.0 - percent) * maxVanilla);

        damageable.setDamage(vanillaDamage);
        item.setItemMeta(damageable);
    }

}