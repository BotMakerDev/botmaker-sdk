// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.internal.screens.ScreenGraph.Presence;
import org.jgrapht.Graph;
import org.jgrapht.Graphs;
import org.jgrapht.alg.shortestpath.DijkstraShortestPath;
import org.jgrapht.graph.DirectedPseudograph;
import org.jgrapht.graph.DirectedWeightedPseudograph;
import org.jgrapht.graph.EdgeReversedGraph;
import org.jgrapht.graph.MaskSubgraph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntPredicate;

/**
 * The map's graph algorithms, on JGraphT (spec {@code 2026-11-22-jgrapht-map-graph-design.md}); {@link MapLaws} asks
 * them and no other class names a JGraphT type. It sees the map as {@link Hop}s alone, so a run's map and the bot's
 * Java as written are searched alike (plan {@code 2026-12-14-tools-read-expr-parts.md}, 2b-iii).
 *
 * <p>A way back returns where the game came from, so whether one may be taken depends on the step before it. The
 * search graph's nodes are therefore walk states, a screen and the screen its last way in left from, and the rule is
 * in the graph's edges: a way back after a way in from another screen than the one it leads to has no edge. Each
 * screen also has one arrival node, reached from each of its states at no cost, so a search to a screen has one
 * target.
 */
final class MapGraph {

    /**
     * One step between two screens, as the search needs it.
     *
     * @param back      whether it is a way back
     * @param onItsOwn  whether {@code to} follows {@code from} by itself, nothing pressed
     * @param pressed   whether it names the input it presses; a way back of none presses the usual close button
     * @param landsSaid whether {@code from} says where its way back lands, whatever came before
     * @param cost      what taking it costs, in ms
     */
    record Hop(String from, String to, boolean back, boolean onItsOwn, boolean pressed, boolean landsSaid,
               long cost) {}

    /** What one step weighs beyond its cost: of paths that cost the same, the one of fewer steps is lighter. */
    private static final long PER_STEP = 1024;

    private sealed interface Node permits State, Arrival {}

    /** Being on {@code screen}, its last way in from {@code cameFrom}; null after a way back, one on its own, or none. */
    private record State(String screen, String cameFrom) implements Node {}

    /** Being on {@code screen}, however the game came. */
    private record Arrival(String screen) implements Node {}

    private sealed interface Link permits Move, Arrive {}

    /** Taking the edge number {@code index} from {@code from}. */
    private record Move(State from, int index) implements Link {}

    /** Arriving: from a state to its screen's arrival node. */
    private record Arrive(State from) implements Link {}

    /** The search graph of {@link #edges}, each its number there. */
    private record Search(Graph<Node, Link> graph) {}

    /** The map's screens in declared order: a path begins and ends on one, though an edge may lead to a screen of none. */
    private final List<String> screens;
    private final Set<String> popups;
    /** Whether the game has a usual close button, which a way back of no input of its own presses. */
    private final boolean close;
    /** The map's ways in, no way back: the screen each is on to the one it opens. */
    private final List<Hop> ways;
    /** Every edge: the ways in, the ways back and the tabs' copies ({@link MapLaws#edges}). */
    private final List<Hop> edges;
    /** The screens and their ways in, each edge its number in {@link #ways}. */
    private final Graph<String, Integer> plain;
    /** {@link #search}, once built: only a path or a cost needs it, so a race only builds it twice. */
    private Search search;
    /** {@link #over}'s graphs, by the overlay and what is below it: a walk asks one several times a step. */
    private final Map<List<String>, MapGraph> over = new ConcurrentHashMap<>();

    private MapGraph(List<String> screens, Set<String> popups, boolean close, List<Hop> ways, List<Hop> edges) {
        this.screens = List.copyOf(screens);
        this.popups = Set.copyOf(popups);
        this.close = close;
        this.ways = List.copyOf(ways);
        this.edges = List.copyOf(edges);
        Graph<String, Integer> graph = new DirectedPseudograph<>(Integer.class);
        screens.forEach(graph::addVertex);
        for (int i = 0; i < this.ways.size(); i++) {
            graph.addVertex(this.ways.get(i).from());
            graph.addVertex(this.ways.get(i).to());
            graph.addEdge(this.ways.get(i).from(), this.ways.get(i).to(), i);
        }
        this.plain = graph;
    }

    /**
     * The graphs of a map: its screens and their ways in, built now, and the search graph of its {@code edges}, each
     * weighted by its cost, built when a path or a cost is first asked.
     */
    static MapGraph of(List<String> screens, Set<String> popups, boolean close, List<Hop> ways, List<Hop> edges) {
        return new MapGraph(screens, popups, close, ways, edges);
    }

