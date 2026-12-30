package studio.magemonkey.divinity.modules.list.itemgenerator.api;

import org.jetbrains.annotations.NotNull;
import studio.magemonkey.codex.config.api.JYML;
import studio.magemonkey.codex.util.StringUT;
import studio.magemonkey.codex.util.NumberUT;
import studio.magemonkey.codex.util.random.Rnd;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.modules.list.itemgenerator.ItemGeneratorManager.GeneratorItem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public abstract class AbstractAttributeGenerator implements IAttributeGenerator {

    private static final char SECTION_SIGN = '\u00A7';

    protected Divinity      plugin;
    protected GeneratorItem generatorItem;

    protected       int          minAmount;
    protected       int          maxAmount;
    protected       List<String> loreFormat;
    protected final String       placeholder;

    public AbstractAttributeGenerator(
            @NotNull Divinity plugin,
            @NotNull GeneratorItem generatorItem,
            @NotNull String placeholder) {
        this.plugin = plugin;
        this.generatorItem = generatorItem;
        this.placeholder = placeholder;
    }

    @Override
    public final int getMaxAmount() {
        return this.maxAmount;
    }

    @Override
    public final int getMinAmount() {
        return this.minAmount;
    }

    @Override
    @NotNull
    public final List<String> getLoreFormat() {
        return this.loreFormat;
    }

    @Override
    @NotNull
    public final String getPlaceholder() {
        return this.placeholder;
    }

    /**
     * Reads a lore format and returns it colored, for use on items. Placeholders missing from the list are
     * appended and saved. The config keeps the user's {@code &} codes: only the returned copy is colored, so
     * the file never gets {@code §} codes, which the in-game editor cannot display. {@code §} codes saved by
     * older versions are turned back into {@code &} codes.
     *
     * @param cfg          The generator item config.
     * @param path         Path of the lore format list.
     * @param placeholders Placeholders that must be in the list.
     * @return The colored lore format.
     */
    @NotNull
    protected static List<String> loadLoreFormat(@NotNull JYML cfg,
                                                 @NotNull String path,
                                                 @NotNull Collection<String> placeholders) {
        List<String> raw     = new ArrayList<>(cfg.getStringList(path));
        boolean      changed = false;
        for (int i = 0; i < raw.size(); i++) {
            String line = raw.get(i);
            if (line.indexOf(SECTION_SIGN) >= 0) {
                raw.set(i, line.replace(SECTION_SIGN, '&'));
                changed = true;
            }
        }
        for (String placeholder : placeholders) {
            if (!raw.contains(placeholder)) {
                raw.add(placeholder);
                changed = true;
            }
        }
        if (changed) cfg.set(path, raw);
        return StringUT.color(new ArrayList<>(raw));
    }

    protected static double[] rollRange(double min, double max, DamageInformation values) {
        double first = min;
        double second = max;
        if (!values.isFlatRange()) {
            if (values.isRound()) {
                first = rollInteger(min, max);
                second = rollInteger(min, max);
            } else {
                first = NumberUT.round(Rnd.getDouble(min, max));
                second = NumberUT.round(Rnd.getDouble(min, max));
            }
        }
        return new double[]{Math.min(first, second), Math.max(first, second)};
    }

    /**
     * Rolls a whole number between two bounds, both included, with every whole number equally likely.
     * Bounds that are not whole numbers (after level scaling or material modifiers) are narrowed to the whole
     * numbers inside them. If no whole number lies between the bounds, a value between them is rounded instead.
     *
     * @param min One bound.
     * @param max The other bound.
     * @return The rolled value.
     */
    public static long rollInteger(double min, double max) {
        if (min > max) {
            double temp = min;
            min = max;
            max = temp;
        }
        // Tolerate floating point noise from scaling, e.g. 2.9999999999 or 3.0000000001 for 3.
        long low  = (long) Math.ceil(min - 1e-9);
        long high = (long) Math.floor(max + 1e-9);
        if (low > high) return Math.round(Rnd.getDouble(min, max));
        return low + (long) Math.floor(Rnd.nextDouble() * (high - low + 1));
    }
}
