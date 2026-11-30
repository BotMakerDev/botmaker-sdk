// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.TextButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The parts of a screen found by a query of the UI tree (2026-11-30, the user's rule): a screen is mapped by pictures,
 * words and spots, never by the tree, which may only inform. The one check the audit makes.
 */
public final class ScreenQueries {

    private ScreenQueries() {}

    /** One line per field of {@code screen} found by a {@link Finder.Query}: {@code "field (kind)"}, inputs first. */
    public static List<String> in(MapScreen screen) {
        List<String> said = new ArrayList<>();
        for (Map.Entry<String, Input> input : screen.inputs().entrySet()) {
            Finder by = switch (input.getValue()) {
                case Button button -> button.by();
                case TextButton words -> words.by();
                case Scrolling area -> area.by();
                default -> null;
            };
            if (by instanceof Finder.Query) said.add(input.getKey() + " (" + kind(input.getValue()) + ")");
        }
        screen.readouts().forEach((field, readout) -> {
            if (readout.by() instanceof Finder.Query) said.add(field + " (readout)");
        });
        screen.marks().forEach((field, mark) -> {
            if (mark.by() instanceof Finder.Query) said.add(field + " (mark)");
        });
        return said;
    }

    private static String kind(Input input) {
        return input instanceof Scrolling ? "area" : "button";
    }
}
