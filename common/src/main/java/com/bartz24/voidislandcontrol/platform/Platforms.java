package com.bartz24.voidislandcontrol.platform;

import java.util.ServiceLoader;

/** Holds the loader's {@link VicPlatform}, found through {@link ServiceLoader}. */
public final class Platforms {
    private static VicPlatform instance;

    private Platforms() {
    }

    public static synchronized VicPlatform get() {
        if (instance == null) {
            instance = ServiceLoader.load(VicPlatform.class, VicPlatform.class.getClassLoader())
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Void Island Control: no VicPlatform implementation found"));
        }
        return instance;
    }
}
