package studio.magemonkey.divinity.stats.items.api;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import studio.magemonkey.divinity.testutil.MockedTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Stats whose ids start with another stat's id must not read each other's values. */
class DuplicableItemLoreStatKeyTest extends MockedTest {

    private static class TestStat extends DuplicableItemLoreStat<Double> {
        TestStat(String id) {
            super(id, id, "%name%", "%TEST_" + id + "%", "test_stat_", PersistentDataType.DOUBLE);
            this.keys.add(NamespacedKey.fromString("prorpgitems:test_legacy_" + id));
        }

        void put(ItemStack item, int index, double value) {
            putAt(item, getKey(index), value);
        }

        void putAt(ItemStack item, NamespacedKey key, double value) {
            ItemMeta meta = item.getItemMeta();
            meta.getPersistentDataContainer().set(key, PersistentDataType.DOUBLE, value);
            item.setItemMeta(meta);
        }

        NamespacedKey legacyKey(String suffix) {
            return NamespacedKey.fromString("prorpgitems:test_legacy_" + getId() + suffix);
        }

        @Override
        public @NotNull Class<Double> getParameterClass() {
            return Double.class;
        }

        @Override
        public @NotNull String formatValue(@NotNull ItemStack item, @NotNull Double value) {
            return String.valueOf(value);
        }
    }

    private TestStat  dice;
    private TestStat  diceBig;
    private ItemStack item;

    @BeforeEach
    void setup() {
        dice = new TestStat("custom_dice");
        diceBig = new TestStat("custom_dice_big");
        item = new ItemStack(Material.DIAMOND_SWORD);
    }

    @Test
    void amountIgnoresStatWithLongerId() {
        dice.put(item, 0, 1D);
        diceBig.put(item, 0, 2D);
        diceBig.put(item, 1, 3D);

        assertEquals(1, dice.getAmount(item));
        assertEquals(2, diceBig.getAmount(item));
    }

    @Test
    void allRawIgnoresStatWithLongerId() {
        dice.put(item, 0, 1D);
        diceBig.put(item, 0, 2D);

        assertEquals(List.of(1D), dice.getAllRaw(item));
        assertEquals(List.of(2D), diceBig.getAllRaw(item));
    }

    @Test
    void removeDoesNotTouchStatWithLongerId() {
        dice.put(item, 0, 1D);
        diceBig.put(item, 0, 2D);

        dice.remove(item, 0, false);

        assertEquals(List.of(), dice.getAllRaw(item));
        assertEquals(List.of(2D), diceBig.getAllRaw(item));
    }

    @Test
    void stillCountsAllInstancesOfOneStat() {
        for (int i = 0; i < 12; i++) dice.put(item, i, i);
        assertEquals(12, dice.getAmount(item));
    }

    @Test
    void legacyNamespaceKeysAreCounted() {
        dice.putAt(item, dice.legacyKey("0"), 1D);
        dice.putAt(item, dice.legacyKey("1"), 2D);
        diceBig.putAt(item, diceBig.legacyKey("0"), 9D);

        assertEquals(2, dice.getAmount(item));
        assertEquals(1, diceBig.getAmount(item));
    }

    @Test
    void unindexedLegacyKeyIsStillCounted() {
        dice.putAt(item, dice.legacyKey(""), 4D);
        diceBig.put(item, 0, 2D);

        assertEquals(1, dice.getAmount(item));
        assertEquals(List.of(4D), dice.getAllRaw(item));
    }

    @Test
    void oddSuffixesAreNotInstances() {
        dice.put(item, 0, 1D);
        dice.putAt(item, NamespacedKey.fromString(dice.getKey(0).toString().replaceAll("0$", "") + "007"), 5D);
        dice.putAt(item, NamespacedKey.fromString(dice.getKey(0).toString().replaceAll("0$", "") + "99999999"), 6D);

        assertEquals(1, dice.getAmount(item));
        assertEquals(List.of(1D), dice.getAllRaw(item));
    }

    @Test
    void idsEndingInADigitAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new TestStat("fire2"));
        assertThrows(IllegalArgumentException.class, () -> new TestStat("1"));
        new TestStat("fire_2x"); // digits elsewhere are fine
    }
}
