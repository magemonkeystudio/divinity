package studio.magemonkey.divinity.stats.items.attributes;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import studio.magemonkey.divinity.config.EngineCfg;
import studio.magemonkey.divinity.stats.bonus.StatBonus;
import studio.magemonkey.divinity.stats.items.ItemStats;
import studio.magemonkey.divinity.testutil.MockedTest;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Signed damage numbers as they end up in real item lore. */
class DamageAttributeSignLoreTest extends MockedTest {
    private DamageAttribute physical;

    @BeforeAll
    void setupAll() {
        useRealisticColorFixing();
    }

    @BeforeEach
    void enable() {
        physical = ItemStats.getDamageById("physical");
        assertNotNull(physical);
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_ENABLED = true;
    }

    @AfterEach
    void disable() {
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_ENABLED = false;
    }

    private ItemStack weapon(double min, double max) {
        ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta  meta = item.getItemMeta();
        meta.setLore(new ArrayList<>());
        item.setItemMeta(meta);
        assertTrue(physical.add(item, new StatBonus(new double[]{min, max}, false, null), -1));
        return item;
    }

    private String damageLine(ItemStack item) {
        List<String> lines = item.getItemMeta().getLore().stream()
                .map(ChatColor::stripColor)
                .filter(line -> line.contains(physical.getName()))
                .toList();
        assertEquals(1, lines.size(), "Expected one damage line in " + item.getItemMeta().getLore());
        return lines.get(0).strip();
    }

    @Test
    void eachEndOfARangeGetsItsOwnSign() {
        assertTrue(damageLine(weapon(1, 9)).endsWith("+1 - +9"), damageLine(weapon(1, 9)));
        assertTrue(damageLine(weapon(-3, 5)).endsWith("-3 - +5"), damageLine(weapon(-3, 5)));
        assertTrue(damageLine(weapon(-9, -3)).endsWith("-9 - -3"), damageLine(weapon(-9, -3)));
        assertTrue(damageLine(weapon(0, 5)).endsWith("0 - +5"), damageLine(weapon(0, 5)));
    }

    @Test
    void singleValueIsSigned() {
        assertTrue(damageLine(weapon(5, 5)).endsWith("+5"), damageLine(weapon(5, 5)));
    }

    @Test
    void storedValuesAreUnaffectedAndUpdatingKeepsOneLine() {
        ItemStack item   = weapon(1, 9);
        String    before = damageLine(item);

        physical.updateItem(null, item);

        assertEquals(before, damageLine(item));
        assertArrayEquals(new double[]{1, 9}, physical.getRaw(item, 0).getValue());
    }

    @Test
    void fabledValueLorePatternStillReadsTheNumber() {
        // The pattern Fabled's "value lore" mechanic substitutes for {value}
        Matcher matcher = Pattern.compile(Pattern.quote(physical.getName()) + ".*?([+-]?[0-9]+([.,][0-9]+)?)")
                .matcher(damageLine(weapon(-3, 5)));
        assertTrue(matcher.find());
        assertEquals(-3, Double.parseDouble(matcher.group(1)));
    }
}
