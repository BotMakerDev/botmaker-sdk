// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The layers a screen's shot draws its boxes on (spec {@code 2026-12-08-board-legend-design.md}): colour says whose a
 * box is, the screen's own or a group's, each group keeping one colour on every screen; custom data (a spot, a
 * readout) and markers are layers of their own. The legend lists them and switches each one.
 */
final class ShotLayers {

    /** How many group colours the sheet has; a later group takes the first again. */
    static final int GROUP_SLOTS = 6;

    private ShotLayers() {}

    /** One layer of a shot's boxes. */
    sealed interface Layer {}

    /** The screen's own inputs. */
    record Own() implements Layer {}

    /** The parts of the group {@code constant}. */
    record OfGroup(String constant) implements Layer {}

    /** Custom data: what changes per player, pressed or read beside a fixed picture. */
    record Custom() implements Layer {}

    /** The pictures that tell the screen. */
    record Markers() implements Layer {}

    /**
     * The layers {@code constant} has, in the legend's order: its own, each of its groups as its setup has them, custom
     * data when it has a spot or a readout, its markers when it has some.
     */
    static List<Layer> of(ScreenGraph graph, String constant) {
        // Through the graph: a tab's markers are its picked looks, found by the way in a host read as a reference.
        return of(graph, constant, !graph.markers(constant).shown().isEmpty());
    }

    /** {@link #of(ScreenGraph, String)}, with markers when the shot draws some ({@code markers}). */
    static List<Layer> of(ScreenGraph graph, String constant, boolean markers) {
        MapScreen screen = graph.screens().get(constant);
        List<Layer> layers = new ArrayList<>(List.of(new Own()));
        if (screen == null) return layers;
        screen.groupConstants().forEach(group -> layers.add(new OfGroup(group)));
        boolean custom = screen.allInputs().values().stream().anyMatch(ShotLayers::isSpot)
                || !screen.readouts().isEmpty()
                || screen.groupParts().values().stream().anyMatch(Readout.class::isInstance);
        if (custom) layers.add(new Custom());
        if (markers) layers.add(new Markers());
        return layers;
    }

    /**
     * Whether {@code input} is a spot: pressed beside a picture, not on one of its own; a grid's cells, also pressed
     * beside their anchor, are buttons laid out, not custom data. A text field is pressed as its button is.
     */
    static boolean isSpot(Input input) {
        return Input.buttonOf(input) instanceof Button button && button.beside() != null && button.grid() == null;
    }

    /**
     * The layer of each of {@code screen}'s group inputs, by its row's field ({@link ScreenCards#groupRows}): its key,
     * {@code NAV_BAR.home}.
     */
    static Map<String, Layer> groupLayers(MapScreen screen) {
        Map<String, Layer> layers = new LinkedHashMap<>();
        for (PartKey key : screen.allInputs().keySet()) {
            if (key instanceof PartKey.OfGroup part) layers.put(part.toString(), new OfGroup(part.constant()));
        }
        return layers;
    }

    /** A readout a shot draws, called {@code label}: its field, or its group's name and its field. */
    record Measured(String label, Readout readout) {}

    /**
     * The readouts {@code constant}'s shot draws as custom data: its own, then its groups', each measured from an
     * area; an element's, read from no area, is not drawn.
     */
    static List<Measured> readouts(ScreenGraph graph, String constant) {
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return List.of();
        List<Measured> all = new ArrayList<>();
        screen.readouts().forEach((field, readout) -> all.add(new Measured(field, readout)));
        screen.groupParts().forEach((key, part) -> {
            if (part instanceof Readout readout) {
                all.add(new Measured(graph.groupShown(key.constant()) + "'s " + key.field(), readout));
            }
        });
        return all.stream().filter(m -> m.readout().area() != null).toList();
    }

    /** What the legend calls {@code layer} on {@code constant}'s shot. */
    static String label(ScreenGraph graph, String constant, Layer layer) {
        return switch (layer) {
            case Own ignored -> graph.shown(constant) + "'s own";
            case OfGroup group -> graph.groupShown(group.constant());
            case Custom ignored -> "Custom data";
            case Markers ignored -> "Markers";
        };
    }

    /** The colour slot of {@code group}: its place among the map's groups, as the bot declares them. */
    static int slot(ScreenGraph graph, String group) {
        int at = List.copyOf(graph.groups().keySet()).indexOf(group);
        return Math.max(0, at) % GROUP_SLOTS;
    }

    /** The style class of {@code layer}'s boxes and of its legend swatch. */
    static String style(ScreenGraph graph, Layer layer) {
        return switch (layer) {
            case Own ignored -> "screen-shot-own";
            case OfGroup group -> "screen-shot-group-" + slot(graph, group.constant());
            case Custom ignored -> "screen-shot-custom";
            case Markers ignored -> "screen-shot-marker";
        };
    }
}
