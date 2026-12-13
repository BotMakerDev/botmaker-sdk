// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.ManagedValue;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenClassNames;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.vision.TemplateNames;
import com.botmaker.sdk.internal.bot.ConstantNames;
import com.botmaker.sdk.plugin.pictures.ScreenFields;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * The game's map as the bot's {@code Screens} class holds it, read and written through the host as 🗺 Screens will
 * write it: Discovery's tools keep it there rather than in the notes (2026-10-14). A screen is a class of the set,
 * its setup the class's member and each input a field ({@code ManagedValue.ofClasses}, 2026-10-16), so an edit
 * writes only the parts it changed. Every method runs on the FX thread ({@link FxCall}).
 */
final class ScreenBook {

    private static final ManagedValue<?> SCREENS = SdkValues.SCREEN_MAP;
    private static final ManagedSet<ImageTemplate> PICTURES = ManagedSet.of(SdkValues.PICTURES);
    private static final String HOLDER = "Screens";

    private ScreenBook() {}

    /** The map, in the order the bot declares its screens; a field the grammar cannot read is left out. */
    static ScreenGraph read(StudioServices services) {
        return ScreenMapRead.read(services);
    }

    /** The constant {@code typed} names: the constant itself, or the name the game shows, in any case. */
    static Optional<String> find(ScreenGraph graph, String typed) {
        return graph.named(typed);
    }

    /** A free constant for a screen the game calls {@code name}: {@code Guild hall} is {@code GUILD_HALL}. */
    static String constantFor(ScreenGraph graph, String name) {
        return constantFor(graph, name, null);
    }

    /** As {@link #constantFor(ScreenGraph, String)}, {@code own} counted free: the constant of the screen renamed. */
    static String constantFor(ScreenGraph graph, String name, String own) {
        // Its class may never be the one it extends: a screen called "Screen" is PAGE, not SCREEN (ScreenClassNames).
        String base = ScreenClassNames.constant(Optional.ofNullable(ConstantNames.constantFor(name)).orElse("SCREEN"));
        String constant = base;
        for (int n = 2; !constant.equals(own) && graph.screens().containsKey(constant); n++) constant = base + "_" + n;
        return constant;
    }

