package studio.magemonkey.divinity.modules.list.itemgenerator.editor;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import studio.magemonkey.codex.manager.api.menu.Slot;

import java.util.ArrayList;
import java.util.List;

public class LoreGUI extends AbstractEditorGUI {
    private static final String HINT = " (type [blank] for an empty line)";

    private final String path;

    public LoreGUI(Player player, String title, ItemGeneratorReference itemGenerator, String path) {
        super(player, 6, title, itemGenerator);
        this.path = path;
    }

    @Override
    public void setContents() {
        List<String> lore = new ArrayList<>(itemGenerator.getConfig().getStringList(path));
        lore.add(null);
        int i = 0;
        for (int j = 0; j < lore.size(); j++) {
            i = nextListSlot(i);
            String loreLine = lore.get(j);
            int    k        = j;
            setSlot(i, loreLine == null ?
                    new Slot(createItem(Material.REDSTONE, "&eAdd new lore line")) {
                        @Override
                        public void onLeftClick() {
                            lore.add("");
                            sendSetMessage("lore line " + k + HINT,
                                    null,
                                    s -> {
                                        lore.set(k, parseLine(s));
                                        itemGenerator.getConfig().set(path, lore);
                                        saveAndReopen();
                                    });
                        }
                    } :
                    new Slot(createItem(Material.WRITABLE_BOOK,
                            loreLine.isEmpty() ? "&7(blank line)" : loreLine,
                            "&6Left-Click: &eSet",
                            "&6Shift-Left-Click: &eAdd to left",
                            "&6Shift-Right-Click: &eAdd to right",
                            "&6Right-Click: &eRemove")) {
                        @Override
                        public void onShiftLeftClick() {
                            lore.add(k, "");
                            sendSetMessage("lore line " + k + HINT,
                                    null,
                                    s -> {
                                        lore.set(k, parseLine(s));
                                        itemGenerator.getConfig().set(path, lore);
                                        saveAndReopen();
                                    });
                        }

                        @Override
                        public void onShiftRightClick() {
                            lore.add(k + 1, "");
                            sendSetMessage("lore line " + (k + 1) + HINT,
                                    null,
                                    s -> {
                                        lore.set(k + 1, parseLine(s));
                                        itemGenerator.getConfig().set(path, lore);
                                        saveAndReopen();
                                    });
                        }

                        @Override
                        public void onLeftClick() {
                            sendSetMessage("lore line " + k + HINT,
                                    lore.get(k),
                                    s -> {
                                        lore.set(k, parseLine(s));
                                        itemGenerator.getConfig().set(path, lore);
                                        saveAndReopen();
                                    });
                        }

                        @Override
                        public void onRightClick() {
                            lore.remove(k);
                            itemGenerator.getConfig().set(path, lore);
                            saveAndReopen();
                        }
                    });
        }
        lore.remove(lore.size() - 1);
        setPageButtons();
    }

    /**
     * Chat can't send an empty message, so an empty lore line is typed as {@code [blank]}
     * ({@code ''} and {@code ""} also work, matching how it looks in the YAML file).
     */
    static String parseLine(String input) {
        String s = input.strip();
        if (s.equalsIgnoreCase("[blank]") || s.equals("''") || s.equals("\"\"")) return "";
        return input;
    }
}