    /**
     * This graph with {@code overlay} left to {@code below}, what the game shows under it now, not to the screen it was
     * made known from: Item info opened from Home shows over the Cart too. An overlay that says where its way back
     * lands
     * lands there. This graph itself for no {@code below}, or an {@code overlay} with no such way back.
     */
    MapGraph over(String overlay, String below) {
        if (below == null || edges.stream().noneMatch(edge -> leaves(edge, overlay) && !edge.to().equals(below))) {
            return this;
        }
        return over.computeIfAbsent(List.of(overlay, below), key -> new MapGraph(screens, popups, close, ways,
                edges.stream().map(edge -> !leaves(edge, overlay) ? edge : new Hop(edge.from(), below, true,
                        edge.onItsOwn(), edge.pressed(), false, edge.cost())).toList()));
    }

    private static boolean leaves(Hop edge, String overlay) {
        return edge.back() && !edge.landsSaid() && edge.from().equals(overlay);
    }

    /** {@code map}'s graphs, as its rules build them. */
    static MapGraph of(ScreenGraph map) {
        return map.laws().graph();
    }

    private Search search() {
        Search built = search;
        if (built == null) search = built = search(screens, edges);
        return built;
    }

    private static Search search(List<String> screens, List<Hop> edges) {
        Graph<Node, Link> graph = new DirectedWeightedPseudograph<>(Link.class);
        Map<String, List<State>> states = new LinkedHashMap<>();
        screens.forEach(screen -> state(graph, states, new State(screen, null)));
        for (Hop edge : edges) {
            state(graph, states, new State(edge.from(), null));
            state(graph, states, after(edge));
        }
        for (List<State> at : List.copyOf(states.values())) {
            for (State from : at) {
                for (int i = 0; i < edges.size(); i++) {
                    Hop edge = edges.get(i);
                    if (!edge.from().equals(from.screen()) || refused(from, edge)) continue;
                    Move move = new Move(from, i);
                    graph.addEdge(from, after(edge), move);
                    graph.setEdgeWeight(move, edge.cost() * PER_STEP + 1);
                }
            }
        }
        return new Search(graph);
    }

    private static void state(Graph<Node, Link> graph, Map<String, List<State>> states, State state) {
        List<State> at = states.computeIfAbsent(state.screen(), screen -> {
            graph.addVertex(new Arrival(screen));
            return new ArrayList<>();
        });
        if (!graph.addVertex(state)) return;
        at.add(state);
        Arrive arrive = new Arrive(state);
        graph.addEdge(state, new Arrival(state.screen()), arrive);
        graph.setEdgeWeight(arrive, 0);
    }

    /** The state {@code edge} leaves the game in. */
    private static State after(Hop edge) {
        return new State(edge.to(), edge.back() || edge.onItsOwn() ? null : edge.from());
    }

    /**
     * A way back returns where the game came from: after a way in from elsewhere it leads there again, not here. One
     * whose landing its screen states lands there whatever came before.
     */
    private static boolean refused(State from, Hop edge) {
        return edge.back() && from.cameFrom() != null && !from.cameFrom().equals(edge.to()) && !edge.landsSaid();
    }

    /**
     * The quickest edges {@code usable} allows from {@code from} to {@code to}, by their numbers in the edges: least
     * total cost; of equal cost, fewest edges; then, step by step from {@code from}, the edge first in order. Empty
     * when none leads there or either screen is not on the map; no edges from a screen to itself.
     */
    Optional<List<Integer>> pathTo(String from, String to, IntPredicate usable) {
        if (!screens.contains(from) || !screens.contains(to)) return Optional.empty();
        State start = new State(from, null);
        Arrival end = new Arrival(to);
        if (from.equals(to)) return Optional.of(List.of());
        Graph<Node, Link> open = usableOnly(search(), usable);
        // Searched backward from the screen, so each state knows what is left to it, and the path is chosen forward
        // from the start, the first edge in map order at each step that keeps to the least.
        DijkstraShortestPath.SingleSourcePaths<Node, Link> left =
                new DijkstraShortestPath<>(new EdgeReversedGraph<>(open)).getPaths(end);
        if (left.getWeight(start) == Double.POSITIVE_INFINITY) return Optional.empty();
        List<Integer> path = new ArrayList<>();
        State at = start;
        while (!at.screen().equals(to)) {
            Move best = null;
            for (Link link : open.outgoingEdgesOf(at)) {
                if (!(link instanceof Move move) || best != null && move.index() >= best.index()) continue;
                if (open.getEdgeWeight(move) + left.getWeight(open.getEdgeTarget(move)) == left.getWeight(at)) {
                    best = move;
                }
            }
            if (best == null) return Optional.empty();
            path.add(best.index());
            at = (State) open.getEdgeTarget(best);
        }
        return Optional.of(List.copyOf(path));
    }

    /**
     * What the quickest path {@code usable} allows from {@code from} costs to each screen it reaches: {@code from}
     * itself at 0. Empty for a screen not on the map.
     */
    Map<String, Long> costsFrom(String from, IntPredicate usable) {
        if (!screens.contains(from)) return Map.of();
        Search search = search();
        DijkstraShortestPath.SingleSourcePaths<Node, Link> paths =
                new DijkstraShortestPath<>(usableOnly(search, usable)).getPaths(new State(from, null));
        Map<String, Long> costs = new LinkedHashMap<>();
        for (Node node : search.graph().vertexSet()) {
            if (!(node instanceof Arrival(String screen)) || !screens.contains(screen)) continue;
            double weight = paths.getWeight(node);
            if (weight != Double.POSITIVE_INFINITY) costs.put(screen, (long) weight / PER_STEP);
        }
        return costs;
    }