    /**
     * Adds {@code screen} as {@code constant}: its class after every other, then each of its inputs, the class made
     * on the first. Empty when written, else why not.
     */
    static Optional<String> add(StudioServices services, String constant, MapScreen screen) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        return step(services, "Add " + screen.name(), () -> values.create(SCREENS)
                .or(() -> values.addClass(SCREENS, constant, screen.setup()))
                .or(() -> ScreenMapRead.add(values, constant, screen.parts())));
    }

    /**
     * {@code constant} as {@code change} makes it, read again first: its setup written when it changed, each field
     * gone removed, each new one added last and each changed one written. Empty when written, else why not.
     */
    static Optional<String> update(StudioServices services, String constant, UnaryOperator<MapScreen> change) {
        PluginValues values = services.pluginValues();
        Optional<MapScreen> now = values == null ? Optional.empty() : read(services).screen(constant)
                .filter(s -> ScreenMapRead.setup(values, constant).isPresent());
        if (now.isEmpty()) return Optional.of(HOLDER + "." + constant + " is gone or written by hand, so it is left as it is.");
        MapScreen next = change.apply(now.get());
        // Named for Studio's ↶; a drag or a new screen around it is one step under its own name instead.
        return step(services, "Edit " + now.get().name(),
                () -> ScreenMapRead.write(values, constant, now.get(), next));
    }

    /**
     * {@code constant}'s class edited field by field by {@code change}, as the bot wrote it (2026-12-13): only what it
     * changes is rewritten, every other call, constant and comment kept. {@code change} answers why not, or empty to
     * write what it queued, one step of Studio's undo. Empty when written, else why not.
     */
    static Optional<String> edit(StudioServices services, String constant,
                                 Function<ScreenFields, Optional<String>> change) {
        PluginValues values = services.pluginValues();
        Optional<MapScreen> now = values == null ? Optional.empty() : read(services).screen(constant)
                .filter(s -> ScreenMapRead.setup(values, constant).isPresent());
        if (now.isEmpty()) return Optional.of(HOLDER + "." + constant + " is gone or written by hand, so it is left as it is.");
        ScreenFields fields = new ScreenFields(values, constant);
        Optional<String> refused = change.apply(fields);
        if (refused.isPresent() || fields.unchanged()) return refused;
        return step(services, "Edit " + now.get().name(), fields::write);
    }

    /**
     * Each screen of {@code changes} edited as {@link #edit} does, all sent together as one step named {@code label}:
     * one refused leaves the map as it was and is the answer.
     */
    static Optional<String> editAll(StudioServices services, String label,
                                    Map<String, Function<ScreenFields, Optional<String>>> changes) {
        return editAll(services, label, changes, null);
    }

    /**
     * As {@link #editAll}, with {@code also}'s writes (none when null) sent in the same step. A screen refused before
     * the step sends nothing; one the host refuses in it takes the whole step back.
     */
    static Optional<String> editAll(StudioServices services, String label,
                                    Map<String, Function<ScreenFields, Optional<String>>> changes,
                                    Supplier<Optional<String>> also) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        List<ScreenFields> edits = new ArrayList<>();
        for (Map.Entry<String, Function<ScreenFields, Optional<String>>> e : changes.entrySet()) {
            ScreenFields fields = new ScreenFields(values, e.getKey());
            Optional<String> refused = e.getValue().apply(fields);
            if (refused.isPresent()) return refused;
            if (!fields.unchanged()) edits.add(fields);
        }
        if (edits.isEmpty() && also == null) return Optional.empty();
        return together(services, label, () -> {
            Optional<String> first = Optional.empty();
            for (ScreenFields fields : edits) {
                Optional<String> refused = fields.write();
                if (refused.isPresent()) {
                    first = refused;
                    break;
                }
            }
            Optional<String> more = also == null ? Optional.empty() : also.get();
            return first.or(() -> more);
        });
    }

    /**
     * Each screen of {@code changes} edited as {@link #edit} does, in one step named {@code label}, each the host takes
     * made even when another is refused: for a migration, where one screen refused must not hold every other back.
     * Empty when all were written, else the first why not.
     */
    static Optional<String> editEach(StudioServices services, String label,
                                     Map<String, Function<ScreenFields, Optional<String>>> changes) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        return step(services, label, () -> {
            Optional<String> first = Optional.empty();
            for (Map.Entry<String, Function<ScreenFields, Optional<String>>> e : changes.entrySet()) {
                ScreenFields fields = new ScreenFields(values, e.getKey());
                Optional<String> why = e.getValue().apply(fields);
                if (why.isEmpty() && !fields.unchanged()) why = fields.write();
                if (first.isEmpty()) first = why;
            }
            return first;
        });
    }

    /**
     * Each screen of {@code changes} as its change makes it, the map read once, all in one step named {@code label}:
     * one a screen is gone or written by hand is left, and its reason is the answer. The writes are sent together
     * (2026-11-21): one the host refuses leaves the map as it was and is the answer. Empty when written, else the
     * first why not.
     */
    static Optional<String> updateAll(StudioServices services, String label,
                                      Map<String, UnaryOperator<MapScreen>> changes) {
        return updateAll(services, label, changes, Optional::empty);
    }

    /** As {@link #updateAll}, with {@code also}'s writes sent in the same step, made even when a screen's is refused. */
    static Optional<String> updateAll(StudioServices services, String label,
                                      Map<String, UnaryOperator<MapScreen>> changes, Supplier<Optional<String>> also) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        // Every write is computed from the map read once, never from what another wrote; one screen's own writes
        // (a field removed then declared again in its new kind) count on being made in the order queued.
        Supplier<Optional<String>> screens = writes(values, read(services), changes);
        return together(services, label, () -> {
            Optional<String> first = screens.get();
            Optional<String> more = also.get();
            return first.or(() -> more);
        });
    }

    /**
     * As {@link #updateAll}, but each write the host takes is made even when another is refused: for a migration, where
     * one screen refused must not hold every other back.
     */
    static Optional<String> updateEach(StudioServices services, String label,
                                       Map<String, UnaryOperator<MapScreen>> changes) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        return step(services, label, writes(values, read(services), changes));
    }

    /** The writes of each screen of {@code changes} as {@code graph} holds it; their first why not. */
    private static Supplier<Optional<String>> writes(PluginValues values, ScreenGraph graph,
                                                     Map<String, UnaryOperator<MapScreen>> changes) {
        return () -> {
            Optional<String> first = Optional.empty();
            for (Map.Entry<String, UnaryOperator<MapScreen>> change : changes.entrySet()) {
                String constant = change.getKey();
                Optional<MapScreen> now = graph.screen(constant)
                        .filter(s -> ScreenMapRead.setup(values, constant).isPresent());
                Optional<String> why = now.isEmpty() ? Optional.of(HOLDER + "." + constant + " is gone or written by hand.")
                        : ScreenMapRead.write(values, constant, now.get(), change.getValue().apply(now.get()));
                if (first.isEmpty()) first = why;
            }
            return first;
        };
    }

    /** {@code write} as one step of Studio's undo named {@code label}, or part of the batch already open. */
    static Optional<String> step(StudioServices services, String label, Supplier<Optional<String>> write) {
        List<Optional<String>> answer = new ArrayList<>(List.of(Optional.empty()));
        // Dropped after the write as well: a view drawn during it may have kept the map as it was.
        try {
            services.history().batch(label, () -> answer.set(0, write.get()));
        } finally {
            ScreenMapRead.forget();
        }
        return answer.getFirst();
    }

    /**
     * {@code writes} as {@link #step} makes them, sent to Studio together: all made as one step named {@code label}, or
     * none. The refusal of one when one was refused, else what {@code writes} answered.
     */
    static Optional<String> together(StudioServices services, String label, Supplier<Optional<String>> writes) {
        List<Optional<String>> answer = new ArrayList<>(List.of(Optional.empty()));
        try {
            return services.history().together(label, () -> answer.set(0, writes.get())).or(answer::getFirst);
        } finally {
            ScreenMapRead.forget();
        }
    }

    /**
     * Renames {@code constant} to {@code renamed}, its class with it and every use of both, by binding. Empty when
     * done, else why not.
     */
    static Optional<String> renameConstant(StudioServices services, String constant, String renamed) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        return values.renameGroup(SCREENS, constant, renamed);
    }

    /** Takes {@code constant} out of the map, its class with it. Empty when done, else why not. */
    static Optional<String> remove(StudioServices services, String constant) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        return step(services, "Delete Screens." + constant, () -> values.removeGroup(SCREENS, constant));
    }

    /** Whether the bot's Pictures declare {@code name}. */
    static boolean exists(StudioServices services, String name) {
        String constant = TemplateNames.constantFor(name.toLowerCase(Locale.ROOT));
        PluginValues values = services.pluginValues();
        return constant != null && values != null && PICTURES.read(values, Member.of(constant)).isPresent();
    }

    /**
     * The bot's picture {@code name} as its {@code Pictures} constant holds it, so the host writes the constant; the
     * file's own when there is none.
     */
    static ImageTemplate picture(StudioServices services, String name) {
        String constant = TemplateNames.constantFor(name.toLowerCase(Locale.ROOT));
        PluginValues values = services.pluginValues();
        Optional<ImageTemplate> held = constant == null || values == null ? Optional.empty()
                : PICTURES.read(values, Member.of(constant));
        return held.orElseGet(() -> new ImageTemplate(TemplateNames.pathFor(name)));
    }
}
