package studio.magemonkey.divinity.stats.items;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import studio.magemonkey.divinity.stats.bonus.BonusCalculator;
import studio.magemonkey.divinity.stats.items.attributes.api.CustomStat;
import studio.magemonkey.divinity.testutil.MockedTest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttributeBindingsTest extends MockedTest {
    private static final String HEALTH = "minecraft:max_health";
    private static final String DAMAGE = "divinity:damage:fire";
    private static BiFunction<Boolean, Double, Double> flat(double value) {
        return (percent, input) -> percent ? input : input + value;
    }
    private static BiFunction<Boolean, Double, Double> percent(double value) {
        return (percent, input) -> percent ? input + value : input;
    }

    private CustomStat source(String target) {
        CustomStat stat = mock(CustomStat.class);
        when(stat.getAttribute()).thenReturn(target);
        AttributeBindings.register(stat);
        return stat;
    }

    @AfterEach
    void resetBindings() { AttributeBindings.clear(); }

    @Test
    void unboundStatDoesNotContribute() {
        CustomStat stat = source("");
        ItemStack item = new ItemStack(Material.PAPER);
        assertTrue(AttributeBindings.itemBonuses(HEALTH, item, null).isEmpty());
        verify(stat, never()).get(item, null);
    }

    @Test
    void originalCalculatorReceivesRawFlatAndPercentExactlyOnce() {
        ItemStack item = new ItemStack(Material.PAPER);
        CustomStat stat = source(HEALTH);
        when(stat.get(item, null)).thenReturn(List.of(flat(10), flat(100), percent(50)));
        assertEquals(165, BonusCalculator.SIMPLE_FULL.apply(0D,
                AttributeBindings.itemBonuses(HEALTH, item, null)), 1e-6);
        List<BiFunction<Boolean, Double, Double>> combined = new ArrayList<>();
        combined.add(flat(20));
        combined.addAll(AttributeBindings.itemBonuses(HEALTH, item, null));
        assertEquals(195, BonusCalculator.SIMPLE_FULL.apply(0D, combined), 1e-6);
    }

    @Test
    void rangeUsesBothBoundariesAndOnePercent() {
        ItemStack item = new ItemStack(Material.PAPER);
        CustomStat stat = source(DAMAGE);
        when(stat.get(item, null)).thenReturn(List.of(flat(10), flat(2), percent(50)));
        when(stat.getBoundary(item, null, 1)).thenReturn(List.of(flat(20), flat(2), percent(50)));
        assertArrayEquals(new double[]{18, 33}, BonusCalculator.RANGE_FULL.apply(new double[]{0, 0},
                AttributeBindings.rangeBonuses(DAMAGE, item, null)), 1e-6);
    }

    @Test
    void oldDamageRangeIsNotSilentlyConvertedToScalar() {
        ItemStack item = new ItemStack(Material.PAPER);
        CustomStat stat = source(HEALTH);
        when(stat.hasRange(item, null)).thenReturn(true);
        assertTrue(AttributeBindings.itemBonuses(HEALTH, item, null).isEmpty());
        verify(stat, never()).get(item, null);
    }
}
