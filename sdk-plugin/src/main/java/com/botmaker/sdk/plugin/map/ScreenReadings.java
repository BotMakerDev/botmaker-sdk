// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** What the bot reads on a screen, a number or words: shown on its picture, changed nowhere in the window. */
final class ScreenReadings {

    /**
     * One thing read.
     *
     * @param name how it reads: its field in words, after its shared bar's name when a bar holds it
     * @param kind what is read, {@link Readout#label()}
     * @param box  where on the picture, in its pixels; empty when what it is measured from is not on it, and for an
     *             element, which has no place of its own
     */
    record Reading(String name, String kind, Optional<Rect> box) {}

    private ScreenReadings() {}

    /**
     * {@code constant}'s own, then its shared bars'.
     *
     * @param shot  the picture's size; null without one
     * @param found where a picture is on it, by the picture's id
     */
    static List<Reading> of(ScreenGraph graph, String constant, Size shot, Function<String, Optional<Rect>> found) {
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return List.of();
        List<Reading> all = new ArrayList<>();
        screen.readouts().forEach((field, readout) -> all.add(new Reading(ScreenParts.plain(field), readout.label(),
                box(readout.area(), shot, found))));
        screen.groupParts().forEach((key, part) -> {
            if (part instanceof Readout readout) {
                all.add(new Reading(graph.groupShown(key.constant()) + " · " + ScreenParts.plain(key.field()),
                        readout.label(), box(readout.area(), shot, found)));
            }
        });
        return List.copyOf(all);
    }

    private static Optional<Rect> box(Area area, Size shot, Function<String, Optional<Rect>> found) {
        if (area == null || shot == null) return Optional.empty();
        Optional<Rect> from = area.isOfFrame() ? Optional.of(new Rect(0, 0, shot.width(), shot.height()))
                : found.apply(area.anchor().id());
        return from.map(area::place);
    }
}
