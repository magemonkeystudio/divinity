package studio.magemonkey.divinity.modules.list.itemgenerator.editor.stats;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import studio.magemonkey.codex.manager.api.menu.Slot;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.AbstractEditorGUI;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.EditorGUI;
import studio.magemonkey.divinity.stats.items.ItemStats;
public class CustomGroupsGUI extends AbstractEditorGUI {
    public CustomGroupsGUI(Player player, ItemGeneratorReference itemGenerator) {
        super(player, 6, "Editor/Custom Stats", itemGenerator);
    }
    @Override public void setContents() {
        int i = 0;
        for (String group : ItemStats.getCustomGroups().keySet()) {
            i = nextListSlot(i);
            setSlot(i, new Slot(createItem(Material.BOOK, ItemStats.getCustomGroupName(group), "&eModify")) {
                @Override public void onLeftClick() {
                    openSubMenu(new MainStatsGUI(player, itemGenerator, EditorGUI.ItemType.ITEM_STATS, "generator.custom-stats." + group));
                }
            });
        }
        setSlot(nextListSlot(i), new Slot(createItem(Material.REDSTONE, "&eAdd new group")) {
            @Override public void onLeftClick() {
                createCustomEntry("group", id -> studio.magemonkey.divinity.Divinity.getInstance().cfg().createCustomGroup(id));
            }
        });
        setPageButtons();
    }
}
