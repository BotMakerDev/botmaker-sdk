// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.runlog.api.Level;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.internal.bot.InstalledRun;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;

/**
 * A walk over a whole screen map, independent of the bot's {@code main}: every screen reached breadth first from
 * the start (from where the game is, when it no longer shows the start), then from any screen the map still leads to,
 * every edge taken once, and what did not go as the map says written down as findings.
 *
 * <p>Pure: the game is behind {@link Moves} and the clock is {@code nowMs}, so tests script both. Never stuck
 * forever: an edge that fails is noted and the walk goes on; a screen it cannot get back to is recovered, then the
 * game restarted, and the walk gives up after {@link Budgets#restarts} restarts or past {@link Budgets#whole}. Only a
 * stop ({@code Bot.stop()}) leaves it by an exception.
 */
public final class MapWalk {

    private MapWalk() {}

    /** Why a screen's edges were left untried: the walk could not get to it, a game restart included. */
    public static final String NOT_GOT_TO = "could not get to it, even after a game restart";

    /** Something the walk met that the map does not say: {@code why} in words, {@code from}/{@code to} the screens. */
    public record Finding(Kind kind, String from, String to, String why) {

        /** Its line's message, each screen as {@code graph} shows it: {@code "Edge missed: Home → Shop, arrived at Bag"}. */
        public String said(ScreenGraph graph) {
            String where = from == null ? to == null ? null : graph.shown(to)
                    : to == null ? graph.shown(from) : graph.shown(from) + " → " + graph.shown(to);
            return kind.displayName() + ": " + (where == null ? "" : where + ", ") + why;
        }

        /**
         * Its line's values for the SDK's reports: {@link ScreenValues#FROM} and {@link ScreenValues#TO} as shown, and
         * {@link ScreenValues#SCREEN} the screen it is about — the one never reached, else the edge's {@code from} —
         * in place of the one the game is on as the line is said.
         */
        public Map<String, String> values(ScreenGraph graph) {
            Map<String, String> values = new LinkedHashMap<>();
            if (from != null) values.put(ScreenValues.FROM, graph.shown(from));
            if (to != null) values.put(ScreenValues.TO, graph.shown(to));
            String screen = kind == Kind.UNREACHED && to != null ? to : from;
            if (screen != null) values.put(ScreenValues.SCREEN, graph.shown(screen));
            return values;
        }

        public enum Kind {
            /** An edge that did not arrive where the map says: elsewhere, nowhere, or not in time. */
            EDGE_MISSED("edge_missed", "Edge missed", Level.WARN),
            /** A screen its edge led to that showed no screen of the map: its pictures no longer match. */
            PICTURES_CHANGED("pictures_changed", "Pictures changed", Level.ERROR),
            /** A screen the walk never reached. */
            UNREACHED("unreached", "Never reached", Level.ERROR);

            private final String id;
            private final String displayName;
            private final Level level;

            Kind(String id, String displayName, Level level) {
                this.id = id;
                this.displayName = displayName;
                this.level = level;
            }

            public String id() {
                return id;
            }

            public String displayName() {
                return displayName;
            }

            /** The level of the line that reports it. */
            public Level level() {
                return level;
            }
        }
    }

    /** Where the game is after an edge was taken. */
    public enum Arrival { AT_TARGET, ELSEWHERE, UNKNOWN, UNCHANGED, TIMED_OUT, NOT_NOW }

    /**
     * An edge's outcome: how it arrived, {@code at}, the screen the game shows (null when none of the map), and
     * {@code why} in words when the game said more than the arrival does (null: the arrival's own words).
     */
    public record Took(Arrival arrival, String at, String why) {

        public Took(Arrival arrival, String at) {
            this(arrival, at, null);
        }
    }

    /**
     * The game, as the walk moves it. Each call may throw {@code Bot.stop()}'s exception, which ends the walk; any
     * other exception counts as that move failing.
     */
    public interface Moves {

        /** Walks to {@code screen} by the map; whether the game shows it now. */
        boolean goTo(String screen);

        /**
         * Whether {@code edge} leads where it says now, the game on its {@code from}: its button shows the look the
         * edge needs ({@link ScreenGraph.Edge#state}). An edge that does not is not taken, as one whose method says no.
         */
        default boolean open(ScreenGraph.Edge edge) {
            return true;
        }

