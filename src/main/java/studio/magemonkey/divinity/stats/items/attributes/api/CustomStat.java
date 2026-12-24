package studio.magemonkey.divinity.stats.items.attributes.api;

public final class CustomStat extends SimpleStat {
    private final boolean percent, negative;
    public CustomStat(String id, String name, String format, double cap, boolean percent, boolean negative) {
        super(id, name, format, cap);
        this.percent = percent;
        this.negative = negative;
    }
    @Override public ItemType getItemType() { return ItemType.BOTH; }
    @Override public boolean isPercent() { return percent; }
    @Override public boolean canBeNegative() { return negative; }
    @Override public Type getDependStat() { return null; }
}
