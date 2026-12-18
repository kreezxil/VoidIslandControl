package com.bartz24.voidislandcontrol.command;

import com.bartz24.voidislandcontrol.config.VicConfig;
import com.bartz24.voidislandcontrol.logic.SpawnHandler;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import com.bartz24.voidislandcontrol.config.ConfigValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Operator configuration command: {@code /void_island_control_remastered <key> [value]}.
 * Requires permission level 2 (console allowed). Values pass the same spec validation as the config file
 * and are saved to {@code config/voidislandcontrol-common.toml}. List options use {@code add}, {@code remove}
 * and {@code clear}.
 */
public final class ConfigCommand {
    public static final String ROOT = "void_island_control_remastered";
    /** Options read once at startup or world creation; a change is saved but needs a restart (or a new world). */
    private static final Set<String> RESTART = Set.of("commandName", "worldBiome", "baseDimension");
    private static final Set<String> NEW_WORLD = Set.of("netherVoid", "endVoid", "defaultVoidWorld");

    private ConfigCommand() {
    }

    /** Every option by its exact config key (keys are unique across sections). */
    public static Map<String, ConfigValue<?>> entries() {
        return VicConfig.entries();
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(ROOT)
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal("Void Island Control Remastered options: "
                            + String.join(", ", entries().keySet())), false);
                    return 1;
                });
        for (Map.Entry<String, ConfigValue<?>> e : entries().entrySet()) {
            String key = e.getKey();
            ConfigValue<?> value = e.getValue();
            LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(key).executes(ctx -> get(ctx.getSource(), key, value));
            if (value.getDefault() instanceof List<?>) {
                node.then(Commands.literal("add").then(Commands.argument("value", StringArgument.greedyString())
                                .executes(ctx -> listAdd(ctx.getSource(), key, value, StringArgument.getString(ctx, "value")))))
                        .then(Commands.literal("remove").then(Commands.argument("index", IntegerArgument.integer(0))
                                .executes(ctx -> listRemove(ctx.getSource(), key, value, IntegerArgument.getInteger(ctx, "index")))))
                        .then(Commands.literal("clear").executes(ctx -> listClear(ctx.getSource(), key, value)));
            } else {
                node.then(Commands.argument("value", StringArgument.greedyString()).suggests(suggestions(value))
                        .executes(ctx -> set(ctx.getSource(), key, value, StringArgument.getString(ctx, "value"))));
            }
            root.then(node);
        }
        dispatcher.register(root);
    }

    private static SuggestionProvider<CommandSourceStack> suggestions(ConfigValue<?> value) {
        return SuggestionProviders.serverOnly((server, ctx, builder) -> {
            Object def = value.getDefault();
            List<String> options = new ArrayList<>();
            if (def instanceof Boolean) {
                options.add("true");
                options.add("false");
            } else if (def instanceof Enum<?> en) {
                for (Object c : en.getDeclaringClass().getEnumConstants()) options.add(((Enum<?>) c).name());
            } else {
                options.add(String.valueOf(value.get()));
            }
            return SuggestionContext.suggest(options, builder);
        });
    }

    private static int get(CommandSourceStack src, String key, ConfigValue<?> value) {
        Object v = value.get();
        String extra = "";
        if (value.rangeMin() != null) extra = " (range " + value.rangeMin() + " to " + value.rangeMax() + ")";
        if (value.getDefault() instanceof Enum<?> en) {
            List<String> names = new ArrayList<>();
            for (Object c : en.getDeclaringClass().getEnumConstants()) names.add(((Enum<?>) c).name());
            extra = " (one of " + String.join(", ", names) + ")";
        }
        String shown = v instanceof List<?> l ? listText(l) : String.valueOf(v);
        String finalExtra = extra;
        src.sendSuccess(() -> Component.literal(key + " = " + shown + " [default " + value.getDefault() + "]" + finalExtra), false);
        return 1;
    }

    private static String listText(List<?> list) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) out.append(", ");
            out.append(i).append(": \"").append(list.get(i)).append('"');
        }
        return out.append(']').toString();
    }

    /** Parses with the same rules as the file: type of the default, then the spec validator (ranges, enum names). */
    static Object parse(ConfigValue<?> value, String raw) {
        Object def = value.getDefault();
        String s = raw.trim();
        Object parsed;
        if (def instanceof Boolean) {
            if (s.equalsIgnoreCase("true")) parsed = Boolean.TRUE;
            else if (s.equalsIgnoreCase("false")) parsed = Boolean.FALSE;
            else throw new IllegalArgumentException("expected true or false");
        } else if (def instanceof Integer) {
            try {
                parsed = Integer.parseInt(s);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("expected a whole number");
            }
        } else if (def instanceof Enum<?> en) {
            parsed = null;
            for (Object c : en.getDeclaringClass().getEnumConstants()) {
                if (((Enum<?>) c).name().equalsIgnoreCase(s)) parsed = c;
            }
            if (parsed == null) throw new IllegalArgumentException("not one of the allowed values");
        } else {
            parsed = raw;
        }
        if (!value.test(parsed)) {
            throw new IllegalArgumentException(value.rangeMin() != null
                    ? "out of range (" + value.rangeMin() + " to " + value.rangeMax() + ")"
                    : "rejected by the config validator");
        }
        return parsed;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int set(CommandSourceStack src, String key, ConfigValue<?> value, String raw) {
        Object parsed;
        try {
            parsed = parse(value, raw);
        } catch (IllegalArgumentException e) {
            src.sendFailure(Component.literal("Invalid value for " + key + ": " + e.getMessage()));
            return 0;
        }
        setRaw(value, parsed);
        apply(value);
        src.sendSuccess(() -> Component.literal("Set " + key + " = " + parsed + note(key)), true);
        return 1;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int listAdd(CommandSourceStack src, String key, ConfigValue<?> value, String raw) {
        List<Object> list = new ArrayList<>((List<?>) value.get());
        list.add(raw.trim());
        if (!value.test(list)) {
            src.sendFailure(Component.literal("Invalid value for " + key));
            return 0;
        }
        setRaw(value, list);
        apply(value);
        src.sendSuccess(() -> Component.literal("Added to " + key + ": \"" + raw.trim() + "\"" + note(key)), true);
        return 1;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int listRemove(CommandSourceStack src, String key, ConfigValue<?> value, int index) {
        List<Object> list = new ArrayList<>((List<?>) value.get());
        if (index >= list.size()) {
            src.sendFailure(Component.literal(key + " has no entry " + index + " (it has " + list.size() + ")"));
            return 0;
        }
        Object removed = list.remove(index);
        setRaw(value, list);
        apply(value);
        src.sendSuccess(() -> Component.literal("Removed from " + key + ": \"" + removed + "\"" + note(key)), true);
        return 1;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int listClear(CommandSourceStack src, String key, ConfigValue<?> value) {
        setRaw(value, new ArrayList<>());
        apply(value);
        src.sendSuccess(() -> Component.literal("Cleared " + key + note(key)), true);
        return 1;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setRaw(ConfigValue<?> value, Object v) {
        ((ConfigValue) value).set(v);
    }

    private static void apply(ConfigValue<?> value) {
        value.save();
        VicConfig.bake();
        SpawnHandler.ensureIslands();
    }

    private static String note(String key) {
        if (RESTART.contains(key)) return " (saved; applies after a restart)";
        if (NEW_WORLD.contains(key)) return " (saved; used when a new world is created)";
        return "";
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
