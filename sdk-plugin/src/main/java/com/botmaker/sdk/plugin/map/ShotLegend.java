// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.map.ShotLayers.Layer;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.shape.Rectangle;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * The legend over a screen's shot (spec {@code 2026-12-08-board-legend-design.md}): one tick per layer the shot draws,
 * its swatch in the layer's colour; unticking one hides every box of that layer. The ticks are not saved: the canvas
 * keeps them while the window is open.
 */
final class ShotLegend {

    private ShotLegend() {}

    /**
     * {@code layers}' ticks, each named by {@code label} and swatched in {@code style}, ticked unless {@code hidden};
     * a tick changes {@code hidden} and runs {@code changed}.
     */
    static FlowPane of(List<Layer> layers, Function<Layer, String> label, Function<Layer, String> style,
                       Set<Layer> hidden, Runnable changed) {
        FlowPane legend = new FlowPane(10, 4);
        legend.getStyleClass().add("screen-shot-legend");
        for (Layer layer : layers) {
            Rectangle swatch = new Rectangle(14, 10);
            swatch.getStyleClass().addAll("screen-shot-swatch", style.apply(layer));
            // Drawn as the layer's boxes, but never hovered as one: it is no box to click.
            swatch.setMouseTransparent(true);
            CheckBox tick = new CheckBox(label.apply(layer));
            tick.setGraphic(swatch);
            tick.setSelected(!hidden.contains(layer));
            tick.selectedProperty().addListener((obs, was, on) -> toggle(hidden, layer, on, changed));
            legend.getChildren().add(tick);
        }
        return legend;
    }

    /** {@code layer} shown again when {@code ticked}, else hidden, in {@code hidden}; then {@code changed} runs. */
    static void toggle(Set<Layer> hidden, Layer layer, boolean ticked, Runnable changed) {
        if (ticked) hidden.remove(layer);
        else hidden.add(layer);
        changed.run();
    }

    /** What {@link #under} tags a node with: the layer of the input boxed over it, which shows it while shown. */
    private record Under(Layer input) {}

    /**
     * {@code node}, a marker an input is boxed on at the same place: drawn only while that input's {@code layer} is
     * hidden, so the input's box shows both and the marker is never boxed twice, yet shows with its own layer alone.
     */
    static <N extends Node> N under(N node, Layer layer) {
        node.getProperties().put(Under.class, new Under(layer));
        return node;
    }

    /**
     * Every node under {@code drawn} tagged with a layer: invisible when its layer is {@code hidden}, else visible;
     * one {@link #under} an input's layer is visible only while that layer is hidden too.
     */
    static void apply(Node drawn, Set<Layer> hidden) {
        if (drawn.getProperties().get(Layer.class) instanceof Layer layer) {
            boolean covered = drawn.getProperties().get(Under.class) instanceof Under under
                    && !hidden.contains(under.input());
            drawn.setVisible(!hidden.contains(layer) && !covered);
        }
        // What a scroller shows is its content, a child of its skin only once shown.
        if (drawn instanceof ScrollPane scroll) {
            if (scroll.getContent() != null) apply(scroll.getContent(), hidden);
        } else if (drawn instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) apply(child, hidden);
        }
    }
}
