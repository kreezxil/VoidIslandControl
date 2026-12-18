package com.bartz24.voidislandcontrol.config;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * One-time move of the 1.20.1 config (config/voidislandcontrol.toml, same section and key names)
 * to config/voidislandcontrol-common.toml. The old file is kept as voidislandcontrol.toml.migrated.
 * NeoForge then fills in any new options once on the first load.
 */
public final class ConfigMigration {
    private static final Logger LOG = LogUtils.getLogger();
    public static final String OLD_FILE = "voidislandcontrol.toml";

    private ConfigMigration() {
    }

    public static void migrate(Path configDir) {
        Path oldFile = configDir.resolve(OLD_FILE);
        Path newFile = configDir.resolve(VicConfig.FILE_NAME);
        if (!Files.isRegularFile(oldFile) || Files.exists(newFile)) return;
        try {
            Files.copy(oldFile, newFile);
            Files.move(oldFile, configDir.resolve(OLD_FILE + ".migrated"), StandardCopyOption.REPLACE_EXISTING);
            LOG.info("Void Island Control: moved config/{} to config/{}", OLD_FILE, VicConfig.FILE_NAME);
        } catch (IOException e) {
            LOG.warn("Void Island Control: could not migrate config/{}: {}", OLD_FILE, e.toString());
        }
    }
}
