package studio.magemonkey.divinity.modules.list.itemgenerator.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoreGUITest {
    @Test
    void blankKeywordsBecomeAnEmptyLine() {
        assertEquals("", LoreGUI.parseLine("[blank]"));
        assertEquals("", LoreGUI.parseLine("[BLANK]"));
        assertEquals("", LoreGUI.parseLine("''"));
        assertEquals("", LoreGUI.parseLine("\"\""));
    }

    @Test
    void anythingElseIsKeptAsTyped() {
        assertEquals("&7Blank slate", LoreGUI.parseLine("&7Blank slate"));
        assertEquals("blank space", LoreGUI.parseLine("blank space"));
        assertEquals("blank", LoreGUI.parseLine("blank"));
        assertEquals("'x'", LoreGUI.parseLine("'x'"));
    }
}
