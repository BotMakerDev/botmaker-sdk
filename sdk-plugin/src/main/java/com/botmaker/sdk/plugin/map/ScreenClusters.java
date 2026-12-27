// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.map.ScreenCards.Link;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The map's groups, worked out from its ways alone (spec 2026-11-09 § Groups): screens that link to each other more
 * than to the rest. Louvain modularity over the ways taken undirected, a pair weighing as many ways as join it, nodes
 * visited in the map's order so the same map always gives the same groups. A group of one screen is no group.
 */
final class ScreenClusters {

    /** One group: {@code name} is its screen with the most ways, {@code screens} its members in the map's order. */
    record Group(String name, List<String> screens) {

        Group {
            screens = List.copyOf(screens);
        }
    }

    /** The name of the group of the screens no button opens: no screen's, whose constant is a Java name. */
    static final String NOT_OPENED = "";

    /** A move must gain more than this to be made: rounding never moves a screen back and forth. */
    private static final double EPSILON = 1e-12;

    private ScreenClusters() {}

    /**
     * The groups of {@code screens} by {@code ways}, in the order of their first member. A way to or from a screen not
     * in {@code screens}, or from a screen to itself, counts for nothing.
     */
    static List<Group> of(List<String> screens, List<Link> ways) {
        int n = screens.size();
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < n; i++) index.putIfAbsent(screens.get(i), i);
        double[][] weight = new double[n][n];
        int[] degree = new int[n];
        for (Link way : ways) {
            Integer a = index.get(way.from());
            Integer b = index.get(way.to());
            if (a == null || b == null || a.equals(b)) continue;
            weight[a][b]++;
            weight[b][a]++;
            degree[a]++;
            degree[b]++;
        }
        // Each screen's group, by index; refined level by level, each level's groups being the next level's nodes.
        int[] groupOf = new int[n];
        for (int i = 0; i < n; i++) groupOf[i] = i;
        double[][] level = weight;
        while (true) {
            int[] moved = oneLevel(level);
            int count = 0;
            for (int g : moved) count = Math.max(count, g + 1);
            if (count == level.length) break;
            for (int i = 0; i < n; i++) groupOf[i] = moved[groupOf[i]];
            level = folded(level, moved, count);
        }

        Map<Integer, List<Integer>> members = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) members.computeIfAbsent(groupOf[i], g -> new ArrayList<>()).add(i);
        List<Group> groups = new ArrayList<>();
        for (List<Integer> group : members.values()) {
            if (group.size() < 2) continue;
            int busiest = group.getFirst();
            for (int i : group) if (degree[i] > degree[busiest]) busiest = i;
            groups.add(new Group(screens.get(busiest), group.stream().map(screens::get).toList()));
        }
        return groups;
    }

    /**
     * Every screen of {@code screens} in a group: those of {@link #of}, over the screens not in {@code apart} (windows
     * that open by themselves); each other one as {@link #kept} puts it. In the order of {@link #of}'s.
     */
    static List<Group> all(List<String> screens, List<Link> links, Set<String> apart, Map<String, Link> mainWays,
                           String root) {
        List<Group> groups = of(screens.stream().filter(s -> !apart.contains(s)).toList(), links);
        return kept(groups, screens, mainWays, root);
    }

    /**
     * {@code before} with the map as it is now, no screen changing group: a screen gone is dropped, and a new one
     * joins the group of the screen that opens it first, at its end. One nothing opens goes to {@link #NOT_OPENED},
     * the last group; {@code root}, which nothing need open, starts a group of its own.
     */
    static List<Group> kept(List<Group> before, List<String> screens, Map<String, Link> mainWays, String root) {
        Map<String, List<String>> members = new LinkedHashMap<>();
        Map<String, String> groupOf = new HashMap<>();
        Set<String> now = new HashSet<>(screens);
        for (Group group : before) {
            for (String screen : group.screens()) {
                if (!now.contains(screen)) continue;
                members.computeIfAbsent(group.name(), k -> new ArrayList<>()).add(screen);
                groupOf.put(screen, group.name());
            }
        }
        for (String screen : screens) {
            if (groupOf.containsKey(screen)) continue;
            // Up the main ways to a screen that has a group: several may be new at once, listed in any order.
            List<String> added = new ArrayList<>();
            String at = screen;
            while (at != null && !groupOf.containsKey(at)) {
                added.addFirst(at);
                Link way = mainWays.get(at);
                at = way == null ? null : way.from();
            }
            String group = at != null ? groupOf.get(at) : added.getFirst().equals(root) ? root : NOT_OPENED;
            for (String each : added) {
                members.computeIfAbsent(group, k -> new ArrayList<>()).add(each);
                groupOf.put(each, group);
            }
        }
        List<Group> groups = new ArrayList<>();
        members.forEach((name, all) -> {
            // Named after a screen that was deleted: the group's first is its main one now.
            boolean named = name.equals(NOT_OPENED) || all.contains(name);
            groups.add(new Group(named ? name : all.getFirst(), all));
        });
        groups.sort((a, b) -> Boolean.compare(a.name().equals(NOT_OPENED), b.name().equals(NOT_OPENED)));
        return List.copyOf(groups);
    }

    /**
     * Louvain's first phase over {@code weight}: each node in turn moves to the neighbouring group that gains the most
     * modularity, until a pass moves none. Answers each node's group, numbered by first member from 0.
     */
    private static int[] oneLevel(double[][] weight) {
        int n = weight.length;
        double[] degree = new double[n];
        double total = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) degree[i] += weight[i][j];
            total += degree[i];
        }
        int[] group = new int[n];
        double[] tot = new double[n];
        for (int i = 0; i < n; i++) {
            group[i] = i;
            tot[i] = degree[i];
        }
        if (total == 0) return group;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 0; i < n; i++) {
                int was = group[i];
                tot[was] -= degree[i];
                double[] toGroup = new double[n];
                for (int j = 0; j < n; j++) if (j != i && weight[i][j] > 0) toGroup[group[j]] += weight[i][j];
                int best = was;
                double bestGain = toGroup[was] - tot[was] * degree[i] / total;
                for (int j = 0; j < n; j++) {
                    int g = group[j];
                    if (j == i || weight[i][j] <= 0 || g == best) continue;
                    double gain = toGroup[g] - tot[g] * degree[i] / total;
                    if (gain > bestGain + EPSILON) {
                        best = g;
                        bestGain = gain;
                    }
                }
                group[i] = best;
                tot[best] += degree[i];
                if (best != was) changed = true;
            }
        }
        Map<Integer, Integer> renumbered = new HashMap<>();
        int[] numbered = new int[n];
        for (int i = 0; i < n; i++) numbered[i] = renumbered.computeIfAbsent(group[i], g -> renumbered.size());
        return numbered;
    }

    /** {@code weight} with each group of {@code group} made one node: the weights between groups summed. */
    private static double[][] folded(double[][] weight, int[] group, int count) {
        double[][] folded = new double[count][count];
        for (int i = 0; i < weight.length; i++) {
            for (int j = 0; j < weight.length; j++) folded[group[i]][group[j]] += weight[i][j];
        }
        return folded;
    }
}