    /**
     * Every screen's presence: {@link Presence#ALWAYS} for one reached from {@code sources} through ways in that
     * {@code each} (one per way in, in order) says are always there, else {@link Presence#SOMETIMES} for one reached
     * through ways that are at least at times, else {@link Presence#LOCKED}. A loop of ways reaches nothing new, so it
     * adds nothing.
     */
    Map<String, Presence> presences(Set<String> sources, List<Presence> each) {
        Map<String, Presence> known = new HashMap<>();
        screens.forEach(screen -> known.put(screen, Presence.LOCKED));
        // The worse level first, so the better overwrites what it also reaches.
        for (Presence level : List.of(Presence.SOMETIMES, Presence.ALWAYS)) {
            Graph<String, Integer> open = new MaskSubgraph<>(plain, screen -> false,
                    way -> each.get(way).ordinal() > level.ordinal());
            reached(open, sources).stream().filter(screens::contains).forEach(screen -> known.put(screen, level));
        }
        return known;
    }

    /**
     * The screens that follow {@code screen} on its own, and those that follow them in turn, nearest first and, of
     * equal distance, in declared order; at most {@code most}.
     */
    List<String> followers(String screen, int most) {
        if (!plain.containsVertex(screen)) return List.of();
        Graph<String, Integer> onItsOwn = new MaskSubgraph<>(plain, s -> false, way -> !ways.get(way).onItsOwn());
        return reached(onItsOwn, List.of(screen)).stream().filter(s -> !s.equals(screen)).limit(most).toList();
    }

    /** The screens {@code screen}'s {@code counted} ways in are on, and theirs in turn, {@code most} at most. */
    Set<String> dependsOn(String screen, int most, IntPredicate counted) {
        if (!plain.containsVertex(screen)) return Set.of();
        Set<String> found = new LinkedHashSet<>();
        Graph<String, Integer> open = new MaskSubgraph<>(plain, s -> false, way -> !counted.test(way));
        for (String s : reached(new EdgeReversedGraph<>(open), Graphs.predecessorListOf(open, screen))) {
            if (found.size() >= most) break;
            found.add(s);
        }
        return found;
    }

    /**
     * The screens a run reaches from {@code home} by the map's edges and cannot come back from, in declared order: no
     * way out of them, nor out of where they lead, leads to {@code home} again. An overlay is never one,
     * it is closed as any popup is, nor a screen a way on its own leaves, which the game leaves by itself. A way
     * back of
     * no input of its own presses the game's usual close button, so it leads nowhere when the map has none. Empty when
     * {@code home} is not on the map.
     */
    List<String> traps(String home) {
        if (!screens.contains(home)) return List.of();
        Graph<String, Integer> every = new DirectedPseudograph<>(Integer.class);
        every.addVertex(home);
        Set<String> leftOnItsOwn = new HashSet<>();
        for (int i = 0; i < edges.size(); i++) {
            Hop edge = edges.get(i);
            if (!edge.pressed() && !edge.onItsOwn() && !close) continue;
            every.addVertex(edge.from());
            every.addVertex(edge.to());
            every.addEdge(edge.from(), edge.to(), i);
            if (edge.onItsOwn()) leftOnItsOwn.add(edge.from());
        }
        Set<String> there = reached(every, List.of(home));
        Set<String> back = reached(new EdgeReversedGraph<>(every), List.of(home));
        return screens.stream().filter(c -> there.contains(c) && !back.contains(c))
                .filter(c -> !popups.contains(c) && !leftOnItsOwn.contains(c)).toList();
    }

    /**
     * What {@code graph} reaches from {@code starts}, the starts included, breadth first from all of them at once:
     * nearest first, so a cap keeps the nearest of every start's. JGraphT's iterator of several starts goes through
     * all one start reaches before the next.
     */
    private static Set<String> reached(Graph<String, Integer> graph, Collection<String> starts) {
        Set<String> found = new LinkedHashSet<>(starts);
        Deque<String> next = new ArrayDeque<>(found);
        while (!next.isEmpty()) {
            for (String to : Graphs.successorListOf(graph, next.poll())) if (found.add(to)) next.add(to);
        }
        return found;
    }

    /**
     * The graph of the edges {@code usable} allows. It is asked once per edge, before the search: a walk's test may
     * match a picture or read a condition that changes, and the search reads each edge many times.
     */
    private Graph<Node, Link> usableOnly(Search search, IntPredicate usable) {
        boolean[] open = new boolean[edges.size()];
        for (int i = 0; i < open.length; i++) open[i] = usable.test(i);
        return new MaskSubgraph<>(search.graph(), node -> false,
                link -> link instanceof Move move && !open[move.index()]);
    }
}
