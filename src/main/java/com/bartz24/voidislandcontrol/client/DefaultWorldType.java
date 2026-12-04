package com.bartz24.voidislandcontrol.client;

import com.bartz24.voidislandcontrol.References;
import com.bartz24.voidislandcontrol.config.VicConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Create World screen: when defaultVoidWorld is true, selects the Void World preset that matches
 * netherVoid / endVoid, once per screen, if the screen still shows the vanilla default or Ex Deorum's void world.
 */
public final class DefaultWorldType {
    public static final Identifier EX_DEORUM_VOID = Identifier.fromNamespaceAndPath("exdeorum", "void_world");
    public static final Identifier VANILLA_NORMAL = Identifier.withDefaultNamespace("normal");
    private static final Set<Screen> DONE = Collections.newSetFromMap(new WeakHashMap<>());

    private DefaultWorldType() {
    }

    /** Preset id for the configured nether / end choice. */
    public static Identifier presetFor(boolean netherVoid, boolean endVoid) {
        String path = netherVoid && endVoid ? "void" : netherVoid ? "void_nether" : endVoid ? "void_end" : "void_overworld";
        return Identifier.fromNamespaceAndPath(References.MODID, path);
    }

    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof CreateWorldScreen screen) || !DONE.add(screen)) return;
        if (!VicConfig.islandSettings.defaultVoidWorld) return;
        WorldCreationUiState state = screen.getUiState();
        Optional<Identifier> current = key(state.getWorldType());
        if (current.isPresent() && !current.get().equals(VANILLA_NORMAL) && !current.get().equals(EX_DEORUM_VOID)) return;
        Identifier want = presetFor(VicConfig.worldGenSettings.netherVoid, VicConfig.worldGenSettings.endVoid);
        List<WorldCreationUiState.WorldTypeEntry> all = new ArrayList<>(state.getNormalPresetList());
        all.addAll(state.getAltPresetList());
        for (WorldCreationUiState.WorldTypeEntry entry : all) {
            if (key(entry).filter(want::equals).isPresent()) {
                state.setWorldType(entry);
                return;
            }
        }
    }

    private static Optional<Identifier> key(WorldCreationUiState.WorldTypeEntry entry) {
        Holder<WorldPreset> preset = entry == null ? null : entry.preset();
        return Optional.ofNullable(preset).flatMap(Holder::unwrapKey).map(k -> k.identifier());
    }
}
