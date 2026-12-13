package studio.magemonkey.divinity.modules.list.itemgenerator.generators;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.modules.list.itemgenerator.ItemGeneratorManager;
import studio.magemonkey.divinity.modules.list.itemgenerator.ItemGeneratorManager.GeneratorItem;
import studio.magemonkey.divinity.modules.list.itemgenerator.api.IAttributeGenerator;
import studio.magemonkey.divinity.stats.items.ItemStats;
import studio.magemonkey.divinity.stats.items.api.DuplicableItemLoreStat;
import studio.magemonkey.divinity.stats.items.api.ItemLoreStat;
import studio.magemonkey.divinity.stats.items.attributes.FabledAttribute;
import studio.magemonkey.divinity.stats.items.attributes.SocketAttribute;
import studio.magemonkey.divinity.stats.items.attributes.api.TypedStat;
import studio.magemonkey.divinity.testutil.MockedTest;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for how the item generator rolls attributes and stats:
 * <ul>
 *     <li>#399: lore formats keep the user's {@code &} color codes in the config file</li>
 *     <li>Fabled attributes roll integers over the whole configured range, both ends included</li>
 *     <li>#396: a stat with chance 100 always appears, as far as {@code maximum} allows</li>
 *     <li>#394: stats that can never roll (chance 0) do not use up the rolls when {@code minimum} is 0</li>
 * </ul>
 */
class AttributeGeneratorRollTest extends MockedTest {
    private static final int RUNS = 400;
    /** Stands for "no value written to the item" in the roll counts. */
    private static final int NONE = Integer.MIN_VALUE;

    private File itemsFolder;

    @BeforeAll
    void setupAll() throws IOException {
        itemsFolder = new File(server.getPluginsFolder().getAbsoluteFile() + File.separator
                + "Divinity-" + System.getProperty("DIVINITY_VERSION") + File.separator
                + "modules" + File.separator + "item_generator" + File.separator + "items");
        itemsFolder.mkdirs();

        writeItem("lore_colors", cfg -> {
            // Only one placeholder listed, so the generator has to add the rest and save the list back
            cfg.set("generator.item-stats.lore-format", List.of("&5-&4-&3-", "%ITEM_STAT_DURABILITY%"));
        });
        writeItem("lore_legacy", cfg -> {
            List<String> format = new ArrayList<>(cfg.getStringList("generator.item-stats.lore-format"));
            format.add(0, "§5-§4-§3-");
            cfg.set("generator.item-stats.lore-format", format);
        });
        writeItem("hundred_stats", cfg -> {
            cfg.set("generator.item-stats.minimum", 1);
            cfg.set("generator.item-stats.maximum", 10);
            cfg.set("generator.item-stats.list", null);
            stat(cfg, "generator.item-stats.list.durability", 100, 150, 700);
            stat(cfg, "generator.item-stats.list.loot_rate", 100, 2, 10);
            stat(cfg, "generator.item-stats.list.vampirism", 10, 2, 10);
            stat(cfg, "generator.item-stats.list.burn_rate", 10, 2, 10);
            stat(cfg, "generator.item-stats.list.penetration", 10, 2, 10);
        });
        writeItem("hundred_capped", cfg -> {
            cfg.set("generator.item-stats.minimum", 0);
            cfg.set("generator.item-stats.maximum", 1);
            cfg.set("generator.item-stats.list", null);
            stat(cfg, "generator.item-stats.list.durability", 100, 150, 700);
            stat(cfg, "generator.item-stats.list.loot_rate", 100, 2, 10);
        });
        writeItem("hundred_dependent", cfg -> {
            cfg.set("generator.item-stats.minimum", 0);
            cfg.set("generator.item-stats.maximum", 5);
            cfg.set("generator.item-stats.list", null);
            stat(cfg, "generator.item-stats.list.critical_rate", 100, 3, 6);
            // The dependent stat is forced in by critical_rate, whatever its own chance
            stat(cfg, "generator.item-stats.list.critical_damage", 0, 1.1, 1.25);
        });
        writeItem("hundred_socket", cfg -> {
            cfg.set("generator.sockets.GEM.minimum", 0);
            cfg.set("generator.sockets.GEM.maximum", 2);
            cfg.set("generator.sockets.GEM.list.common.chance", 100.0);
            cfg.set("generator.sockets.GEM.list.rare.chance", 0.0);
        });
        writeItem("hundred_skills", cfg -> {
            cfg.set("generator.skills.minimum", 0);
            cfg.set("generator.skills.maximum", 3);
            cfg.set("generator.skills.list", null);
            for (String id : List.of("always_a", "always_b", "sometimes")) {
                cfg.set("generator.skills.list." + id + ".chance", id.startsWith("always") ? 100.0 : 10.0);
                cfg.set("generator.skills.list." + id + ".lore-format", List.of("&7" + id + " %level%"));
            }
        });
        writeItem("zero_min", cfg -> {
            cfg.set("generator.item-stats.minimum", 0);
            cfg.set("generator.item-stats.maximum", 1);
            cfg.set("generator.item-stats.list", null);
            stat(cfg, "generator.item-stats.list.loot_rate", 50, 2, 10);
        });
        writeItem("one_min", cfg -> {
            cfg.set("generator.item-stats.minimum", 1);
            cfg.set("generator.item-stats.maximum", 1);
            cfg.set("generator.item-stats.list", null);
            stat(cfg, "generator.item-stats.list.loot_rate", 50, 2, 10);
        });
        writeItem("fabled", cfg -> {
            cfg.set("generator.fabled-attributes.minimum", 1);
            cfg.set("generator.fabled-attributes.maximum", 1);
            cfg.set("generator.fabled-attributes.lore-format", List.of());
            stat(cfg, "generator.fabled-attributes.list.whole", 100, 1, 3);
            stat(cfg, "generator.fabled-attributes.list.negative", 100, -3, -1);
            stat(cfg, "generator.fabled-attributes.list.fraction", 100, 1.5, 3.5);
            stat(cfg, "generator.fabled-attributes.list.small", 100, 0.2, 0.4);
        });

        Divinity.getInstance().reload();
    }

