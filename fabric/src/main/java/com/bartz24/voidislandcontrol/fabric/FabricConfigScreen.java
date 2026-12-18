package com.bartz24.voidislandcontrol.fabric;

import com.bartz24.voidislandcontrol.config.ConfigValue;
import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.logic.SpawnHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Fabric config screen built from vanilla widgets. Lists every option of
 * {@code config/voidislandcontrol-common.toml}, using the same translation keys as NeoForge's config screen.
 * Changes are saved to the file when Done is pressed.
 */
public final class FabricConfigScreen extends Screen {
    private static final String P = "voidislandcontrol.configuration.";

    private final Screen parent;
    private final List<Runnable> appliers = new ArrayList<>();
    private boolean dirty;

    public FabricConfigScreen(Screen parent) {
        super(Component.translatable(P + "title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        appliers.clear();
        addRenderableWidget(new OptionList());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(this.width / 2 - 100, this.height - 28, 200, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        for (Runnable r : appliers) r.run();
        if (dirty) {
            for (ConfigValue<?> v : VicConfig.entries().values()) {
                v.save();
                break;
            }
            VicConfig.bake();
            SpawnHandler.ensureIslands();
        }
        this.minecraft.gui.setScreen(parent);
    }

    private static Tooltip tooltip(String key) {
        return Tooltip.create(Component.translatable(P + key + ".tooltip"));
    }

    private final class OptionList extends ContainerObjectSelectionList<OptionList.Row> {
        OptionList() {
            super(FabricConfigScreen.this.minecraft, FabricConfigScreen.this.width, FabricConfigScreen.this.height - 68, 32, 24);
            for (FabricConfigBackend.ScreenOption o : FabricPlatform.backend.screenOptions()) {
                addEntry(new Row(o));
            }
        }

        @Override
        public int getRowWidth() {
            return 340;
        }

        final class Row extends ContainerObjectSelectionList.Entry<Row> {
            private final FabricConfigBackend.ScreenOption option;
            private final List<GuiEventListener> children = new ArrayList<>();
            private final List<NarratableEntry> narratables = new ArrayList<>();
            private final Component text;

            @SuppressWarnings({"unchecked", "rawtypes"})
            Row(FabricConfigBackend.ScreenOption option) {
                this.option = option;
                if (option.section) {
                    String name = option.sectionPath.get(option.sectionPath.size() - 1);
                    boolean nested = option.sectionPath.size() > 1;
                    this.text = Component.translatable(P + "section." + name)
                            .withStyle(nested ? ChatFormatting.YELLOW : ChatFormatting.GOLD);
                    return;
                }
                this.text = Component.translatable(P + option.key);
                ConfigValue value = option.value;
                int w = 150;
                if (option.isBool()) {
                    Button b = Button.builder(boolText((Boolean) value.get()), btn -> {
                        boolean nv = !((Boolean) value.get());
                        value.set(nv);
                        dirty = true;
                        btn.setMessage(boolText(nv));
                    }).size(w, 20).tooltip(tooltip(option.key)).build();
                    add(b);
                } else if (option.isEnum()) {
                    Enum<?>[] cs = option.enumConstants();
                    Button b = Button.builder(Component.literal(((Enum<?>) value.get()).name()), btn -> {
                        Enum<?> cur = (Enum<?>) value.get();
                        Enum<?> nv = cs[(cur.ordinal() + 1) % cs.length];
                        value.set(nv);
                        dirty = true;
                        btn.setMessage(Component.literal(nv.name()));
                    }).size(w, 20).tooltip(tooltip(option.key)).build();
                    add(b);
                } else {
                    EditBox box = new EditBox(FabricConfigScreen.this.font, w, 20, Component.translatable(P + option.key));
                    box.setMaxLength(32767);
                    Object cur = value.get();
                    box.setValue(cur instanceof List<?> l ? join(l) : String.valueOf(cur));
                    box.setTooltip(tooltip(option.key));
                    add(box);
                    if (option.isList()) {
                        appliers.add(() -> {
                            List<String> out = new ArrayList<>();
                            String s = box.getValue();
                            List<?> old = (List<?>) value.get();
                            if (!s.isBlank()) {
                                for (String part : s.split(";", -1)) out.add(part.trim());
                            } else if (!old.isEmpty() && old.stream().allMatch(e -> String.valueOf(e).isBlank())) {
                                for (Object e : old) out.add(String.valueOf(e));
                            }
                            if (!out.equals(old)) {
                                value.set(out);
                                dirty = true;
                            }
                        });
                    } else if (option.isInt()) {
                        appliers.add(() -> {
                            try {
                                int n = Integer.parseInt(box.getValue().trim());
                                if (value.test(n) && n != (Integer) value.get()) {
                                    value.set(n);
                                    dirty = true;
                                }
                            } catch (NumberFormatException ignored) {
                            }
                        });
                    } else {
                        appliers.add(() -> {
                            String s = box.getValue();
                            if (!s.equals(value.get())) {
                                value.set(s);
                                dirty = true;
                            }
                        });
                    }
                }
                Button reset = Button.builder(Component.literal("\u21BA"), btn -> {
                    Object def = option.defaultValue();
                    value.set(def instanceof List<?> l ? new ArrayList<>(l) : def);
                    dirty = true;
                    rebuildWidgets();
                }).size(20, 20).tooltip(Tooltip.create(Component.literal("Reset to default: " + option.defaultValue()))).build();
                add(reset);
            }

            private void add(AbstractWidget w) {
                children.add(w);
                if (w instanceof NarratableEntry n) narratables.add(n);
            }

            private Component boolText(boolean b) {
                return b ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
            }

            private String join(List<?> l) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < l.size(); i++) {
                    if (i > 0) sb.append("; ");
                    sb.append(l.get(i));
                }
                return sb.toString();
            }

            @Override
            public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
                int y = getContentY();
                int x = getContentX();
                if (option.section) {
                    graphics.centeredText(FabricConfigScreen.this.font, text, FabricConfigScreen.this.width / 2, y + 6, 0xFFFFFFFF);
                    return;
                }
                int indent = option.sectionPath.size() > 1 ? 10 : 0;
                graphics.text(FabricConfigScreen.this.font, text, x + indent, y + 6, 0xFFFFFFFF);
                int right = getContentRight();
                for (GuiEventListener c : children) {
                    if (c instanceof AbstractWidget w) {
                        w.setX(w.getWidth() == 20 ? right - 20 : right - 24 - w.getWidth());
                        w.setY(y);
                        w.extractRenderState(graphics);
                    }
                }
            }

            @Override
            public List<? extends GuiEventListener> children() {
                return children;
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return narratables;
            }
        }
    }
}
