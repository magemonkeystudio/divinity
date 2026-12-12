package studio.magemonkey.divinity.modules.list.itemgenerator.editor.trimmings;

import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.trim.TrimPattern;
import studio.magemonkey.codex.manager.api.menu.Slot;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.AbstractEditorGUI;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.EditorGUI;

public class TrimmingPatternsGUI extends AbstractEditorGUI {
    private final TrimmingListGUI.TrimmingEntry entry;

    public TrimmingPatternsGUI(Player player,
                               ItemGeneratorReference itemGenerator,
                               TrimmingListGUI.TrimmingEntry entry) {
        super(player,
                6,
                "Editor/" + EditorGUI.ItemType.ARMOR_TRIMINGS.getTitle(),
                itemGenerator);
        this.entry = entry;
    }

    @Override
    public void setContents() {
        int i = 0;
        for (TrimPattern pattern : Registry.TRIM_PATTERN) {
            i = nextListSlot(i);
            if (i == 1) {
                setSlot(i, new Slot(createItem(Material.CRAFTING_TABLE,
                        "&eAny")) {
                    @Override
                    public void onLeftClick() {
                        itemGenerator.getConfig().remove(TrimmingListGUI.getPath(entry.getArmorTrim()));
                        entry.setArmorTrim(new TrimmingListGUI.ArmorTrim(entry.getArmorTrim().getMaterial(), null));
                        itemGenerator.getConfig().set(TrimmingListGUI.getPath(entry.getArmorTrim()), entry.getWeight());
                        saveAndReopen();
                        close();
                    }
                });
                i++;
            }
            String name = pattern.getKey().getKey();
            setSlot(i, new Slot(createItem(TrimmingGUI.fromPattern(pattern),
                    "&e" + name.substring(0, 1).toUpperCase() + name.substring(1))) {
                @Override
                public void onLeftClick() {
                    itemGenerator.getConfig().remove(TrimmingListGUI.getPath(entry.getArmorTrim()));
                    entry.setArmorTrim(new TrimmingListGUI.ArmorTrim(entry.getArmorTrim().getMaterial(), pattern));
                    itemGenerator.getConfig().set(TrimmingListGUI.getPath(entry.getArmorTrim()), entry.getWeight());
                    saveAndReopen();
                    close();
                }
            });
        }
        setPageButtons();
    }
}
