package com.bartz24.voidislandcontrol.client;

import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * NeoForge's ConfigurationScreen is final, so this factory returns that screen and, after our
 * instance initializes, drops only the underlined "Local Options" / "Client Options" header rows.
 * The section buttons and the vanilla Done button stay. Other mods' screens are
 * left alone; this does not change global translations.
 */
public final class VicConfigScreen {
	private static final Set<Screen> OURS = Collections.newSetFromMap(new WeakHashMap<>());

	private VicConfigScreen() {}

	public static Screen create(ModContainer mod, Screen parent) {
		ConfigurationScreen screen = new ConfigurationScreen(mod, parent);
		OURS.add(screen);
		return screen;
	}

	public static void onScreenInit(ScreenEvent.Init.Post event) {
		if (!OURS.contains(event.getScreen())) return;
		for (GuiEventListener child : event.getScreen().children()) {
			if (child instanceof OptionsList list) {
				stripTypeHeaders(list);
			}
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void stripTypeHeaders(OptionsList list) {
		// OptionsList.AbstractEntry is protected, so this uses raw lists instead of naming that type.
		ArrayList kept = new ArrayList();
		boolean removed = false;
		for (Object entry : list.children()) {
			if (isTypeHeader(entry)) {
				removed = true;
			} else {
				kept.add(entry);
			}
		}
		if (removed) {
			list.replaceEntries(kept);
		}
	}

	private static boolean isTypeHeader(Object entry) {
		if (!(entry instanceof ContainerEventHandler handler)) return false;
		for (GuiEventListener listener : handler.children()) {
			// Type headers are the only underlined StringWidgets this root screen adds.
			if (listener instanceof StringWidget widget && widget.getMessage().getStyle().isUnderlined()) {
				return true;
			}
		}
		return false;
	}
}