    private void writeItem(String id, Consumer<YamlConfiguration> edit) throws IOException {
        YamlConfiguration cfg;
        try (InputStreamReader in = new InputStreamReader(Objects.requireNonNull(
                getClass().getClassLoader().getResourceAsStream("common.yml")), StandardCharsets.UTF_8)) {
            cfg = YamlConfiguration.loadConfiguration(in);
        }
        edit.accept(cfg);
        cfg.save(new File(itemsFolder, id + ".yml"));
    }

    private static void stat(YamlConfiguration cfg, String path, double chance, double min, double max) {
        cfg.set(path + ".chance", chance);
        cfg.set(path + ".scale-by-level", 1.0);
        cfg.set(path + ".min", min);
        cfg.set(path + ".max", max);
        cfg.set(path + ".flat-range", false);
    }

    private GeneratorItem item(String id) {
        ItemGeneratorManager manager = plugin.getModuleCache().getTierManager();
        assertNotNull(manager, "Item generator module should be loaded");
        GeneratorItem item = manager.getItemById(id);
        assertNotNull(item, "Generator item '" + id + "' should be loaded");
        return item;
    }

    private static IAttributeGenerator generator(GeneratorItem item, String placeholder) {
        return item.getAttributeGenerators().stream()
                .filter(gen -> gen.getPlaceholder().equals(placeholder))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No generator for " + placeholder));
    }

    private static ItemStack generate(IAttributeGenerator generator) {
        ItemStack item = new ItemStack(Material.DIAMOND_SWORD);
        ItemMeta  meta = item.getItemMeta();
        meta.setLore(new ArrayList<>(List.of(generator.getPlaceholder())));
        item.setItemMeta(meta);
        generator.generate(item, 1);
        return item;
    }

    private static boolean has(ItemStack item, TypedStat.Type type) {
        TypedStat stat = ItemStats.getStat(type);
        assertNotNull(stat, type + " should be registered");
        if (stat instanceof DuplicableItemLoreStat) return ((DuplicableItemLoreStat<?>) stat).getAmount(item) > 0;
        return ((ItemLoreStat<?>) stat).getRaw(item) != null;
    }

    // ---------------------------------------------------------------- #399

    @Test
    void loreFormat_savedWithAmpersandCodes() {
        GeneratorItem item = item("lore_colors");
        List<String> saved = item.getConfig().getStringList("generator.item-stats.lore-format");

        assertTrue(saved.size() > 2, "Missing placeholders should have been added and saved: " + saved);
        assertEquals("&5-&4-&3-", saved.get(0), "The file should keep '&' codes: " + saved);
        assertTrue(saved.stream().noneMatch(line -> line.indexOf('§') >= 0), "No '§' in the file: " + saved);

        String inMemory = generator(item, ItemGeneratorManager.PLACE_GEN_STATS).getLoreFormat().get(0);
        assertEquals("§5-§4-§3-", inMemory, "The lore used on items should still be colored");
    }

    @Test
    void loreFormat_repairsSectionSignsAlreadyInFile() {
        GeneratorItem item = item("lore_legacy");
        List<String> saved = item.getConfig().getStringList("generator.item-stats.lore-format");

        assertEquals("&5-&4-&3-", saved.get(0), "'§' codes already in the file should become '&': " + saved);
        String inMemory = generator(item, ItemGeneratorManager.PLACE_GEN_STATS).getLoreFormat().get(0);
        assertEquals("§5-§4-§3-", inMemory);
    }

    // ---------------------------------------------------------------- Fabled integer rolls

    private Map<Integer, Integer> rollFabled(String id) {
        FabledAttribute attribute = new FabledAttribute(id, id, "%name%: %value%");
        AttributeGenerator<FabledAttribute> generator = new AttributeGenerator<>(plugin,
                item("fabled"),
                "generator.fabled-attributes.",
                List.of(attribute),
                ItemGeneratorManager.PLACE_GEN_FABLED_ATTR);

        Map<Integer, Integer> counts = new TreeMap<>();
        for (int i = 0; i < RUNS; i++) {
            Integer value = attribute.getRaw(generate(generator));
            counts.merge(value == null ? NONE : value, 1, Integer::sum);
        }
        return counts;
    }