        /**
         * Presses {@code edge}'s input from its {@code from} (or waits, for one {@link ScreenGraph.Edge#onItsOwn}),
         * every wait of it over within {@code withinMs}: the walk's time for one way bounds it while it runs.
         */
        Took take(ScreenGraph.Edge edge, long withinMs);

        /**
         * The screen of the map the game shows now, a loader the map lacks waited out a while; empty when none
         * shows. Where the walk begins when it cannot get to the start.
         */
        default Optional<String> where() {
            return Optional.empty();
        }

        /** Why the last {@link #where()} found no screen ("the game looks frozen…"); null when it cannot say. */
        default String lost() {
            return null;
        }

        /** Walks to any screen of the map; whether it got there. */
        boolean recover();

        /** Restarts the game and walks to its home. */
        void restart();
    }

    /** Time for one edge, time for the whole walk, and how many game restarts it may spend. */
    public record Budgets(Duration edge, Duration whole, int restarts) {

        public static final Budgets DEFAULT = new Budgets(Duration.ofSeconds(30), Duration.ofMinutes(30), 5);
    }

    /**
     * What the walk did: the map's {@code screens} and how many it {@code reached}; its {@code edges}, how many
     * arrived ({@code ok}) and how many were never tried (deadline, restart cap, a screen it could not get back to).
     */
    public record Summary(int screens, int reached, int edges, int ok, int notTried, List<Finding> findings) {

        /** The walk's last line: {@code "Map check: 3/4 screens, 5/6 edges, 1 not tried"}. */
        public String said() {
            return "Map check: " + reached + "/" + screens + " screens, " + ok + "/" + edges + " edges, " + notTried
                    + " not tried";
        }

        /** That line's values, the counts by {@link ScreenValues}' keys. */
        public Map<String, String> values() {
            Map<String, String> values = new LinkedHashMap<>();
            values.put(ScreenValues.SCREENS, String.valueOf(screens));
            values.put(ScreenValues.REACHED, String.valueOf(reached));
            values.put(ScreenValues.EDGES, String.valueOf(edges));
            values.put(ScreenValues.OK, String.valueOf(ok));
            values.put(ScreenValues.NOT_TRIED, String.valueOf(notTried));
            return values;
        }
    }

    /** Walks {@code graph} through {@code moves} within {@code budgets}, timed by {@code nowMs}. */
    public static Summary walk(ScreenGraph graph, Moves moves, Budgets budgets, LongSupplier nowMs) {
        return walk(graph, moves, budgets, nowMs, finding -> {});
    }

