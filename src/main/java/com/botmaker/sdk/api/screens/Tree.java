// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Buttons of a {@link Screen} linked in a tree that scrolls in two dimensions — a game's research or skill tree:
 * {@code Tree.of(List.of(Node.of(Pictures.DAMAGE), Node.of(Pictures.HEALTH).beside(…))).dragged()}.
 *
 * <p>Each node is the picture of one of the screen's {@link Button buttons}, a field of its own, so a body presses it
 * as any other ({@code TREE_I.fistFight}); the tree says how to bring it into view. Nothing places a node on the
 * screen: each is placed {@link Node#beside} a node it is connected to, in that node's size, and a walk follows those
 * offsets from a node in view (the user's call, 2026-10-17). The tree says only how it is scrolled: {@link #dragged
 * by dragging}, {@link #wheel by the wheel}, or neither when it fits on the screen.
 *
 * <p>Its traits are its nodes' defaults, as a {@link Strip}'s are its members'.
 *
 * @param nodes        its nodes, in the order they are written
 * @param isDragged    whether the view is dragged to scroll it
 * @param wheel        how many notches one wheel scroll turns, for a tree the wheel scrolls; 0 when it does not
 * @param traits       what it says besides how it acts, for its nodes; {@link Traits#NONE} when null
 * @deprecated since 2026-11-28: a {@link Scrolling} area both ways {@link Scrolling#holding holding} the nodes'
 *     pictures, which survey_area places in its content; Studio's upgrade rewrites a tree by the SDK's {@code @Migrate}
 *     rules, its links and offsets dropped; the next release deletes it.
 */
@Deprecated(forRemoval = true)
public record Tree(List<Node> nodes, boolean isDragged, int wheel, Traits traits) implements Input {

    public Tree {
        nodes = nodes == null ? List.of() : List.copyOf(nodes);
        traits = traits == null ? Traits.NONE : traits;
    }

    /** One step of a walk from a node to a connected one, by the offset written on either. */
    public record Step(ImageTemplate from, ImageTemplate to, Beside beside, boolean reversed) {}

    /** The buttons {@code nodes}, fitting on the screen until {@link #dragged} or {@link #wheel}. */
    public static Tree of(List<Node> nodes) {
        return new Tree(nodes, false, 0, Traits.NONE);
    }

    /** This tree, scrolled by dragging its view. */
    public Tree dragged() {
        return new Tree(nodes, true, wheel, traits);
    }

    /** This tree, scrolled by the wheel, {@code notches} a scroll: how far only, a walk turns it the way a node lies. */
    public Tree wheel(int notches) {
        return new Tree(nodes, isDragged, notches, traits);
    }

    /** This tree, saying {@code traits} instead; how it acts stays. Private: a link is written as called. */
    private Tree with(Traits traits) {
        return new Tree(nodes, isDragged, wheel, traits);
    }

    @Override
    public Tree tried() {
        return new Tree(nodes, isDragged, wheel, traits.tried());
    }

    @Override
    public Tree untried() {
        return new Tree(nodes, isDragged, wheel, traits.untried());
    }

    @Override
    public Tree failed(String why) {
        return new Tree(nodes, isDragged, wheel, traits.failed(why));
    }

    @Override
    public Tree leaving() {
        return new Tree(nodes, isDragged, wheel, traits.leaving());
    }

    @Override
    public Tree info() {
        return new Tree(nodes, isDragged, wheel, traits.info());
    }

    @Override
    public Tree never(String why) {
        return new Tree(nodes, isDragged, wheel, traits.never(why));
    }

    @Override
    public Tree free() {
        return new Tree(nodes, isDragged, wheel, traits.free());
    }

    @Override
    public <G, T> Tree spends(Params.Of<G, T> fact) {
        return new Tree(nodes, isDragged, wheel, traits.spends(fact));
    }

    @Override
    public Tree verdict(Verdict verdict) {
        return new Tree(nodes, isDragged, wheel, traits.verdict(verdict));
    }

    @Override
    public Tree occasional() {
        return new Tree(nodes, isDragged, wheel, traits.occasional());
    }

    @Override
    public Tree locked(ImageTemplate proof) {
        return new Tree(nodes, isDragged, wheel, traits.locked(proof));
    }

    @Override
    public Tree when(BooleanSupplier condition) {
        return new Tree(nodes, isDragged, wheel, traits.when(condition));
    }

    /** This tree, its nodes {@code nodes}. */
    public Tree nodes(List<Node> nodes) {
        return new Tree(nodes, isDragged, wheel, traits);
    }

    /** This tree without the node whose picture is {@code id}, and with no unlock line or offset naming it. */
    public Tree without(String id) {
        List<Node> kept = new ArrayList<>();
        for (Node node : nodes) {
            if (node.picture() != null && node.picture().id().equals(id)) continue;
            kept.add(node.after(node.after().stream().filter(p -> !p.id().equals(id)).toList())
                    .beside(node.beside().stream().filter(b -> b.other() == null || !b.other().id().equals(id))
                            .toList()));
        }
        return nodes(kept);
    }

    /** Whether it scrolls at all: dragged or by the wheel. */
    public boolean scrolls() {
        return isDragged || wheel != 0;
    }

    /** The pictures of its nodes, in order. */
    public List<ImageTemplate> members() {
        return nodes.stream().map(Node::picture).toList();
    }

    /** Whether {@code picture} is one of its nodes, by its id. */
    public boolean has(ImageTemplate picture) {
        return node(picture).isPresent();
    }

    /** The node whose picture is {@code picture}, by its id. */
    public Optional<Node> node(ImageTemplate picture) {
        if (picture == null) return Optional.empty();
        return nodes.stream().filter(n -> n.picture() != null && n.picture().id().equals(picture.id())).findFirst();
    }

    /**
     * The fewest steps from any node of {@code from} (ids of nodes in view) to {@code to}, each along one
     * {@link Node#beside} offset read either way; empty when no chain of offsets joins them, or {@code to} is in
     * {@code from}.
     */
    public List<Step> path(Set<String> from, String to) {
        Map<String, List<Step>> edges = new LinkedHashMap<>();
        for (Node node : nodes) {
            if (node.picture() == null) continue;
            for (Beside b : node.beside()) {
                if (b.other() == null) continue;
                edges.computeIfAbsent(b.other().id(), k -> new ArrayList<>())
                        .add(new Step(b.other(), node.picture(), b, false));
                edges.computeIfAbsent(node.picture().id(), k -> new ArrayList<>())
                        .add(new Step(node.picture(), b.other(), b, true));
            }
        }
        Map<String, Step> cameBy = new HashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        List<String> starts = new ArrayList<>(nodes.stream().map(Node::picture)
                .filter(p -> p != null && from.contains(p.id())).map(ImageTemplate::id).toList());
        from.stream().filter(id -> !starts.contains(id)).sorted().forEach(starts::add);
        Set<String> seen = new HashSet<>(starts);
        if (seen.contains(to)) return List.of();
        queue.addAll(starts);
        while (!queue.isEmpty()) {
            String at = queue.removeFirst();
            for (Step step : edges.getOrDefault(at, List.of())) {
                String next = step.to().id();
                if (!seen.add(next)) continue;
                cameBy.put(next, step);
                if (next.equals(to)) {
                    List<Step> path = new ArrayList<>();
                    for (String id = to; cameBy.containsKey(id); id = cameBy.get(id).from().id())
                        path.addFirst(cameBy.get(id));
                    return List.copyOf(path);
                }
                queue.addLast(next);
            }
        }
        return List.of();
    }

    /**
     * The ids of the nodes no chain of offsets joins to its first node, in order: a walk from a node in view cannot
     * bring them into view.
     */
    public List<String> unplaced() {
        List<ImageTemplate> members = members();
        if (members.isEmpty() || members.getFirst() == null) return List.of();
        Set<String> first = Set.of(members.getFirst().id());
        return members.stream().skip(1).filter(p -> p != null && path(first, p.id()).isEmpty())
                .map(ImageTemplate::id).toList();
    }

    @Override
    public String label() {
        return "tree " + (nodes.isEmpty() || nodes.getFirst().picture() == null ? "?"
                : nodes.getFirst().picture().id());
    }
}
