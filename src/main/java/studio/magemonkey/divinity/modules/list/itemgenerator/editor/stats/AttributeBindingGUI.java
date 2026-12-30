package studio.magemonkey.divinity.modules.list.itemgenerator.editor.stats;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import studio.magemonkey.codex.manager.api.menu.Slot;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.hooks.EHook;
import studio.magemonkey.divinity.hooks.external.FabledHook;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.AbstractEditorGUI;
import studio.magemonkey.divinity.stats.items.AttributeBindings;
import studio.magemonkey.divinity.stats.items.ItemStats;
import studio.magemonkey.divinity.stats.items.api.ItemLoreStat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Uses the same menu, slots and pagination as the original bonus-stat picker. */
public final class AttributeBindingGUI extends AbstractEditorGUI {
    private enum Category {
        MINECRAFT("Minecraft Attributes", Material.GOLDEN_APPLE),
        DAMAGE("Divinity Damage", Material.IRON_SWORD),
        DEFENSE("Divinity Defense", Material.IRON_CHESTPLATE),
        STATS("Divinity Stats", Material.OAK_SIGN),
        FABLED("Fabled Attributes", Material.BOOK);
        final String title;
        final Material material;
        Category(String title, Material material) { this.title = title; this.material = material; }
    }
    private static final class Entry {
        final String key, name;
        final ItemStack icon;
        Entry(String key, String name, ItemStack icon) { this.key = key; this.name = name; this.icon = icon; }
    }
    private final String statId;
    private final Category category;

    public AttributeBindingGUI(Player player, ItemGeneratorReference generator, String statId) {
        this(player, generator, statId, null);
    }

    private AttributeBindingGUI(Player player, ItemGeneratorReference generator, String statId, Category category) {
        super(player, 6, "Editor/" + (category == null ? "Attribute" : category.title), generator);
        this.statId = statId;
        this.category = category;
    }

    private FabledHook hook() {
        Object hook = Divinity.getInstance().getHook(EHook.SKILL_API);
        return hook instanceof FabledHook && ((FabledHook) hook).isFabledLoaded() ? (FabledHook) hook : null;
    }

    @Override public void setContents() {
        int slot = 0;
        if (category == null) {
            setSlot(nextListSlot(slot), new Slot(createItem(Material.BARRIER, "&eNone", "&7Remove the binding")) {
                @Override public void onLeftClick() {
                    Divinity.getInstance().cfg().setCustomAttribute(statId, "");
                    close();
                }
            });
            slot = nextListSlot(slot);
            for (Category type : Category.values()) {
                if (type == Category.FABLED && hook() == null) continue;
                slot = nextListSlot(slot);
                setSlot(slot, new Slot(createItem(type.material, "&e" + type.title, "&6Left-Click: &eSelect")) {
                    @Override public void onLeftClick() {
                        openSubMenu(new AttributeBindingGUI(player, itemGenerator, statId, type));
                    }
                });
            }
        } else {
            List<Entry> entries = new ArrayList<>();
            switch (category) {
                case MINECRAFT:
                    AttributeBindings.minecraftAttributes().forEach((key, value) ->
                            entries.add(new Entry(key, key, new ItemStack(category.material))));
                    break;
                case DAMAGE:
                    ItemStats.getDamages().forEach(stat -> entry(entries, stat));
                    break;
                case DEFENSE:
                    ItemStats.getDefenses().forEach(stat -> entry(entries, stat));
                    break;
                case STATS:
                    ItemStats.getStats().forEach(stat -> {
                        if (stat instanceof ItemLoreStat<?>) entry(entries, (ItemLoreStat<?>) stat);
                    });
                    break;
                case FABLED:
                    FabledHook hook = hook();
                    if (hook != null) hook.getAttributes().forEach(stat -> {
                        ItemStack icon = hook.getAttributeIndicator(stat.getId());
                        entries.add(new Entry(AttributeBindings.target(stat), stat.getName(),
                                icon == null ? new ItemStack(category.material) : icon.clone()));
                    });
                    break;
            }
            entries.sort(Comparator.comparing(entry -> entry.key));
            for (Entry entry : entries) {
                slot = nextListSlot(slot);
                setSlot(slot, new Slot(createItem(entry.icon, "&e" + entry.name, "&7" + entry.key,
                        "&6Left-Click: &eSelect")) {
                    @Override public void onLeftClick() {
                        Divinity.getInstance().cfg().setCustomAttribute(statId, entry.key);
                        close(2);
                    }
                });
            }
        }
        setPageButtons();
    }

    private void entry(List<Entry> entries, ItemLoreStat<?> stat) {
        entries.add(new Entry(AttributeBindings.target(stat), stat.getName(), new ItemStack(category.material)));
    }
}