    /**
     * {@link #walk(ScreenGraph, Moves, Budgets, LongSupplier)}, handing {@code found} each finding as it is found, so
     * the ones found before a stop are said: an edge's when it is taken, a screen's once the walk ends whole.
     */
    public static Summary walk(ScreenGraph graph, Moves moves, Budgets budgets, LongSupplier nowMs,
                               Consumer<Finding> found) {
        List<ScreenGraph.Edge> edges = graph.edges();
        int screens = graph.screens().size();
        Optional<String> start = graph.start();
        if (start.isEmpty()) {
            Finding none = new Finding(Finding.Kind.UNREACHED, null, null, "the map has no start screen");
            found.accept(none);
            return new Summary(screens, 0, edges.size(), 0, edges.size(), List.of(none));
        }
        Map<String, List<ScreenGraph.Edge>> in = new LinkedHashMap<>();
        for (ScreenGraph.Edge edge : edges) in.computeIfAbsent(edge.to(), k -> new ArrayList<>()).add(edge);

        long began = nowMs.getAsLong();
        long whole = budgets.whole().toMillis();
        long perEdge = budgets.edge().toMillis();
        // A start the game no longer shows (a consent once accepted): the walk begins where the game is.
        String first = start.get();
        String lost = null;
        if (!goTo(moves, start.get())) {
            Optional<String> at = where(moves);
            if (at.isPresent()) first = at.get();
            else lost = moves.lost();
        }
        Set<String> reached = new LinkedHashSet<>(List.of(first));
        // The screens whose edges are walked from, and the edges not taken up yet, by their index in edges().
        Set<String> open = new LinkedHashSet<>(reached);
        Set<Integer> left = new LinkedHashSet<>(IntStream.range(0, edges.size()).boxed().toList());
        Map<String, Map<String, Long>> costs = new HashMap<>();
        String here = lost == null ? first : null;
        Set<String> jumped = new LinkedHashSet<>();
        Set<ScreenGraph.Edge> tried = new LinkedHashSet<>();
        Map<String, String> unknown = new LinkedHashMap<>();
        List<Finding> findings = new ArrayList<>();
        Consumer<Finding> note = finding -> {
            findings.add(finding);
            found.accept(finding);
        };
        int ok = 0;
        int restarts = 0;

        walk:
        while (true) {
            // The next edge is the untried one nearest where the game is, so the walk finishes a screen's
            // neighbourhood before it travels back; of equal cost, one to a screen not reached yet (a way back
            // waits until the screens ahead are done), then the earliest in edges(). The cost is the map's, every
            // way open; goTo finds the way the game allows now.
            Map<String, Long> away = here == null ? Map.of() : costs.computeIfAbsent(here, graph::costsFrom);
            Integer pick = null;
            long best = Long.MAX_VALUE;
            for (Integer i : left) {
                ScreenGraph.Edge edge = edges.get(i);
                if (!open.contains(edge.from())) continue;
                long cost = Math.min(away.getOrDefault(edge.from(), Long.MAX_VALUE / 2), Long.MAX_VALUE / 2) * 2
                        + (reached.contains(edge.to()) ? 1 : 0);
                if (pick == null || cost < best) {
                    pick = i;
                    best = cost;
                }
            }
            if (pick == null) {
                // Nothing left behind the screens reached: one not reached yet may be, by the map, from where the
                // game is now (the screens behind a start the game skips). Each is tried once; never one whose
                // pictures did not show, nor one whose every way in is closed now.
                String next = null;
                for (String screen : graph.screens().keySet()) {
                    if (nowMs.getAsLong() - began > whole) break walk;
                    if (reached.contains(screen) || unknown.containsKey(screen) || !jumped.add(screen)
                            || in.getOrDefault(screen, List.of()).stream().noneMatch(MapWalk::leadsNow)
                            || graph.screen(screen).map(MapScreen::isOverlay).orElse(false)) continue;
                    if (goTo(moves, screen)) {
                        next = screen;
                        break;
                    }
                }
                if (next == null) break;
                reached.add(next);
                open.add(next);
                here = next;
                continue;
            }
            if (nowMs.getAsLong() - began > whole) break;
            left.remove(pick);
            ScreenGraph.Edge edge = edges.get(pick);
            String screen = edge.from();
            // An edge that leads elsewhere now, by its own method, is not taken: no finding of a healthy map.
            if (!leadsNow(edge)) continue;
            if (!goTo(moves, screen) && !(recover(moves) && goTo(moves, screen))) {
                boolean back = false;
                if (restarts < budgets.restarts()) {
                    restarts++;
                    restart(moves);
                    back = goTo(moves, screen);
                }
                if (!back) {
                    here = null;
                    // The last restart allowed is spent and the game still lost: the walk ends on this screen.
                    if (restarts >= budgets.restarts()) {
                        note.accept(new Finding(Finding.Kind.UNREACHED, screen, null,
                                "gave up after " + restarts + " restarts"
                                        + (lost != null && screen.equals(start.get()) ? "; " + lost : "")));
                        break;
                    }
                    // Its edges are left untried: said, or a start the game never shows ends the walk silently.
                    note.accept(new Finding(Finding.Kind.UNREACHED, screen, null,
                            lost != null && screen.equals(start.get()) ? lost : NOT_GOT_TO));
                    open.remove(screen);
                    continue;
                }
            }
            here = screen;
            if (!open(moves, edge)) continue;
            tried.add(edge);
            long before = nowMs.getAsLong();
            Took took;
            String crash = null;
            try {
                took = moves.take(edge, perEdge);
            } catch (RuntimeException e) {
                rethrowStop(e);
                took = null;
                crash = e.toString();
            }
            Arrival arrival = took == null || took.arrival() == null || nowMs.getAsLong() - before > perEdge
                    ? Arrival.TIMED_OUT : took.arrival();
            // A popup is left by its own rules, back to where it opened, as the walk counts it.
            here = switch (arrival) {
                case AT_TARGET -> graph.screen(edge.to()).map(MapScreen::isOverlay).orElse(false) ? screen : edge.to();
                case NOT_NOW, UNCHANGED -> screen;
                case ELSEWHERE -> took.at();
                case TIMED_OUT, UNKNOWN -> null;
            };
            switch (arrival) {
                case AT_TARGET -> {
                    ok++;
                    // A popup is left by its own rules, never walked to: its edges are not taken.
                    boolean popup = graph.screen(edge.to()).map(MapScreen::isOverlay).orElse(false);
                    if (reached.add(edge.to()) && !popup) open.add(edge.to());
                }
                // Nothing pressed, its way closed now (locked, its method, a disabled look): as one not tried.
                case NOT_NOW -> tried.remove(edge);
                case ELSEWHERE -> note.accept(missed(edge, took.at() == null ? "arrived elsewhere"
                        : "arrived at " + graph.shown(took.at())));
                case UNCHANGED -> note.accept(missed(edge, took.why() != null ? took.why() : "nothing happened"));
                case TIMED_OUT -> note.accept(missed(edge, crash != null ? "failed: " + crash
                        : "no screen after " + budgets.edge().toSeconds() + " s"));
                case UNKNOWN -> unknown.putIfAbsent(edge.to(), edge.from());
            }
        }

        unknown.forEach((to, from) -> {
            if (!reached.contains(to)) note.accept(new Finding(Finding.Kind.PICTURES_CHANGED, from, to,
                    "its edge from " + graph.shown(from) + " showed no screen of the map"));
        });
        for (Map.Entry<String, MapScreen> entry : graph.screens().entrySet()) {
            String screen = entry.getKey();
            if (reached.contains(screen) || unknown.containsKey(screen) || entry.getValue().isOverlay()) continue;
            // A start the game skips (a consent once accepted) is no finding: the walk began where the game was.
            if (screen.equals(start.get()) && !first.equals(start.get())) continue;
            List<ScreenGraph.Edge> into = in.getOrDefault(screen, List.of());
            if (into.isEmpty()) {
                note.accept(new Finding(Finding.Kind.UNREACHED, null, screen, "no edge leads to it"));
                continue;
            }
            // Behind the first screen, in the order the walk reached them, whose edge to it was tried; a screen
            // behind edges never tried is no finding.
            reached.stream().filter(from -> into.stream().anyMatch(e -> e.from().equals(from) && tried.contains(e)))
                    .findFirst()
                    .ifPresent(from -> note.accept(new Finding(Finding.Kind.UNREACHED, from, screen,
                            "behind " + graph.shown(from))));
        }
        return new Summary(screens, reached.size(), edges.size(), ok, edges.size() - tried.size(),
                List.copyOf(findings));
    }

