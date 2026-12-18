package com.bartz24.voidislandcontrol.config;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Builds the config spec. Method names and meaning mirror NeoForge's {@code ModConfigSpec.Builder},
 * so the NeoForge implementation is a direct pass-through and writes exactly the same file as before.
 */
public interface SpecBuilder {
    SpecBuilder comment(String comment);

    SpecBuilder translation(String key);

    SpecBuilder push(String path);

    SpecBuilder pop();

    ConfigValue<Boolean> define(String path, boolean defaultValue);

    ConfigValue<String> define(String path, String defaultValue);

    ConfigValue<Integer> defineInRange(String path, int defaultValue, int min, int max);

    <V extends Enum<V>> ConfigValue<V> defineEnum(String path, V defaultValue);

    ConfigValue<List<? extends String>> defineListAllowEmpty(String path, List<? extends String> defaultValue,
                                                             Supplier<String> newElement, Predicate<Object> elementValidator);

    /** Finishes the spec. */
    void build();

    /** Every option by its key, in definition order (keys are unique across sections). */
    Map<String, ConfigValue<?>> entries();
}
