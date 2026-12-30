package studio.magemonkey.divinity.modules.list.itemgenerator.editor.stats;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import studio.magemonkey.codex.config.api.JYML;
import studio.magemonkey.codex.manager.api.menu.Slot;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.hooks.EHook;
import studio.magemonkey.divinity.hooks.external.FabledHook;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.AbstractEditorGUI;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.EditorGUI;
import studio.magemonkey.divinity.stats.items.ItemStats;
import studio.magemonkey.divinity.stats.items.attributes.api.CustomStat;
import studio.magemonkey.divinity.stats.items.attributes.api.TypedStat;

import java.util.ArrayList;
import java.util.List;

public class StatListGUI extends AbstractEditorGUI {
    private final EditorGUI.ItemType itemType;
    private final String rootPath;

    public StatListGUI(Player player, ItemGeneratorReference itemGenerator, EditorGUI.ItemType itemType) {
        this(player, itemGenerator, itemType, itemType.getPath());
    }
    public StatListGUI(Player player, ItemGeneratorReference itemGenerator, EditorGUI.ItemType itemType, String rootPath) {
        super(player, 6, "Editor/" + itemType.getTitle(), itemGenerator);
        this.itemType = itemType;
        this.rootPath = rootPath;
    }

    @Override
    public void setContents() {
        JYML                 cfg     = itemGenerator.getConfig();
        List<String>         list    = new ArrayList<>();
        ConfigurationSection section = cfg.getConfigurationSection((rootPath + "." + MainStatsGUI.ItemType.LIST.getPath()));
        if (rootPath.startsWith("generator.custom-stats.")) {
            String group = rootPath.substring("generator.custom-stats.".length());
            ItemStats.getCustomGroups().getOrDefault(group, List.of())
                    .forEach(stat -> list.add(stat.getId()));
        } else if (section != null) {
            list.addAll(section.getKeys(false));
        }

        // Every entry gets a slot; Menu#open shows the page asked for
        int i = 0;
        for (String entry : list) {
            i = nextListSlot(i);

            ItemStack itemStack = null;
            switch (this.itemType) {
                case DAMAGE_TYPES: {
                    itemStack = new ItemStack(Material.IRON_SWORD);
                    break;
                }
                case DEFENSE_TYPES: {
                    itemStack = new ItemStack(Material.IRON_CHESTPLATE);
                    break;
                }
                case FABLED_ATTRIBUTES: {
                    FabledHook fabledHook = (FabledHook) Divinity.getInstance().getHook(EHook.SKILL_API);
                    if (fabledHook != null) itemStack = fabledHook.getAttributeIndicator(entry);
                    break;
                }
            }
            if (itemStack == null) {
                itemStack = new ItemStack(Material.PAPER);
            }
            String path = (rootPath + "." + MainStatsGUI.ItemType.LIST.getPath()) + '.' + entry + '.';
            String roundDisplay = this.itemType == EditorGUI.ItemType.FABLED_ATTRIBUTES
                    ? ""
                    : "&bRound: &a" + cfg.getBoolean(path + "round", false);

            List<String> lore = new ArrayList<>(List.of(
                    "&bCurrent:",
                    "&bChance: &a" + cfg.getDouble(path + "chance"),
                    "&bScale by level: &a" + cfg.getDouble(path + "scale-by-level"),
                    "&bMinimum value: &a" + cfg.getDouble(path + "min"),
                    "&bMaximum value: &a" + cfg.getDouble(path + "max"),
                    "&bFlat range: &a" + cfg.getBoolean(path + "flat-range"),
                    roundDisplay));
            if (rootPath.startsWith("generator.custom-stats.")) {
                TypedStat stat = ItemStats.getCustomStat(entry);
                if (stat instanceof CustomStat) {
                    String attribute = ((CustomStat) stat).getAttribute();
                    lore.add("&bAttribute: &a" + (attribute.isEmpty() ? "None" : attribute));
                }
            }
            lore.add("");
            lore.add("&eModify");
            createItem(itemStack, "&e" + entry, lore);
            setSlot(i, new Slot(itemStack) {
                @Override
                public void onLeftClick() {
                    openSubMenu(new StatGUI(player,
                            itemGenerator,
                            itemType,
                            (rootPath + "." + MainStatsGUI.ItemType.LIST.getPath()) + '.' + entry));
                }
            });

        }
        if (rootPath.startsWith("generator.custom-stats.")) {
            String group = rootPath.substring("generator.custom-stats.".length());
            setSlot(nextListSlot(i), new Slot(createItem(Material.REDSTONE, "&eAdd new stat")) {
                @Override public void onLeftClick() {
                    createNamedCustomEntry("stat", (id, name) -> Divinity.getInstance().cfg().createCustomStat(group, id, name));
                }
            });
        }
        setPageButtons();
    }
}
