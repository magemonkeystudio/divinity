package studio.magemonkey.divinity.stats.items.requirements;

import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import studio.magemonkey.divinity.stats.items.requirements.user.ClassConditions;
import studio.magemonkey.divinity.stats.items.requirements.user.ClassRequirement;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ClassConditionsTest {
    @Test
    void plainListStaysAsItWas() {
        String[] value = {"Warrior", "Cleric"};
        assertFalse(ClassConditions.isExtended(value));
        assertArrayEquals(value, ClassConditions.decode(value).encode());
    }

    @Test
    void extendedFormSurvivesStorageAndConfig() {
        ClassConditions conditions = ClassConditions.fromConfig("and",
                List.of(Map.of("class", "Warrior", "min", 10, "max", 20), Map.of("class", "Cleric")));
        String[] value = conditions.encode();
        assertTrue(ClassConditions.isExtended(value));
        assertEquals(conditions.getEntries(), ClassConditions.decode(value).getEntries());
        assertEquals(conditions.getEntries(),
                ClassConditions.fromConfig("AND", conditions.toConfig()).getEntries());
    }

    @Test
    void levelsAndModes() {
        ClassConditions both = ClassConditions.fromConfig("AND",
                List.of(Map.of("class", "a", "min", 10), Map.of("class", "b", "min", 5, "max", 8)));
        assertTrue(both.matches(e -> e.name().equals("a") ? 30 : 8));
        assertFalse(both.matches(e -> e.name().equals("a") ? 30 : 9));
        ClassConditions any = new ClassConditions(ClassConditions.Mode.OR, both.getEntries());
        assertTrue(any.matches(e -> e.name().equals("a") ? 10 : -1));
        assertFalse(any.matches(e -> -1));
    }

    @Test
    void rejectsBadRanges() {
        assertThrows(IllegalArgumentException.class, () -> new ClassConditions.Entry("a", 5, 4, false));
    }

    @Test
    void originalConfigPreservesNamesAndWhitespace() {
        MemoryConfiguration cfg = new MemoryConfiguration();
        cfg.set("class.1", "Warrior, @Cleric,Group:Crafter");
        String[] stored = ClassRequirement.readConfig(cfg, "class.1");
        assertArrayEquals(new String[]{"Warrior", " @Cleric", "Group:Crafter"}, stored);
        assertFalse(ClassConditions.isExtended(stored));
        assertArrayEquals(stored, ClassConditions.decode(stored).encode());
    }

    @Test
    void anyLevelNewFabledRequirementStaysExtended() {
        MemoryConfiguration cfg = new MemoryConfiguration();
        cfg.set("class.1.mode", "OR");
        cfg.set("class.1.classes", List.of(Map.of("class", "Craft:Alchemist")));
        String[] stored = ClassRequirement.readConfig(cfg, "class.1");
        assertTrue(ClassConditions.isExtended(stored));
        ClassConditions conditions = ClassConditions.decode(stored);
        assertEquals("Craft:Alchemist", conditions.getEntries().get(0).name());
        assertTrue(conditions.matches(e -> 0));
        assertFalse(conditions.matches(e -> -1));
    }

    @Test
    void oldNamesStartingWithAtDoNotBecomeExtended() {
        String[] old = {"@Warrior", "Mage"};
        assertFalse(ClassConditions.isExtended(old));
        assertArrayEquals(old, ClassConditions.decode(old).encode());
    }

    @Test
    void emptyStructuredListRemovesRequirement() {
        assertArrayEquals(new String[0], ClassConditions.fromConfig("OR", List.of()).encode());
    }

    @Test
    void malformedDataIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ClassConditions.decode(ClassConditions.invalid()));
        assertThrows(IllegalArgumentException.class, () -> ClassConditions.fromConfig("OR",
                List.of(Map.of("class", "a", "include-subclasses", "maybe"))));
        assertThrows(IllegalArgumentException.class, () -> new ClassConditions.Entry("a", 0, 10, false));
    }

}
