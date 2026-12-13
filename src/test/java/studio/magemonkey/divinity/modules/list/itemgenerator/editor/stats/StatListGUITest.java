package studio.magemonkey.divinity.modules.list.itemgenerator.editor.stats;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import studio.magemonkey.codex.config.api.JYML;
import studio.magemonkey.codex.manager.api.menu.Slot;
import studio.magemonkey.divinity.modules.list.itemgenerator.ItemGeneratorManager;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.AbstractEditorGUI;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.EditorGUI;
import studio.magemonkey.divinity.testutil.MockedTest;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The stat list of the item generator editor (Fabled attributes, damage and defense types) has to show every
 * entry, however many pages that takes (divinity#395).
 */
class StatListGUITest extends MockedTest {
    private static final int SIZE = 54;

    private PlayerMock  player;
    private StatListGUI gui;

    @BeforeEach
    void openEditor() {
        player = genPlayer("Editor");
    }

    @AfterEach
    void closeEditor() {
        if (gui != null) gui.shutdown();
        gui = null;
    }

    private StatListGUI statList(int entries) throws Exception {
        File file = Files.createTempFile("stat-list", ".yml").toFile();
        file.deleteOnExit();
        JYML   cfg  = new JYML(file);
        String path = MainStatsGUI.ItemType.LIST.getPath(EditorGUI.ItemType.DAMAGE_TYPES);
        for (int i = 0; i < entries; i++) {
            cfg.set(path + ".stat" + i + ".chance", 50D);
        }

        ItemGeneratorManager.GeneratorItem item = mock(ItemGeneratorManager.GeneratorItem.class);
        when(item.getConfig()).thenReturn(cfg);
        return new StatListGUI(player,
                new AbstractEditorGUI.ItemGeneratorReference(item),
                EditorGUI.ItemType.DAMAGE_TYPES);
    }

    /** The names of the entries on the open page, in slot order. */
    private static List<String> entriesOn(Inventory inventory) {
        List<String> names = new ArrayList<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType() == Material.PLAYER_HEAD) continue;
            ItemMeta meta = Objects.requireNonNull(item.getItemMeta());
            names.add(ChatColor.stripColor(meta.getDisplayName()));
        }
        return names;
    }

    private static List<String> names(int from, int to) {
        List<String> names = new ArrayList<>();
        for (int i = from; i < to; i++) names.add("stat" + i);
        return names;
    }

    private void clickNext() {
        Objects.requireNonNull(gui.getSlotOnCurrentPage(SIZE - 1), "next button").onLeftClick();
    }

    private void clickPrevious() {
        Objects.requireNonNull(gui.getSlotOnCurrentPage(SIZE - 9), "previous button").onLeftClick();
    }

    @Test
    void everyEntryIsShownOnce_acrossThePages() throws Exception {
        gui = statList(100);
        gui.open(0);

        // 42 entries a page: columns 1 to 7 of all six rows
        assertEquals(3, gui.getPages());
        List<String> seen = new ArrayList<>(entriesOn(gui.getInventory()));
        assertEquals(names(0, 42), seen);
        for (int page = 1; page < gui.getPages(); page++) {
            clickNext();
            assertEquals(page, gui.getPage());
            seen.addAll(entriesOn(gui.getInventory()));
        }

        assertEquals(names(0, 100), seen);
    }

    @Test
    void nextOnTheLastPage_goesBackToTheFirst() throws Exception {
        gui = statList(100);
        gui.open(2);

        assertEquals(names(84, 100), entriesOn(gui.getInventory()));
        clickNext();

        assertEquals(0, gui.getPage());
        assertEquals(names(0, 42), entriesOn(gui.getInventory()));
    }

    @Test
    void previousOnTheFirstPage_goesToTheLast() throws Exception {
        gui = statList(100);
        gui.open(0);

        clickPrevious();

        assertEquals(2, gui.getPage());
        assertEquals(names(84, 100), entriesOn(gui.getInventory()));
    }

    @Test
    void entriesLeaveTheOuterColumnsFree_forThePageButtons() throws Exception {
        gui = statList(100);
        gui.open(0);

        Inventory inventory = gui.getInventory();
        for (int row = 0; row < 6; row++) {
            ItemStack left  = inventory.getItem(row * 9);
            ItemStack right = inventory.getItem(row * 9 + 8);
            if (row == 5) {
                assertEquals(Material.PLAYER_HEAD, Objects.requireNonNull(left).getType());
                assertEquals(Material.PLAYER_HEAD, Objects.requireNonNull(right).getType());
            } else {
                assertNull(left, "slot " + row * 9);
                assertNull(right, "slot " + (row * 9 + 8));
            }
        }
    }

    @Test
    void aShortList_isOnePage_withItsButtons() throws Exception {
        gui = statList(5);
        gui.open(0);

        assertEquals(1, gui.getPages());
        assertEquals(names(0, 5), entriesOn(gui.getInventory()));
        Slot next = gui.getSlotOnCurrentPage(SIZE - 1);
        assertNotNull(next);
        clickPrevious();
        assertEquals(0, gui.getPage());
        assertEquals(names(0, 5), entriesOn(gui.getInventory()));
    }
}
