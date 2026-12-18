package com.bartz24.voidislandcontrol.fabric;

import com.bartz24.voidislandcontrol.config.ConfigValue;
import com.bartz24.voidislandcontrol.config.SpecBuilder;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.electronwill.nightconfig.toml.TomlParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Fabric config backend. Reads and writes {@code config/voidislandcontrol-common.toml} with the same
 * sections, keys, defaults, ranges and comments as NeoForge's ModConfigSpec writes, so a config file can be
 * moved between the two loaders unchanged.
 */
public final class FabricConfigBackend implements SpecBuilder {
    private static final Logger LOG = LoggerFactory.getLogger("VoidIslandControl");

    private enum Kind { BOOL, INT, STRING, ENUM, LIST }

    private static final class Node {
        final String name;
        final String comment;
        final List<Node> children = new ArrayList<>();
        final List<Value> values = new ArrayList<>();
        Node(String name, String comment) { this.name = name; this.comment = comment; }
    }

    private static final class Value {
        final String key;
        final List<String> path;
        final String comment;
        final Kind kind;
        final Object def;
        Integer min, max;
        Class<? extends Enum<?>> enumClass;
        Predicate<Object> elementValidator;
        Object value;

        Value(String key, List<String> path, String comment, Kind kind, Object def) {
            this.key = key; this.path = path; this.comment = comment; this.kind = kind; this.def = def; this.value = def;
        }

        boolean valid(Object o) {
            if (o == null) return false;
            return switch (kind) {
                case BOOL -> o instanceof Boolean;
                case STRING -> o instanceof String;
                case INT -> o instanceof Integer i && (min == null || i >= min) && (max == null || i <= max);
                case ENUM -> {
                    String n = o instanceof Enum<?> e ? e.name() : o instanceof String s ? s : null;
                    if (n == null) yield false;
                    for (Enum<?> c : enumClass.getEnumConstants()) if (c.name().equals(n)) yield true;
                    yield false;
                }
                case LIST -> {
                    if (!(o instanceof List<?> l)) yield false;
                    for (Object e : l) if (!elementValidator.test(e)) yield false;
                    yield true;
                }
            };
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        Object normalize(Object o) {
            if (kind == Kind.ENUM && o instanceof String s) {
                for (Enum<?> c : enumClass.getEnumConstants()) if (c.name().equals(s)) return c;
            }
            if (kind == Kind.LIST && o instanceof List<?> l) return new ArrayList<>(l);
            return o;
        }
    }

    private final Node root = new Node("", null);
    private final List<Node> stack = new ArrayList<>();
    private final Map<String, Value> byKey = new LinkedHashMap<>();
    private final Map<String, ConfigValue<?>> entries = new LinkedHashMap<>();
    private String pendingComment;
    private Path file;
    private boolean loaded;

    public FabricConfigBackend() {
        stack.add(root);
    }

    private Node current() { return stack.get(stack.size() - 1); }

    private List<String> pathOf(String key) {
        List<String> p = new ArrayList<>();
        for (int i = 1; i < stack.size(); i++) p.add(stack.get(i).name);
        p.add(key);
        return p;
    }

    private String takeComment() {
        String c = pendingComment;
        pendingComment = null;
        return c;
    }

    private <T> ConfigValue<T> add(Value v) {
        current().values.add(v);
        byKey.put(v.key, v);
        FabricValue<T> fv = new FabricValue<>(this, v);
        entries.put(v.key, fv);
        return fv;
    }

    @Override public SpecBuilder comment(String comment) { pendingComment = comment; return this; }
    @Override public SpecBuilder translation(String key) { return this; }

    @Override public SpecBuilder push(String path) {
        Node n = new Node(path, takeComment());
        current().children.add(n);
        stack.add(n);
        return this;
    }

    @Override public SpecBuilder pop() {
        if (stack.size() > 1) stack.remove(stack.size() - 1);
        return this;
    }