    private static void assertFair(Map<Integer, Integer> counts, Integer... expected) {
        assertEquals(Set.of(expected), counts.keySet(), "Rolled values: " + counts);
        int least = RUNS / expected.length / 2;
        for (int value : expected) {
            assertTrue(counts.get(value) >= least, "Each value should roll about equally often: " + counts);
        }
    }

    @Test
    void fabledAttribute_rollsBothEnds() {
        assertFair(rollFabled("whole"), 1, 2, 3);
    }

    @Test
    void fabledAttribute_rollsNegativeRange() {
        assertFair(rollFabled("negative"), -3, -2, -1);
    }

    @Test
    void fabledAttribute_staysInsideFractionalBounds() {
        assertFair(rollFabled("fraction"), 2, 3);
    }

    @Test
    void fabledAttribute_withNoIntegerInRange_addsNoZeroLine() {
        // 0.2 - 0.4 holds no whole number. It rounds to 0, which is not written to the item.
        assertEquals(Map.of(NONE, RUNS), rollFabled("small"));
    }

    // ---------------------------------------------------------------- #396

    @Test
    void hundredPercentStats_allAppear() {
        IAttributeGenerator generator = generator(item("hundred_stats"), ItemGeneratorManager.PLACE_GEN_STATS);
        for (int i = 0; i < RUNS; i++) {
            ItemStack item = generate(generator);
            assertTrue(has(item, TypedStat.Type.DURABILITY), "Durability (100%) missing on run " + i);
            assertTrue(has(item, TypedStat.Type.LOOT_RATE), "Loot rate (100%) missing on run " + i);
        }
    }

    @Test
    void hundredPercentStats_respectMaximum() {
        IAttributeGenerator generator = generator(item("hundred_capped"), ItemGeneratorManager.PLACE_GEN_STATS);
        for (int i = 0; i < RUNS; i++) {
            ItemStack item  = generate(generator);
            int       count = (has(item, TypedStat.Type.DURABILITY) ? 1 : 0) + (has(item, TypedStat.Type.LOOT_RATE) ? 1 : 0);
            assertEquals(1, count, "Exactly one 100% stat should fit in maximum 1 (run " + i + ")");
        }
    }

    @Test
    void hundredPercentStat_bringsItsDependentStat() {
        IAttributeGenerator generator = generator(item("hundred_dependent"), ItemGeneratorManager.PLACE_GEN_STATS);
        for (int i = 0; i < RUNS; i++) {
            ItemStack item = generate(generator);
            assertTrue(has(item, TypedStat.Type.CRITICAL_RATE), "Critical rate (100%) missing on run " + i);
            assertTrue(has(item, TypedStat.Type.CRITICAL_DAMAGE), "Dependent critical damage missing on run " + i);
        }
    }

    @Test
    void hundredPercentSocket_alwaysAppears() {
        String placeholder = ItemGeneratorManager.PLACE_GEN_SOCKETS.replace("%TYPE%", "GEM");
        IAttributeGenerator generator = generator(item("hundred_socket"), placeholder);
        SocketAttribute     common    = ItemStats.getSocket(SocketAttribute.Type.GEM, "common");
        assertNotNull(common);
        for (int i = 0; i < RUNS; i++) {
            int amount = common.getAmount(generate(generator));
            assertTrue(amount >= 1 && amount <= 2, "Expected 1-2 common gem sockets, got " + amount + " on run " + i);
        }
    }

    @Test
    void hundredPercentAbilities_allAppear() {
        AbilityGenerator generator =
                new AbilityGenerator(plugin, item("hundred_skills"), ItemGeneratorManager.PLACE_GEN_ABILITY);
        for (int i = 0; i < RUNS; i++) {
            Set<String> abilities = AbilityGenerator.getAbilities(generate(generator)).keySet();
            assertTrue(abilities.containsAll(Set.of("always_a", "always_b")),
                    "Both 100% abilities should appear, got " + abilities + " on run " + i);
        }
    }

    // ---------------------------------------------------------------- #394

    private int countLootRate(String id) {
        IAttributeGenerator generator = generator(item(id), ItemGeneratorManager.PLACE_GEN_STATS);
        int                 found     = 0;
        for (int i = 0; i < RUNS; i++) {
            if (has(generate(generator), TypedStat.Type.LOOT_RATE)) found++;
        }
        return found;
    }

    @Test
    void minimumOne_alwaysRollsTheOnlyPossibleStat() {
        assertEquals(RUNS, countLootRate("one_min"));
    }

    @Test
    void minimumZero_zeroChanceStatsDoNotUseUpRolls() {
        // Maximum 1, so half the items get one roll, and that roll passes the 50% chance half the time.
        // The other item stats are in the generator with chance 0 and must not take the roll.
        int found = countLootRate("zero_min");
        assertTrue(found > RUNS * 0.15 && found < RUNS * 0.35,
                "Expected loot rate on about 25% of items, was " + found + "/" + RUNS);
    }
}
