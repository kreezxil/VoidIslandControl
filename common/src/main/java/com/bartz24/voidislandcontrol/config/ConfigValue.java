package com.bartz24.voidislandcontrol.config;

/**
 * One config option, independent of the loader. NeoForge backs it with {@code ModConfigSpec.ConfigValue};
 * Fabric backs it with a NightConfig TOML file of the same name and layout.
 */
public interface ConfigValue<T> {
    T get();

    void set(T value);

    /** Saves the config file. */
    void save();

    Object getDefault();

    /** True when {@code value} is acceptable for this option (type, range, allowed enum names). */
    boolean test(Object value);

    /** Inclusive minimum for ranged integers, or {@code null}. */
    Integer rangeMin();

    /** Inclusive maximum for ranged integers, or {@code null}. */
    Integer rangeMax();
}