    @Override public ConfigValue<Boolean> define(String path, boolean defaultValue) {
        return add(new Value(path, pathOf(path), takeComment(), Kind.BOOL, defaultValue));
    }

    @Override public ConfigValue<String> define(String path, String defaultValue) {
        return add(new Value(path, pathOf(path), takeComment(), Kind.STRING, defaultValue));
    }

    @Override public ConfigValue<Integer> defineInRange(String path, int defaultValue, int min, int max) {
        Value v = new Value(path, pathOf(path), takeComment(), Kind.INT, defaultValue);
        v.min = min; v.max = max;
        return add(v);
    }

    @Override public <V extends Enum<V>> ConfigValue<V> defineEnum(String path, V defaultValue) {
        Value v = new Value(path, pathOf(path), takeComment(), Kind.ENUM, defaultValue);
        v.enumClass = defaultValue.getDeclaringClass();
        return add(v);
    }

    @Override public ConfigValue<List<? extends String>> defineListAllowEmpty(String path, List<? extends String> defaultValue,
                                                                              Supplier<String> newElement, Predicate<Object> elementValidator) {
        Value v = new Value(path, pathOf(path), takeComment(), Kind.LIST, new ArrayList<>(defaultValue));
        v.elementValidator = elementValidator;
        return add(v);
    }

    @Override public void build() { }

    @Override public Map<String, ConfigValue<?>> entries() { return entries; }

    // ---- file handling ----

    /** Loads the file, creating it with defaults when missing. Invalid values fall back to defaults in memory. */
    public synchronized void load(Path configDir) {
        file = configDir.resolve("voidislandcontrol-common.toml");
        for (Value v : byKey.values()) v.value = copyDefault(v);
        if (!Files.isRegularFile(file)) {
            loaded = true;
            write();
            return;
        }
        try {
            CommentedConfig cfg = CommentedConfig.inMemory();
            new TomlParser().parse(Files.readString(file, StandardCharsets.UTF_8), cfg, ParsingMode.REPLACE);
            for (Value v : byKey.values()) {
                Object raw = cfg.get(v.path);
                if (raw == null) continue;
                if (v.kind == Kind.INT && raw instanceof Long l) raw = l.intValue();
                if (v.valid(raw)) v.value = v.normalize(raw);
                else LOG.warn("Void Island Control: config value {} is invalid ({}); using default {}", String.join(".", v.path), raw, v.def);
            }
        } catch (Exception e) {
            LOG.warn("Void Island Control: could not read {}: {}", file, e.toString());
        }
        loaded = true;
    }

    private static Object copyDefault(Value v) {
        return v.def instanceof List<?> l ? new ArrayList<>(l) : v.def;
    }

    synchronized void save() {
        if (loaded) write();
    }

