package studio.magemonkey.divinity.stats.items.requirements.user;

import java.util.*;
import java.util.function.ToIntFunction;

/**
 * Extended form of the class requirement: levels, subclasses and AND/OR.
 * Original class lists remain plain; newly configured Fabled conditions use an explicit marker.
 */
public final class ClassConditions {
    private static final String MARKER = "@divinity-class-v1:";
    private static final String INVALID = MARKER + "INVALID";

    public enum Mode {AND, OR}

    /** A minimum of 0 means that any class level is accepted. */
    public static final class Entry {
        private final String  name;
        private final int     min;
        private final int     max;
        private final boolean subclasses;

        public Entry(String name, int min, int max, boolean subclasses) {
            if (name == null || name.isBlank() || name.startsWith(MARKER)
                    || min < 0 || max < min || (min == 0 && max != 0)) {
                throw new IllegalArgumentException("Invalid class or level range: " + name);
            }
            this.name = name;
            this.min = min;
            this.max = max;
            this.subclasses = subclasses;
        }

        public String name() {
            return name;
        }

        public int min() {
            return min;
        }

        public int max() {
            return max;
        }

        public boolean subclasses() {
            return subclasses;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof Entry)) return false;
            Entry e = (Entry) other;
            return min == e.min && max == e.max && subclasses == e.subclasses && name.equals(e.name);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, min, max, subclasses);
        }

        public boolean anyLevel() {
            return min == 0;
        }

        /** As with item level requirements, "10" means 10 and above, "10:20" means a range. */
        boolean accepts(int level) {
            if (anyLevel()) return level >= 0;
            return LevelRequirement.matchesLevel(level, min, max);
        }
    }

    private final Mode        mode;
    private final List<Entry> entries;
    private final boolean plain;

    public ClassConditions(Mode mode, List<Entry> entries) {
        this(mode, entries, false);
    }

    private ClassConditions(Mode mode, List<Entry> entries, boolean plain) {
        this.mode = Objects.requireNonNull(mode);
        this.entries = List.copyOf(entries);
        this.plain = plain;
    }

    public Mode getMode() {
        return mode;
    }

    public List<Entry> getEntries() {
        return entries;
    }

    public static boolean isExtended(String[] value) {
        return value != null && value.length > 0 && value[0] != null
                && value[0].startsWith(MARKER);
    }

    public boolean isPlain() {
        return plain;
    }

    public boolean matches(ToIntFunction<Entry> classLevel) {
        if (entries.isEmpty()) return true;
        return mode == Mode.AND
                ? entries.stream().allMatch(e -> e.accepts(classLevel.applyAsInt(e)))
                : entries.stream().anyMatch(e -> e.accepts(classLevel.applyAsInt(e)));
    }

    public static String[] invalid() {
        return new String[]{INVALID};
    }

    public String[] encode() {
        if (entries.isEmpty()) return new String[0];
        if (isPlain()) return entries.stream().map(Entry::name).toArray(String[]::new);

        List<String> value = new ArrayList<>();
        value.add(MARKER + mode.name());
        for (Entry e : entries) {
            Collections.addAll(value, e.name(), Integer.toString(e.min()),
                    Integer.toString(e.max()), Boolean.toString(e.subclasses()));
        }
        return value.toArray(new String[0]);
    }

    public static ClassConditions decode(String[] value) {
        List<Entry> entries = new ArrayList<>();
        if (!isExtended(value)) {
            for (String name : value) {
                if (!name.isBlank()) entries.add(new Entry(name, 0, 0, false));
            }
            return new ClassConditions(Mode.OR, entries, true);
        }
        if (value.length < 5 || (value.length - 1) % 4 != 0) {
            throw new IllegalArgumentException("Invalid class requirement");
        }
        for (int i = 1; i < value.length; i += 4) {
            entries.add(new Entry(value[i],
                    Integer.parseInt(value[i + 1]),
                    Integer.parseInt(value[i + 2]),
                    parseBoolean(value[i + 3])));
        }
        return new ClassConditions(Mode.valueOf(value[0].substring(MARKER.length())), entries);
    }

    public static ClassConditions fromConfig(String mode, List<? extends Map<?, ?>> classes) {
        List<Entry> entries = new ArrayList<>();
        for (Map<?, ?> map : classes) {
            String min = Objects.toString(map.get("min"), "0");
            entries.add(new Entry(Objects.toString(map.get("class"), null),
                    Integer.parseInt(min),
                    Integer.parseInt(Objects.toString(map.get("max"), min)),
                    parseBoolean(Objects.toString(map.get("include-subclasses"), "false"))));
        }
        return new ClassConditions(Mode.valueOf(mode.toUpperCase(Locale.ROOT)), entries);
    }

    public List<Map<String, Object>> toConfig() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Entry e : entries) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("class", e.name());
            if (!e.anyLevel()) {
                map.put("min", e.min());
                map.put("max", e.max());
            }
            map.put("include-subclasses", e.subclasses());
            list.add(map);
        }
        return list;
    }

    private static boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        throw new IllegalArgumentException("Invalid include-subclasses value");
    }

}
