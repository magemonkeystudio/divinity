package studio.magemonkey.divinity.modules.list.itemgenerator.editor.stats;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import studio.magemonkey.codex.manager.api.menu.Slot;
import studio.magemonkey.codex.util.StringUT;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.AbstractEditorGUI;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.EditorGUI;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.LoreGUI;

public class MainStatsGUI extends AbstractEditorGUI {
    private final EditorGUI.ItemType itemType;
    private final String rootPath;

    public MainStatsGUI(Player player, ItemGeneratorReference itemGenerator, EditorGUI.ItemType itemType) {
        this(player, itemGenerator, itemType, itemType.getPath());
    }
    public MainStatsGUI(Player player, ItemGeneratorReference itemGenerator, EditorGUI.ItemType itemType, String rootPath) {
        super(player, 1, "Editor/" + itemType.getTitle(), itemGenerator);
        this.itemType = itemType;
        this.rootPath = rootPath;
    }

    @Override
    public void setContents() {
        setSlot(0, new Slot(createItem(Material.BROWN_MUSHROOM,
                "&eMinimum " + this.itemType.getTitle(),
                "&bCurrent: &a" + itemGenerator.getConfig().getInt((rootPath + "." + ItemType.MINIMUM.getPath())),
                "&6Left-Click: &eSet",
                "&6Shift-Left-Click: &eDecrease",
                "&6Shift-Right-Click: &eIncrease",
                "&6Right-Click: &eSet to default value")) {
            @Override
            public void onShiftLeftClick() {
                String path = (rootPath + "." + ItemType.MINIMUM.getPath());
                itemGenerator.getConfig().set(path, Math.max(0, itemGenerator.getConfig().getInt(path) - 1));
                saveAndReopen();
            }

            @Override
            public void onShiftRightClick() {
                String path = (rootPath + "." + ItemType.MINIMUM.getPath());
                itemGenerator.getConfig().set(path, Math.max(0, itemGenerator.getConfig().getInt(path) + 1));
                saveAndReopen();
            }

            @Override
            public void onLeftClick() {
                sendSetMessage(ItemType.MINIMUM.getPath() + " " + itemType.getTitle(),
                        String.valueOf(itemGenerator.getConfig().getInt((rootPath + "." + ItemType.MINIMUM.getPath()))),
                        s -> {
                            int minimum = Integer.parseInt(s);
                            if (minimum >= 0) {
                                itemGenerator.getConfig().set((rootPath + "." + ItemType.MINIMUM.getPath()), minimum);
                            } else {
                                throw new IllegalArgumentException();
                            }
                            saveAndReopen();
                        });
            }

            @Override
            public void onRightClick() {
                itemGenerator.getConfig().set((rootPath + "." + ItemType.MINIMUM.getPath()), 0);
                saveAndReopen();
            }
        });
        setSlot(1, new Slot(createItem(Material.RED_MUSHROOM,
                "&eMaximum " + this.itemType.getTitle(),
                "&bCurrent: &a" + itemGenerator.getConfig().getInt((rootPath + "." + ItemType.MAXIMUM.getPath())),
                "&6Left-Click: &eSet",
                "&6Shift-Left-Click: &eDecrease",
                "&6Shift-Right-Click: &eIncrease",
                "&6Right-Click: &eSet to default value")) {
            @Override
            public void onShiftLeftClick() {
                String path = (rootPath + "." + ItemType.MAXIMUM.getPath());
                itemGenerator.getConfig().set(path, Math.max(0, itemGenerator.getConfig().getInt(path) - 1));
                saveAndReopen();
            }

            @Override
            public void onShiftRightClick() {
                String path = (rootPath + "." + ItemType.MAXIMUM.getPath());
                itemGenerator.getConfig().set(path, Math.max(0, itemGenerator.getConfig().getInt(path) + 1));
                saveAndReopen();
            }

            @Override
            public void onLeftClick() {
                sendSetMessage(ItemType.MAXIMUM.getPath() + " " + itemType.getTitle(),
                        String.valueOf(itemGenerator.getConfig().getInt((rootPath + "." + ItemType.MAXIMUM.getPath()))),
                        s -> {
                            int maximum = Integer.parseInt(s);
                            if (maximum >= 0) {
                                itemGenerator.getConfig().set((rootPath + "." + ItemType.MAXIMUM.getPath()), maximum);
                            } else {
                                throw new IllegalArgumentException();
                            }
                            saveAndReopen();
                        });
            }

            @Override
            public void onRightClick() {
                itemGenerator.getConfig().set((rootPath + "." + ItemType.MAXIMUM.getPath()), 0);
                saveAndReopen();
            }
        });
        setSlot(2, new Slot(createItem(Material.WRITABLE_BOOK,
                "&eLore format",
                StringUT.replace(CURRENT_PLACEHOLDER,
                        itemGenerator.getConfig().getStringList((rootPath + "." + ItemType.LORE.getPath())),
                        "&bCurrent:",
                        "&a----------",
                        "&f%current%",
                        "&a----------",
                        "&6Left-Click: &eModify",
                        "&6Right-Click: &eSet to default value"))) {
            @Override
            public void onLeftClick() {
                openSubMenu(new LoreGUI(player, title + " lore", itemGenerator, (rootPath + "." + ItemType.LORE.getPath())));
            }

            @Override
            public void onRightClick() {
                setDefault((rootPath + "." + ItemType.LORE.getPath()));
                saveAndReopen();
            }
        });
        Material material;
        switch (this.itemType) {
            case DAMAGE_TYPES: {
                material = Material.IRON_SWORD;
                break;
            }
            case DEFENSE_TYPES: {
                material = Material.IRON_CHESTPLATE;
                break;
            }
            case FABLED_ATTRIBUTES: {
                material = Material.BOOK;
                break;
            }
            default: {
                material = Material.PAPER;
                break;
            }
        }
        setSlot(3, new Slot(createItem(material,
                "&eList of " + this.itemType.getTitle(),
                "&eModify")) {
            @Override
            public void onLeftClick() {
                openSubMenu(new StatListGUI(player, itemGenerator, itemType, rootPath));
            }
        });
    }

    public enum ItemType {
        MINIMUM("minimum"),
        MAXIMUM("maximum"),
        LORE("lore-format"),
        LIST("list"),
        ;

        private final String path;

        ItemType(String path) {this.path = path;}

        public String getPath() {return path;}

        public String getPath(EditorGUI.ItemType itemType) {return itemType.getPath() + '.' + path;}
    }
}