    private void write() {
        if (file == null) return;
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Node section : root.children) {
            if (!first) sb.append('\n');
            first = false;
            writeNode(sb, section, 0, List.of());
        }
        // root-level values, if any
        for (Value v : root.values) writeValue(sb, v, 0);
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.warn("Void Island Control: could not write {}: {}", file, e.toString());
        }
    }

    private void writeNode(StringBuilder sb, Node n, int depth, List<String> parentPath) {
        String indent = "\t".repeat(depth);
        if (n.comment != null) sb.append(indent).append('#').append(n.comment).append('\n');
        List<String> path = new ArrayList<>(parentPath);
        path.add(n.name);
        sb.append(indent).append('[').append(String.join(".", path)).append("]\n");
        for (Value v : n.values) writeValue(sb, v, depth + 1);
        for (Node c : n.children) {
            sb.append('\n');
            writeNode(sb, c, depth + 1, path);
        }
    }

    private void writeValue(StringBuilder sb, Value v, int depth) {
        String indent = "\t".repeat(depth);
        if (v.comment != null) {
            for (String line : v.comment.split("\n")) sb.append(indent).append('#').append(line).append('\n');
        }
        if (v.kind == Kind.ENUM) {
            StringBuilder names = new StringBuilder();
            for (Enum<?> c : v.enumClass.getEnumConstants()) {
                if (names.length() > 0) names.append(", ");
                names.append(c.name());
            }
            sb.append(indent).append("#Allowed Values: ").append(names).append('\n');
        } else if (v.kind == Kind.INT) {
            sb.append(indent).append("# Default: ").append(v.def).append('\n');
            sb.append(indent).append("# Range: ").append(v.min).append(" ~ ").append(v.max).append('\n');
        }
        sb.append(indent).append(v.key).append(" = ").append(format(v.value)).append('\n');
    }

    static String format(Object o) {
        if (o instanceof Boolean || o instanceof Integer) return o.toString();
        if (o instanceof Enum<?> e) return quote(e.name());
        if (o instanceof List<?> l) {
            // NeoForge writes lists inline: ["a", "b"]
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(format(l.get(i)));
            }
            return sb.append(']').toString();
        }
        return quote(String.valueOf(o));
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\t' -> sb.append("\\t");
                case '\r' -> sb.append("\\r");
                default -> sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    @SuppressWarnings("unchecked")
    synchronized <T> T get(Value v) {
        return (T) v.value;
    }

    synchronized void set(Value v, Object value) {
        v.value = value instanceof List<?> l ? new ArrayList<>(l) : value;
    }

    public List<ScreenOption> screenOptions() {
        List<ScreenOption> out = new ArrayList<>();
        collectOptions(root, List.of(), out);
        return out;
    }

    private void collectOptions(Node n, List<String> parentPath, List<ScreenOption> out) {
        List<String> path = new ArrayList<>(parentPath);
        if (!n.name.isEmpty()) path.add(n.name);
        if (!n.name.isEmpty()) out.add(new ScreenOption(n.name, path, null, true));
        for (Value v : n.values) out.add(new ScreenOption(v.key, path, entries.get(v.key), false, v));
        for (Node c : n.children) collectOptions(c, path, out);
    }

    /** One row of the config screen: a section header or an option. */
    public static final class ScreenOption {
        public final String key;
        public final List<String> sectionPath;
        public final ConfigValue<?> value;
        public final boolean section;
        final Value raw;

        ScreenOption(String key, List<String> sectionPath, ConfigValue<?> value, boolean section) {
            this(key, sectionPath, value, section, null);
        }

        ScreenOption(String key, List<String> sectionPath, ConfigValue<?> value, boolean section, Value raw) {
            this.key = key; this.sectionPath = sectionPath; this.value = value; this.section = section; this.raw = raw;
        }

        public boolean isList() { return raw != null && raw.kind == Kind.LIST; }
        public boolean isBool() { return raw != null && raw.kind == Kind.BOOL; }
        public boolean isInt() { return raw != null && raw.kind == Kind.INT; }
        public boolean isEnum() { return raw != null && raw.kind == Kind.ENUM; }
        public Object defaultValue() { return raw == null ? null : raw.def; }
        public Integer min() { return raw == null ? null : raw.min; }
        public Integer max() { return raw == null ? null : raw.max; }
        public Enum<?>[] enumConstants() { return raw == null || raw.enumClass == null ? new Enum<?>[0] : raw.enumClass.getEnumConstants(); }
    }

    private record FabricValue<T>(FabricConfigBackend owner, Value v) implements ConfigValue<T> {
        @Override public T get() { return owner.get(v); }
        @Override public void set(T value) { owner.set(v, value); }
        @Override public void save() { owner.save(); }
        @Override public Object getDefault() { return v.def; }
        @Override public boolean test(Object value) { return v.valid(value); }
        @Override public Integer rangeMin() { return v.min; }
        @Override public Integer rangeMax() { return v.max; }
    }
}
