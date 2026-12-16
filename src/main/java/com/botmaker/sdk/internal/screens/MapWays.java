// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.internal.screens.ScreenGraph.Presence;

import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The map's graph algorithms for a map read as the bot wrote it, its screens and ways in by name alone: the editors'
 * door into {@link MapGraph}, so JGraphT stays there and no editor needs a {@link ScreenGraph} of evaluated screens.
 */
public final class MapWays {

    /**
     * A way into screen {@code to}, taken on screen {@code from}.
     *
     * @param onItsOwn whether {@code to} follows {@code from} by itself, nothing pressed
     * @param presence how often its input is there to press: {@link Presence#ALWAYS} for a way on its own
     */
    public record Way(String from, String to, boolean onItsOwn, Presence presence) {}

    /** Stands for the input of a way that is pressed: {@link MapGraph} tells such a way only from one on its own. */
    private static final PartKey PRESSED = PartKey.own("pressed");

    private MapWays() {}

    /**
     * Every screen's presence ({@link ScreenGraph#presence}): reached from {@code sources}, the first screens and the
     * popups, outward through {@code ways}, each as bad as its input.
     */
    public static Map<String, Presence> presences(Collection<String> screens, List<Way> ways, Set<String> sources) {
        Map<ScreenGraph.Edge, Presence> each = new IdentityHashMap<>();
        List<ScreenGraph.Edge> edges = ways.stream().map(way -> {
            ScreenGraph.Edge edge = new ScreenGraph.Edge(way.from(), way.to(), way.onItsOwn() ? null : PRESSED, null,
                    false);
            each.put(edge, way.presence());
            return edge;
        }).toList();
        return MapGraph.of(screens, edges).presences(sources, each::get);
    }
}