    private static Finding missed(ScreenGraph.Edge edge, String why) {
        return new Finding(Finding.Kind.EDGE_MISSED, edge.from(), edge.to(), why);
    }

    // Each move that throws anything but a stop failed: it did not get there, or its edge timed out.

    private static boolean goTo(Moves moves, String screen) {
        try {
            return moves.goTo(screen);
        } catch (RuntimeException e) {
            rethrowStop(e);
            return false;
        }
    }

    private static Optional<String> where(Moves moves) {
        try {
            return moves.where();
        } catch (RuntimeException e) {
            rethrowStop(e);
            return Optional.empty();
        }
    }

    private static boolean recover(Moves moves) {
        try {
            return moves.recover();
        } catch (RuntimeException e) {
            rethrowStop(e);
            return false;
        }
    }

    private static void restart(Moves moves) {
        try {
            moves.restart();
        } catch (RuntimeException e) {
            rethrowStop(e);
        }
    }

    /** Whether {@code edge} is open; one whose look could not be read is taken, so its press says what is wrong. */
    private static boolean open(Moves moves, ScreenGraph.Edge edge) {
        try {
            return moves.open(edge);
        } catch (RuntimeException e) {
            rethrowStop(e);
            return true;
        }
    }

    /**
     * Whether {@code edge}'s own method ({@code Way.when}) says yes, it leads there now; true without one. Unknown is
     * not tried, so it is never a finding.
     */
    private static boolean leadsNow(ScreenGraph.Edge edge) {
        return Conditions.answer(edge.when()) == Answer.YES;
    }

    /** Rethrows {@code e} when it is a stop, or wraps one (a move run on an executor). */
    private static void rethrowStop(RuntimeException e) {
        for (Throwable at = e; at != null; at = at.getCause() == at ? null : at.getCause()) {
            if (InstalledRun.isStop(at)) throw (RuntimeException) at;
        }
    }
}
