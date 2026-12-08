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

    /** Every node under {@code drawn} tagged with a layer: invisible when its layer is {@code hidden}, else visible. */
    static void apply(Node drawn, Set<Layer> hidden) {
        if (drawn.getProperties().get(Layer.class) instanceof Layer layer) drawn.setVisible(!hidden.contains(layer));
        // A strip's members are its content, a child of its skin only once shown.
        if (drawn instanceof ScrollPane scroll) {
            if (scroll.getContent() != null) apply(scroll.getContent(), hidden);
        } else if (drawn instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) apply(child, hidden);
        }
    }
}
