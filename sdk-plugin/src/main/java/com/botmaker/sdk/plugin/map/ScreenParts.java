// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import javafx.scene.Node;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The parts a screen is made of, as the map can tell them: the bars it shares with other screens, its areas that
 * scroll, and the rest. Every view of a screen frames and groups its buttons by these.
 */
final class ScreenParts {

    /** What a part is, its colour. */
    enum Kind { SHARED, SCROLLS, ONLY_HERE }

    /** A part's frame on the picture; {@code guessed} when it is drawn around the buttons, the real edge unknown. */
    record Frame(Rect box, boolean guessed) {}

    /**
     * One part of a screen.
     *
     * @param name      how it reads: a shared bar's name, a scrolling area's field in words
     * @param buttons   its buttons, in the order the map declares them; each button of a screen is in one part only
     * @param frame     where it is on the picture; empty for the rest, and for a part with fewer than two buttons there
     * @param open      the open tab of a shared bar; empty when the map does not say it
     * @param elsewhere how many of the buttons it holds are not on this picture
     * @param area      the scrolling area itself, which has settings of its own; empty for any other part
     */
    record Part(Kind kind, String name, List<PartKey> buttons, Optional<Frame> frame, Optional<PartKey> open,
                int elsewhere, Optional<PartKey> area) {}

    /** What the rest is called. */
    static final String ONLY_HERE = "This screen only";

    private ScreenParts() {}

    /**
     * {@code constant}'s parts from the top of the picture down, those with nothing on it last. {@code boxes} says
     * where each input is on the picture, a scrolling area's own box included; an input not on it has none.
     */
    static List<Part> of(ScreenGraph graph, String constant, Map<PartKey, Rect> boxes) {
        return of(graph, constant, boxes, Set.of());
    }

    /** {@link #of(ScreenGraph, String, Map)} without {@code others}, the inputs only another look of it shows. */
    static List<Part> of(ScreenGraph graph, String constant, Map<PartKey, Rect> boxes, Set<PartKey> others) {
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return List.of();
        Map<PartKey, Input> inputs = screen.allInputs();
        inputs.keySet().removeAll(others);
        List<Part> parts = new ArrayList<>();
        Set<PartKey> placed = new HashSet<>();
        for (String group : screen.groupConstants()) {
            List<PartKey> buttons = inputs.keySet().stream()
                    .filter(key -> key.group().filter(group::equals).isPresent())
                    .filter(key -> !(inputs.get(key) instanceof Scrolling)).toList();
            placed.addAll(buttons);
            parts.add(new Part(Kind.SHARED, graph.groupShown(group), buttons, around(buttons, boxes),
                    buttons.stream().filter(key -> graph.selects(constant, key)).findFirst(),
                    elsewhere(buttons, boxes), Optional.empty()));
        }
        inputs.forEach((key, input) -> {
            if (!(input instanceof Scrolling area)) return;
            // Its frame and its count are of all it holds; its list leaves out a shared bar's, which are under the bar.
            List<PartKey> held = inputs.entrySet().stream().filter(e -> holds(area, e.getValue()))
                    .map(Map.Entry::getKey).toList();
            List<PartKey> buttons = held.stream().filter(placed::add).toList();
            parts.add(new Part(Kind.SCROLLS, plain(key.field()), buttons, frame(area, boxes.get(key), held, boxes),
                    Optional.empty(), elsewhere(held, boxes), Optional.of(key)));
        });
        List<PartKey> rest = inputs.keySet().stream()
                .filter(key -> !placed.contains(key) && !(inputs.get(key) instanceof Scrolling)).toList();
        if (!rest.isEmpty() || parts.isEmpty()) {
            parts.add(new Part(Kind.ONLY_HERE, ONLY_HERE, rest, Optional.empty(), Optional.empty(),
                    elsewhere(rest, boxes), Optional.empty()));
        }
        parts.sort(Comparator.comparingInt(part -> top(part, boxes)));
        return List.copyOf(parts);
    }

    /** {@code beerBuy} and {@code BEER_BUY} as a person writes them, {@code Beer buy}. */
    static String plain(String name) {
        String words = name.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ").replace('_', ' ').strip().toLowerCase(Locale.ROOT);
        return words.isEmpty() ? name : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** The part of {@code parts} that {@code key} is listed in. */
    static Optional<Part> holding(List<Part> parts, PartKey key) {
        return parts.stream().filter(part -> part.buttons().contains(key) || part.area().filter(key::equals).isPresent())
                .findFirst();
    }

    /** The style class that gives what is drawn of a {@code kind} its colour. */
    static String style(Kind kind) {
        return "screen-part-" + kind.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** {@code node} drawn of {@code part} (null: of none): what pointing at the part lights. */
    static <N extends Node> N onPart(N node, Part part) {
        if (part != null) node.getProperties().put(Part.class, part);
        return node;
    }

    /** The part {@code node}, or what it is drawn in, is of. */
    static Optional<Part> partAt(Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at.getProperties().get(Part.class) instanceof Part part) return Optional.of(part);
        }
        return Optional.empty();
    }

    private static boolean holds(Scrolling area, Input input) {
        if (input instanceof Scrolling) return false;
        ImageTemplate picture = MapScreen.pictureOf(input);
        return area.placeOf(MapScreen.elementOf(input), picture).isPresent() || picture != null && area.has(picture);
    }

    /** {@code area}'s own box once it was surveyed; before, its box is the whole picture and says nothing. */
    private static Optional<Frame> frame(Scrolling area, Rect own, List<PartKey> held, Map<PartKey, Rect> boxes) {
        return own != null && (area.isMapped() || area.isViewed()) ? Optional.of(new Frame(own, false))
                : around(held, boxes);
    }

    /** The frame around those of {@code buttons} on the picture; one alone needs none beside its own box. */
    private static Optional<Frame> around(Collection<PartKey> buttons, Map<PartKey, Rect> boxes) {
        List<Rect> on = buttons.stream().map(boxes::get).filter(Objects::nonNull).toList();
        if (on.size() < 2) return Optional.empty();
        return on.stream().reduce(ScreenCards::union).map(box -> new Frame(box, true));
    }

    private static int elsewhere(Collection<PartKey> buttons, Map<PartKey, Rect> boxes) {
        return (int) buttons.stream().filter(key -> !boxes.containsKey(key)).count();
    }

    private static int top(Part part, Map<PartKey, Rect> boxes) {
        return part.frame().map(frame -> frame.box().y()).orElseGet(() -> part.buttons().stream().map(boxes::get)
                .filter(Objects::nonNull).mapToInt(Rect::y).min().orElse(Integer.MAX_VALUE));
    }
}
