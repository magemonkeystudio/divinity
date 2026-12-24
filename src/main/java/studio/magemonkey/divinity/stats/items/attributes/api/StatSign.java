package studio.magemonkey.divinity.stats.items.attributes.api;

import studio.magemonkey.codex.util.NumberUT;

/** Individual lore signs; default delegates to the original formatter. */
public final class StatSign {
    public static final StatSign DEFAULT = new StatSign("default", "default");
    private final String positive;
    private final String negative;

    public StatSign(String positive, String negative) {
        this.positive = positive;
        this.negative = negative;
    }

    public String get(double value) {
        return value > 0 ? positive : value < 0 ? negative : "default";
    }

    public static String format(double value, String sign) {
        return "default".equals(sign) ? NumberUT.format(value) : sign + NumberUT.format(Math.abs(value));
    }
}
