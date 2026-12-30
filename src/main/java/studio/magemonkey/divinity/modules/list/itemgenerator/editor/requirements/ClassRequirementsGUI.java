package studio.magemonkey.divinity.modules.list.itemgenerator.editor.requirements;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import studio.magemonkey.codex.manager.api.menu.Slot;
import studio.magemonkey.codex.util.StringUT;
import studio.magemonkey.divinity.Divinity;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.AbstractEditorGUI;
import studio.magemonkey.divinity.modules.list.itemgenerator.editor.EditorGUI;
import studio.magemonkey.divinity.stats.items.requirements.user.ClassConditions;
import studio.magemonkey.divinity.stats.items.requirements.user.ClassRequirement;

import java.util.*;

/**
 * Editor of the class requirement: item levels, then classes, then level and subclasses of a class.
 */
public class ClassRequirementsGUI extends AbstractEditorGUI {
    private final Integer itemLevel;
    private final String  className;

    public ClassRequirementsGUI(Player player, ItemGeneratorReference itemGenerator) {
        this(player, itemGenerator, null, null);
    }

    private ClassRequirementsGUI(Player player,
                                 ItemGeneratorReference itemGenerator,
                                 Integer itemLevel,
                                 String className) {
        super(player,
                className == null ? 6 : 1,
                "Editor/" + EditorGUI.ItemType.REQUIREMENTS.getTitle(),
                itemGenerator);
        this.itemLevel = itemLevel;
        this.className = className;
    }

    @Override
    public void setContents() {
        if (itemLevel == null) {
            setLevels();
            return;
        }
        ClassConditions conditions;
        try {
            conditions = ClassConditions.decode(ClassRequirement.readConfig(itemGenerator.getConfig(), path(itemLevel)));
        } catch (IllegalArgumentException e) {
            setSlot(4, new Slot(createItem(Material.BARRIER,
                    "&cInvalid class requirement",
                    "&7Correct the configuration or remove this item level.")));
            return;
        }
        if (className == null) {
            setClasses(conditions);
        } else {
            setEntry(conditions);
        }
    }

    private static String path(int level) {
        return MainRequirementsGUI.ItemType.CLASS.getPath() + '.' + level;
    }

    private void write(ClassConditions conditions) {
        String path = path(itemLevel);
        itemGenerator.getConfig().set(path, null);
        if (!conditions.getEntries().isEmpty()) {
            itemGenerator.getConfig().set(path + ".mode", conditions.getMode().name());
        }
        itemGenerator.getConfig().set(path + ".classes", conditions.toConfig());
    }

    /** Replaces the entry of one class, or removes it when the replacement is null. */
    private void replace(ClassConditions conditions, String name, ClassConditions.Entry replacement) {
        List<ClassConditions.Entry> entries = new ArrayList<>(conditions.getEntries());
        int                         index   = 0;
        while (index < entries.size() && !entries.get(index).name().equalsIgnoreCase(name)) index++;

        if (index < entries.size()) {
            entries.remove(index);
        }
        if (replacement != null) {
            entries.add(index, replacement);
        }
        write(new ClassConditions(conditions.getMode(), entries));
    }

    private void setLevels() {
        Set<Integer>         levels  = new TreeSet<>();
        ConfigurationSection section = itemGenerator.getConfig()
                .getConfigurationSection(MainRequirementsGUI.ItemType.CLASS.getPath());
        if (section != null) {
            for (String key : section.getKeys(false)) {
                int level = StringUT.getInteger(key, -1);
                if (level > 0) levels.add(level);
            }
        }

        int i = 0;
        for (int level : levels) {
            i = nextListSlot(i);
            setSlot(i, new Slot(createItem(Material.BOW,
                    "&e" + level,
                    "&6Left-Click: &eEdit",
                    "&6Right-Click: &eRemove")) {
                @Override
                public void onLeftClick() {
                    openSubMenu(new ClassRequirementsGUI(player, itemGenerator, level, null));
                }

                @Override
                public void onRightClick() {
                    itemGenerator.getConfig().set(path(level), null);
                    saveAndReopen();
                }
            });
        }
        setSlot(nextListSlot(i), new Slot(createItem(Material.REDSTONE, "&eAdd new requirement")) {
            @Override
            public void onLeftClick() {
                sendSetMessage("level for the new requirement", null, input -> {
                    int level = Integer.parseInt(input);
                    if (level < 1) throw new IllegalArgumentException();
                    new BukkitRunnable() {
                        @Override
                        public void run() {
                            if (!itemGenerator.getConfig().contains(path(level))) {
                                itemGenerator.getConfig().set(path(level), "");
                            }
                            openSubMenu(new ClassRequirementsGUI(player, itemGenerator, level, null));
                        }
                    }.runTask(Divinity.getInstance());
                });
            }
        });
        setPageButtons();
    }

