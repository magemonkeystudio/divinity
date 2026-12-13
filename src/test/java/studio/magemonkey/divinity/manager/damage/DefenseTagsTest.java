package studio.magemonkey.divinity.manager.damage;

import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import studio.magemonkey.codex.registry.AttributeRegistry;
import studio.magemonkey.codex.registry.BuffRegistry;
import studio.magemonkey.codex.registry.provider.AttributeProvider;
import studio.magemonkey.codex.registry.provider.BuffProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DefenseTagsTest extends CombatTestBase {

    /** Every name a defense value or a hit is scaled by, for a melee hit of fire and physical. */
    private List<String> askedFor(Map<String, Double> attributeValues) {
        List<String>      calls      = new ArrayList<>();
        AttributeProvider attributes = (name, entity, value) -> {
            calls.add("attribute " + name);
            return value + attributeValues.getOrDefault(name, 0D);
        };
        BuffProvider buffs = new BuffProvider() {
            @Override
            public double scaleValue(String name, @NotNull LivingEntity entity, double value) {
                calls.add("buff " + name);
                return value;
            }

            @Override
            public double scaleDamageForDefense(String name, @NotNull LivingEntity entity, double damage) {
                calls.add("shield " + name);
                return damage;
            }
        };
        attacker.getInventory().setItemInMainHand(weapon(Map.of("fire", 20D, "physical", 20D)));
        victim.getInventory().setChestplate(armor(Map.of("fire", 10D, "physical", 10D)));
        refresh(attacker);
        refresh(victim);

        AttributeRegistry.registerProvider(attributes);
        BuffRegistry.registerProvider(buffs);
        try {
            Bukkit.getPluginManager()
                    .callEvent(meleeEvent(attacker, victim, VANILLA_SWORD_DAMAGE));
        } finally {
            AttributeRegistry.unregisterProvider(attributes);
            BuffRegistry.unregisterProvider(buffs);
        }
        return calls;
    }

    private static void assertAsked(List<String> calls, String... expected) {
        for (String call : expected) {
            assertEquals(1, calls.stream().filter(call::equals).count(), call + " in " + calls);
        }
    }

    @Test
    void attributes_buffsAndShields_areAskedForBothDefenseNames() {
        List<String> calls = askedFor(Map.of());

        assertAsked(calls,
                "attribute DIVINITY_defense_fire",
                "attribute rpgdefense-fire",
                "attribute DIVINITY_defense_physical",
                "attribute DIVINITY_defense_physical-defense",
                "buff DIVINITY_defense_fire",
                "buff rpgdefense-fire",
                "buff DIVINITY_defense_physical",
                "buff physical-defense",
                "shield DIVINITY_defense_fire",
                "shield rpgdefense-fire",
                "shield DIVINITY_fire",
                "shield DIVINITY_defense_physical",
                "shield physical-defense",
                "shield physical-damage",
                "shield DIVINITY_physical");
        // Fabled applies this attribute to the damage itself
        assertEquals(0, calls.stream().filter("attribute physical-defense"::equals).count(), calls.toString());
    }

    @Test
    void attribute_underTheDivinityName_isPreferredAndTheOlderOneIsLeftAlone() {
        List<String> calls = askedFor(Map.of("DIVINITY_defense_fire", 5D, "rpgdefense-fire", 5D));

        assertEquals(0, calls.stream().filter("attribute rpgdefense-fire"::equals).count(), calls.toString());
    }
}
