// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.map.ScreenParts.Part;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A screen's buttons as its view lists them: each once, under the part it is in. */
final class ButtonList {

    /** How a button stands, in the words its line says. */
    enum Mark {
        WORKS("", false),
        UNTRIED("not tried yet", true),
        LOCKED("locked", false),
        COMES_AND_GOES("comes and goes", false),
        NEVER("never pressed", false),
        BROKEN("did not work", true);

        private final String words;
        private final boolean asks;

        Mark(String words, boolean asks) {
            this.words = words;
            this.asks = asks;
        }

        /** What its line says; empty for a button there is nothing to say of. */
        String words() {
            return words;
        }

        /** Whether it asks the user to do something: only then has it a colour that calls. */
        boolean asks() {
            return asks;
        }
    }

    /** One button: its name in plain words, the constant of the screen it opens, and how it stands. */
    record Line(PartKey key, String name, Optional<String> opens, Mark mark) {}

    /** The buttons of one part, under its heading. */
    record Group(Part part, List<Line> lines) {}

    private ButtonList() {}

    /** {@code constant}'s buttons by {@code parts}, the parts in their order, the buttons in the map's. */
    static List<Group> of(ScreenGraph graph, String constant, List<Part> parts) {
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return List.of();
        Map<PartKey, Row> rows = new LinkedHashMap<>();
        ScreenCards.rows(graph, constant).forEach(row -> rows.put(row.key(), row));
        ScreenCards.groupRows(graph, constant).forEach(row -> rows.put(row.key(), row));
        return parts.stream().map(part -> new Group(part, part.buttons().stream()
                .map(key -> new Line(key, ScreenParts.plain(key.field()), graph.goesTo(constant, key),
                        mark(screen.input(key).orElseThrow(), rows.get(key)))).toList())).toList();
    }

    private static Mark mark(Input input, Row row) {
        if (input.failed() != null) return Mark.BROKEN;
        return switch (row.state()) {
            case NEVER -> Mark.NEVER;
            case LOCKED -> Mark.LOCKED;
            case UNSEEN -> Mark.COMES_AND_GOES;
            case UNTRIED -> Mark.UNTRIED;
            case TRIED -> input.isOccasional() ? Mark.COMES_AND_GOES : Mark.WORKS;
        };
    }
}
