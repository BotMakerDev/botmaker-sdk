// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.map.ScreenCards.Link;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The one way in the map draws for each screen. A screen many buttons open would be a knot of lines: the others are
 * counted, not drawn.
 */
final class MainWays {

    /**
     * What a way is worth: how a screen was found first, then any other way on, then a way back. A group's button is
     * a way on like the screen's own: a screen only a menu's button opens has a main way too.
     */
    private static final List<Predicate<Link>> TIERS = List.of(Link::entrance, l -> !l.entrance() && !l.back(),
            l -> !l.entrance() && l.back());

    private MainWays() {}

    /**
     * Each screen's main way in, by the screen it opens: at most one, never into {@code root} (null for none), and
     * followed back they never loop. The nearest screen to the root wins among ways of one worth. Screens the root
     * does not reach are walked from those of them nothing opens, then in the order of {@code screens}.
     */
    static Map<String, Link> of(List<Link> links, List<String> screens, String root) {
        Set<String> known = new HashSet<>(screens);
        List<Map<String, List<Link>>> next = new ArrayList<>();
        Set<String> opened = new HashSet<>();
        for (Predicate<Link> tier : TIERS) {
            Map<String, List<Link>> from = new HashMap<>();
            for (Link link : links) {
                boolean joins = known.contains(link.from()) && known.contains(link.to())
                        && !link.from().equals(link.to());
                if (!joins || !tier.test(link)) continue;
                from.computeIfAbsent(link.from(), k -> new ArrayList<>()).add(link);
                if (!link.back()) opened.add(link.to());
            }
            next.add(from);
        }
        List<String> starts = new ArrayList<>();
        if (root != null && known.contains(root)) starts.add(root);
        screens.stream().filter(s -> !opened.contains(s)).forEach(starts::add);
        starts.addAll(screens);
        Map<String, Link> main = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (String start : starts) if (seen.add(start)) walk(start, next, seen, main);
        return main;
    }

    /** Every screen reached from {@code start}, breadth first by the best ways, then on from all of them by the next. */
    private static void walk(String start, List<Map<String, List<Link>>> next, Set<String> seen,
                             Map<String, Link> main) {
        List<String> part = new ArrayList<>(List.of(start));
        int tier = 0;
        while (tier < next.size()) {
            int before = part.size();
            Deque<String> open = new ArrayDeque<>(part);
            while (!open.isEmpty()) {
                for (Link link : next.get(tier).getOrDefault(open.poll(), List.of())) {
                    if (!seen.add(link.to())) continue;
                    main.put(link.to(), link);
                    part.add(link.to());
                    open.add(link.to());
                }
            }
            // A screen a lesser way reached walks the better ways again: its own entrances come before other ways.
            tier = tier > 0 && part.size() > before ? 0 : tier + 1;
        }
    }
}
