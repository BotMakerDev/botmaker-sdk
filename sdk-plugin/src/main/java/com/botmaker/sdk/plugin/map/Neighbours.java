// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Edge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * What one screen picked on the map opens and what opens it, each other screen once however many buttons join the two.
 *
 * @param screen   the screen picked
 * @param out      the screens it leads to, its ways back among them, in the map's order
 * @param in       the screens that lead to it; empty for one the game shows on its own
 * @param byItself whether no button opens it: the game shows it by itself
 */
record Neighbours(String screen, List<Neighbour> out, List<Neighbour> in, boolean byItself) {

    /** The other screen, and the buttons between the two that go the one way, in the map's order: never none. */
    record Neighbour(String screen, List<Edge> buttons) {

        /** The button to show for them all: the first that works, else the first. */
        Edge first() {
            return buttons.stream().filter(b -> !hasFailed(b)).findFirst().orElse(buttons.getFirst());
        }

        /** Whether none of them took when last pressed. */
        boolean failed() {
            return buttons.stream().allMatch(Neighbours::hasFailed);
        }

        /** Whether each that works is open only while a method of the bot says so. */
        boolean conditional() {
            return !failed() && buttons.stream().filter(b -> !hasFailed(b)).allMatch(b -> b.when() != null);
        }
    }

    static Neighbours of(ScreenGraph map, String screen) {
        return new Neighbours(screen, joined(map, screen, Edge::from, Edge::to),
                joined(map, screen, Edge::to, Edge::from), map.onlyByItself(screen));
    }

    /** The edges whose {@code end} is {@code screen}, by the screen at their {@code other} end; none to itself. */
    private static List<Neighbour> joined(ScreenGraph map, String screen, Function<Edge, String> end,
                                          Function<Edge, String> other) {
        Map<String, List<Edge>> buttons = new LinkedHashMap<>();
        for (Edge edge : map.edges()) {
            if (!end.apply(edge).equals(screen) || other.apply(edge).equals(screen) || leadsNowhere(map, edge)) continue;
            buttons.computeIfAbsent(other.apply(edge), key -> new ArrayList<>()).add(edge);
        }
        return buttons.entrySet().stream().map(e -> new Neighbour(e.getKey(), List.copyOf(e.getValue()))).toList();
    }

    /**
     * Whether {@code edge} is a way back with nothing to press, the screen having none of its own and the bot no usual
     * close button: {@link ScreenGraph#traps} counts it as no way out either. An overlay is closed as any popup is.
     */
    static boolean leadsNowhere(ScreenGraph map, Edge edge) {
        return edge.back() && edge.via() == null && map.close() == null && !map.screens().get(edge.from()).isOverlay();
    }

    /** Whether {@code edge}'s button did not take when last pressed: no way is planned through it. */
    static boolean hasFailed(Edge edge) {
        return edge.via() != null && edge.via().failed() != null;
    }
}
