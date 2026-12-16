package studio.magemonkey.divinity.stats.items.attributes;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import studio.magemonkey.divinity.config.EngineCfg;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DamageAttributeSignTest {
    @BeforeEach
    void setUp() {
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_POSITIVE = "§a+";
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_NEGATIVE = "§c";
    }

    @AfterEach
    void tearDown() {
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_ENABLED = false;
    }

    @Test
    void offByDefaultLeavesTheNumberAlone() {
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_ENABLED = false;
        assertEquals("5", DamageAttribute.withSign(5, "5"));
        assertEquals("-3", DamageAttribute.withSign(-3, "-3"));
    }

    @Test
    void positiveGetsThePositiveSign() {
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_ENABLED = true;
        assertEquals("§a+5", DamageAttribute.withSign(5, "5"));
    }

    @Test
    void negativeKeepsItsMinusAndGetsTheColour() {
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_ENABLED = true;
        assertEquals("§c-3", DamageAttribute.withSign(-3, "-3"));
    }

    @Test
    void zeroIsLeftAlone() {
        EngineCfg.LORE_STYLE_DAMAGE_SIGN_ENABLED = true;
        assertEquals("0", DamageAttribute.withSign(0, "0"));
    }
}
