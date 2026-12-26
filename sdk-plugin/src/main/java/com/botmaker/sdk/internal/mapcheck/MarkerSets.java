// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.mapcheck;

import com.botmaker.sdk.internal.screens.MapLaws;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * What the map's screens are told by, set beside set, before any shot is read: two screens told by the same parts
 * cannot be told apart, and a screen whose parts all show on another, with none of that other's parts absent on it, is
 * taken for it there unless the other ranks first. Each line says which part to add. A part two screens share is no
 * problem on its own: the set tells a screen, never one part (2026-11-02). One rule over any map {@link MapLaws}
 * reads, a run's evaluated screens or the bot's Java as an editor reads it.
 */
public final class MarkerSets {

    private MarkerSets() {}

    /** One line per pair of screens whose sets cannot tell them apart, {@code only} alone when not null. */
    public static List<String> problems(ScreenGraph graph, String only) {
        Map<String, Markers> sets = new LinkedHashMap<>();
        graph.screens().keySet().forEach(c -> sets.put(c, graph.markers(c)));
        return problems(graph.laws(), sets, graph::shown, graph::pictures, only);
    }

    /**
     * {@link #problems(ScreenGraph, String)} over {@code laws}' map: {@code sets} what tells each screen, {@code shown}
     * the name the game shows one by, {@code pictures} the ids of the pictures one names.
     */
    public static List<String> problems(MapLaws<?, ?> laws, Map<String, Markers> sets, Function<String, String> shown,
                                        Function<String, List<String>> pictures, String only) {
        List<String> lines = new ArrayList<>();
        // Each set built once: a map of a hundred screens is ten thousand pairs.
        Map<String, Markers> told = new LinkedHashMap<>();
        laws.map().screens().forEach((c, screen) -> {
            Markers set = sets.get(c);
            if (!screen.overlay() && set != null && !set.keys().isEmpty()) told.put(c, set);
        });
        Sets map = new Sets(laws, shown, pictures);
        List<String> constants = List.copyOf(told.keySet());
        for (int i = 0; i < constants.size(); i++) {
            for (int j = 0; j < constants.size(); j++) {
                if (i == j) continue;
                String a = constants.get(i);
                String b = constants.get(j);
                if (only != null && !only.equals(a) && !only.equals(b)) continue;
                map.problem(a, told.get(a), b, told.get(b), i < j).ifPresent(lines::add);
            }
        }
        return lines;
    }

    /** The map the sets are compared over. */
    private record Sets(MapLaws<?, ?> laws, Function<String, String> shown, Function<String, List<String>> pictures) {

        /**
         * Why {@code a} is not told apart from {@code b}: the same set (said once, for {@code first}), or {@code a}'s
         * set inside {@code b}'s with nothing between them. A panel or tab of {@code a} shows over it by design and is
         * skipped. Two equal sets one of whose absent parts tells them apart are left to it.
         */
        Optional<String> problem(String a, Markers setA, String b, Markers setB, boolean first) {
            if (shownOver(b, a) || shownOver(a, b)) return Optional.empty();
            Set<String> keysA = setA.keys();
            Set<String> keysB = setB.keys();
            String nameA = shown.apply(a);
            String nameB = shown.apply(b);
            if (keysA.equals(keysB) && setA.absentKeys().equals(setB.absentKeys())) {
                if (!first) return Optional.empty();
                String own = ownPicture(a, b).map(p -> ": mark one by a part only it has (" + p + ")")
                        .orElse(": mark one by a part only it has");
                return Optional.of(nameA + " and " + nameB + " are told by the same parts ("
                        + String.join(" + ", keysA) + "), so a run cannot tell them apart" + own + ".");
            }
            if (keysB.containsAll(keysA) && keysB.size() > keysA.size()
                    && setA.absentKeys().stream().noneMatch(keysB::contains)) {
                // The sets alone cannot say which of b's parts a shows too (two screens of one app share its frame's
                // ids), so each is named, and only one a never shows tells them apart (2026-11-28).
                List<String> extra = keysB.stream().filter(k -> !keysA.contains(k)).toList();
                return Optional.of(nameA + ": every part telling it shows on " + nameB
                        + " too, which a run tells only by ranking the larger set first: add a marker only " + nameA
                        + " shows, or make " + (extra.size() == 1 ? extra.getFirst() : "one of " + String.join(", ", extra))
                        + " absent on " + nameA + " if " + nameA + " never shows it.");
            }
            return Optional.empty();
        }

        /** Whether {@code over} is a panel or a tab of {@code under}, shown over it. */
        private boolean shownOver(String over, String under) {
            return laws.panelOf(over).filter(under::equals).isPresent()
                    || laws.tabParent(over).filter(under::equals).isPresent();
        }

        /** A picture {@code a} names that {@code b} does not: one of its own a part could mark it by. */
        private Optional<String> ownPicture(String a, String b) {
            Set<String> theirs = new LinkedHashSet<>(pictures.apply(b));
            return pictures.apply(a).stream().filter(p -> !theirs.contains(p)).filter(Objects::nonNull).findFirst();
        }
    }
}
