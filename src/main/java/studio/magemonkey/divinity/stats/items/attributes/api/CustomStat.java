package studio.magemonkey.divinity.stats.items.attributes.api;

public final class CustomStat extends SimpleStat {
    private final boolean percent, negative;
    private String attribute = "";
    public String getAttribute() { return attribute; }
    public void setAttribute(String attribute) { this.attribute = attribute; }
    public boolean generatesRange() { return attribute.startsWith("divinity:damage:"); }
    public boolean hasRange(org.bukkit.inventory.ItemStack item, org.bukkit.entity.Player player) {
        return getAllRaw(item).stream().anyMatch(b -> b.getValue().length == 2 && b.meetsRequirement(player));
    }
    public java.util.List<java.util.function.BiFunction<Boolean, Double, Double>> getBoundary(
            org.bukkit.inventory.ItemStack item, org.bukkit.entity.Player player, int boundary) {
        return get(item, player, boundary, false);
    }
    public java.util.List<java.util.function.BiFunction<Boolean, Double, Double>> getBoundarySection(
            org.bukkit.inventory.ItemStack item, org.bukkit.entity.Player player, int boundary, int section) {
        return get(item, player, boundary, false, section);
    }
    public CustomStat(String id, String name, String format, double cap, boolean percent, boolean negative,
                      String positiveSign, String negativeSign) {
        super(id, name, format, cap);
        this.percent = percent;
        this.negative = negative;
        this.setSigns(new StatSign(positiveSign, negativeSign));
    }
    @Override public ItemType getItemType() { return ItemType.BOTH; }
    @Override public boolean isPercent() { return percent; }
    @Override public boolean canBeNegative() { return negative; }
    @Override public Type getDependStat() { return null; }
}