    private void setClasses(ClassConditions conditions) {
        Map<String, ItemStack>             classes  = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String, ClassConditions.Entry> selected = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (ClassRequirement.getFabledHook() != null) {
            classes.putAll(ClassRequirement.getFabledHook().getClassIcons());
        }
        for (ClassConditions.Entry entry : conditions.getEntries()) {
            selected.put(entry.name(), entry);
            classes.putIfAbsent(entry.name(), null);
        }

        int i = 0;
        for (Map.Entry<String, ItemStack> clazz : classes.entrySet()) {
            String                name  = clazz.getKey();
            ClassConditions.Entry entry = selected.get(name);
            ItemStack             icon  = clazz.getValue() == null || clazz.getValue().getType().isAir()
                    ? new ItemStack(Material.BOOK)
                    : clazz.getValue().clone();
            i = nextListSlot(i);
            setSlot(i, new Slot(createItem(icon,
                    "&e" + name,
                    entry == null ? "&7Not required" : "&a" + describe(entry),
                    entry == null ? "&6Left-Click: &eAdd" : "&6Left-Click: &eEdit",
                    entry == null ? "" : "&6Right-Click: &eRemove")) {
                @Override
                public void onLeftClick() {
                    if (entry == null) {
                        replace(conditions, name, new ClassConditions.Entry(name, 0, 0, false));
                        saveAndReopen();
                    } else {
                        openSubMenu(new ClassRequirementsGUI(player, itemGenerator, itemLevel, name));
                    }
                }

                @Override
                public void onRightClick() {
                    if (entry == null) return;
                    replace(conditions, name, null);
                    saveAndReopen();
                }
            });
        }
        // The mode is kept only while there is something for it to join
        if (!conditions.getEntries().isEmpty()) {
            for (int page = 0; page < getPages(); page++) {
                setSlot(page * inventory.getSize(), new Slot(createItem(Material.COMPARATOR,
                        "&eRequirement mode: &a" + conditions.getMode(),
                        "&7AND: all classes",
                        "&7OR: at least one class",
                        "&6Click to change")) {
                    @Override
                    public void onLeftClick() {
                        write(new ClassConditions(conditions.getMode() == ClassConditions.Mode.AND
                                ? ClassConditions.Mode.OR
                                : ClassConditions.Mode.AND, conditions.getEntries()));
                        saveAndReopen();
                    }
                });
            }
        }
        setPageButtons();
    }

    private void setEntry(ClassConditions conditions) {
        ClassConditions.Entry entry = conditions.getEntries().stream()
                .filter(e -> e.name().equalsIgnoreCase(className))
                .findFirst()
                .orElse(null);
        if (entry == null) return;

        setSlot(3, new Slot(createItem(Material.EXPERIENCE_BOTTLE,
                "&eClass level: &a" + describeLevel(entry),
                "&6Left-Click: &eSet (10 or 10:20, 0 for any)")) {
            @Override
            public void onLeftClick() {
                sendSetMessage("class level: 10, 10:20 or 0 for any", null, input -> {
                    String[] values = input.split(":", -1);
                    if (values.length > 2) throw new IllegalArgumentException();
                    int min = Integer.parseInt(values[0].trim());
                    int max = values.length == 2 ? Integer.parseInt(values[1].trim()) : min;
                    ClassConditions.Entry updated =
                            new ClassConditions.Entry(entry.name(), min, max, entry.subclasses());
                    new BukkitRunnable() {
                        @Override
                        public void run() {
                            replace(conditions, entry.name(), updated);
                            saveAndReopen();
                        }
                    }.runTask(Divinity.getInstance());
                });
            }
        });
        setSlot(5, new Slot(createItem(Material.BOOK,
                "&eInclude subclasses: &a" + entry.subclasses(),
                "&6Left-Click: &eToggle")) {
            @Override
            public void onLeftClick() {
                replace(conditions, entry.name(),
                        new ClassConditions.Entry(entry.name(), entry.min(), entry.max(), !entry.subclasses()));
                saveAndReopen();
            }
        });
        setSlot(8, new Slot(createItem(Material.ARROW, "&eBack")) {
            @Override
            public void onLeftClick() {
                close();
            }
        });
    }

    private static String describeLevel(ClassConditions.Entry entry) {
        if (entry.anyLevel()) return "any";
        return entry.min() == entry.max() ? entry.min() + "+" : entry.min() + "-" + entry.max();
    }

    private static String describe(ClassConditions.Entry entry) {
        return "Level: " + describeLevel(entry) + (entry.subclasses() ? " | +subclasses" : "");
    }
}
