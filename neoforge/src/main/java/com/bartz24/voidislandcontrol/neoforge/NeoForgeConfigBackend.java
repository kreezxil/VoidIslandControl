package com.bartz24.voidislandcontrol.neoforge;

import com.bartz24.voidislandcontrol.config.ConfigValue;
import com.bartz24.voidislandcontrol.config.SpecBuilder;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** {@link SpecBuilder} backed directly by NeoForge's {@link ModConfigSpec.Builder}. */
public final class NeoForgeConfigBackend implements SpecBuilder {
    private final ModConfigSpec.Builder b = new ModConfigSpec.Builder();
    private final Map<String, ConfigValue<?>> entries = new LinkedHashMap<>();
    private ModConfigSpec spec;

    public ModConfigSpec spec() {
        return spec;
    }

    private <T> ConfigValue<T> wrap(String path, ModConfigSpec.ConfigValue<T> v, Integer min, Integer max,
                                    Predicate<Object> validator) {
        ConfigValue<T> w = new NeoValue<>(v, min, max, validator);
        entries.put(path, w);
        return w;
    }

    @Override public SpecBuilder comment(String comment) { b.comment(comment); return this; }
    @Override public SpecBuilder translation(String key) { b.translation(key); return this; }
    @Override public SpecBuilder push(String path) { b.push(path); return this; }
    @Override public SpecBuilder pop() { b.pop(); return this; }

    @Override public ConfigValue<Boolean> define(String path, boolean defaultValue) {
        return wrap(path, b.define(path, defaultValue), null, null, o -> o instanceof Boolean);
    }

    @Override public ConfigValue<String> define(String path, String defaultValue) {
        return wrap(path, b.define(path, defaultValue), null, null, o -> o instanceof String);
    }

    @Override public ConfigValue<Integer> defineInRange(String path, int defaultValue, int min, int max) {
        return wrap(path, b.defineInRange(path, defaultValue, min, max), min, max,
                o -> o instanceof Integer i && i >= min && i <= max);
    }

    @Override public <V extends Enum<V>> ConfigValue<V> defineEnum(String path, V defaultValue) {
        return wrap(path, b.defineEnum(path, defaultValue), null, null, o -> {
            if (o instanceof Enum<?> e) return e.getDeclaringClass() == defaultValue.getDeclaringClass();
            if (o instanceof String s) {
                for (V c : defaultValue.getDeclaringClass().getEnumConstants()) if (c.name().equals(s)) return true;
            }
            return false;
        });
    }

    @Override public ConfigValue<List<? extends String>> defineListAllowEmpty(String path, List<? extends String> defaultValue,
                                                                              Supplier<String> newElement, Predicate<Object> elementValidator) {
        return wrap(path, b.defineListAllowEmpty(path, defaultValue, newElement, elementValidator), null, null,
                o -> o instanceof List<?> l && l.stream().allMatch(elementValidator));
    }

    @Override public void build() { spec = b.build(); }

    @Override public Map<String, ConfigValue<?>> entries() { return entries; }

    private record NeoValue<T>(ModConfigSpec.ConfigValue<T> v, Integer min, Integer max,
                               Predicate<Object> validator) implements ConfigValue<T> {
        @Override public T get() { return v.get(); }
        @Override public void set(T value) { v.set(value); }
        @Override public void save() { v.save(); }
        @Override public Object getDefault() { return v.getDefault(); }
        @Override public boolean test(Object value) {
            // Use the spec's own validator so behaviour is exactly NeoForge's.
            try {
                return v.getSpec().test(value);
            } catch (RuntimeException e) {
                return validator.test(value);
            }
        }
        @Override public Integer rangeMin() { return min; }
        @Override public Integer rangeMax() { return max; }
    }
}
