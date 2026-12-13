package studio.magemonkey.divinity.manager.damage;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import studio.magemonkey.codex.util.EffectUT;
import studio.magemonkey.divinity.manager.effects.main.BleedEffect;
import studio.magemonkey.divinity.stats.items.attributes.stats.BleedStat;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

class BleedDamageTypeTest extends CombatTestBase {

    private Map<String, Double> bleedTick(String damageType) {
        victim.getInventory().setChestplate(armor(Map.of("physical", 10D)));
        refresh(victim);
        new BleedEffect.Builder(10, 1.25, entity -> 10D).withDamageType(damageType).build().applyTo(victim);
        // The bleed plays particles, which MockBukkit does not implement
        try (MockedStatic<EffectUT> ignored = mockStatic(EffectUT.class)) {
            server.getScheduler().performOneTick();
        }
        return damagesOf(victim);
    }

    @Test
    void bleed_withoutADamageType_isReducedByPhysicalDefense() {
        assertEquals(Map.of("physical", 8D), bleedTick(null));
        assertEquals(8D, victim.lastEvent.getFinalDamage(), DELTA);
    }

    @Test
    void bleed_withADamageType_isOnlyReducedByThatTypesDefense() {
        assertEquals(Map.of("magical", 10D), bleedTick("magical"));
        assertEquals(10D, victim.lastEvent.getFinalDamage(), DELTA);
    }

    @Test
    void bleed_withADamageType_isStillReducedByTheDefenseThatBlocksIt() {
        victim.getInventory().setChestplate(armor(Map.of("magical", 10D)));
        refresh(victim);
        // Through the stat, so that its damage type has to reach the effect
        new BleedStat("Bleed", "%value%", -1, "%damage% * 0.5", false, 10, "magical").bleed(victim, 20);
        try (MockedStatic<EffectUT> ignored = mockStatic(EffectUT.class)) {
            server.getScheduler().performOneTick();
        }

        assertEquals(Map.of("magical", 8D), damagesOf(victim));
        assertEquals(8D, victim.lastEvent.getFinalDamage(), DELTA);
    }
}
