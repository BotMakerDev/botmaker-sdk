// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The 🗺 inspector's one writer of a part a screen shows (2026-12-08, spec {@code 2026-12-08-board-parts-design.md}):
 * a screen's own input is written into its screen, as {@link ScreenEdits#setInput} does, and a group's part into its
 * group, so every screen showing the group sees the change. Either way one step, which ↶ undoes.
 */
public final class PartEdits {

    private PartEdits() {}

    /**
     * {@code constant}'s part {@code key} as {@code change} makes it, read again first. A group's part written by hand
     * is refused, and so is a change that takes a group's part off (null): the group itself loses it. The answer says
     * what was written, or {@link ScreenEdits#NOT_WRITTEN} and why not.
     */
    public static String set(StudioServices services, String constant, PartKey key, UnaryOperator<Input> change) {
        return switch (key) {
            case PartKey.Own own -> {
                boolean[] off = {false};
                Optional<String> failed = ScreenBook.update(services, constant, s -> {
                    Input now = change.apply(s.inputs().get(own.field()));
                    off[0] = now == null;
                    return off[0] ? s.withoutInput(own.field()) : s.withInput(own.field(), now);
                });
                yield failed.isEmpty() && off[0] ? own.field() + " is off " + constant + "." : said(failed, key);
            }
            case PartKey.OfGroup part -> {
                PluginValues values = services.pluginValues();
                Optional<String> byHand = byHand(values, key);
                if (byHand.isPresent()) yield ScreenEdits.NOT_WRITTEN + byHand.get();
                ScreenGraph graph = ScreenBook.read(services);
                Optional<Input> was = graph.input(constant, key);
                if (was.isEmpty()) yield ScreenEdits.NOT_WRITTEN + graph.shown(constant) + " shows no " + key + ".";
                Input now = change.apply(was.get());
                if (now == null) {
                    yield ScreenEdits.NOT_WRITTEN + key + " is a part of its group: take it off the group instead.";
                }
                yield said(ScreenBook.step(services, "Edit " + key,
                        () -> GroupEdits.writeParts(values, Map.of(part, now))), key);
            }
        };
    }

    /** Why the inspector only reads {@code key}: a group's part written by hand, or no source tree; empty when written. */
    public static Optional<String> byHand(PluginValues values, PartKey key) {
        if (!(key instanceof PartKey.OfGroup part)) return Optional.empty();
        if (values == null) return Optional.of("Studio has no source tree open.");
        return GroupEdits.writable(values, part) ? Optional.empty()
                : Optional.of("Groups." + key + " is written by hand: change it in the Java.");
    }

    private static String said(Optional<String> failed, PartKey key) {
        return failed.map(why -> ScreenEdits.NOT_WRITTEN + why).orElse("Noted: " + key + ".");
    }
}
