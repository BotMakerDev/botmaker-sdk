// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.map.ShotLayers.Custom;
import com.botmaker.sdk.plugin.map.ShotLayers.Layer;
import com.botmaker.sdk.plugin.map.ShotLayers.OfGroup;
import com.botmaker.sdk.plugin.map.ShotLayers.Own;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The legend over a shot: which layers it hides, and what a tick does. Nodes only, no toolkit. */
class ShotLegendTest {

    @Test
    void anUntickedLayerIsHidden() {
        Pane pane = new Pane(ScreenCanvas.onLayer(new Rectangle(), new Own()),
                ScreenCanvas.onLayer(new Rectangle(), new OfGroup("NAV_BAR")),
                new Pane(ScreenCanvas.onLayer(new Rectangle(), new Custom())));
        ShotLegend.apply(pane, Set.of(new OfGroup("NAV_BAR")));
        assertEquals(List.of(true, false, true), visible(pane));
        ShotLegend.apply(pane, Set.of(new Custom()));
        assertEquals(List.of(true, true, false), visible(pane), "a layer inside a pane is found too");
        ShotLegend.apply(pane, Set.of());
        assertEquals(List.of(true, true, true), visible(pane));
    }

    @Test
    void aTickTogglesItsLayer() {
        Set<Layer> hidden = new HashSet<>();
        AtomicInteger changed = new AtomicInteger();
        ShotLegend.toggle(hidden, new OfGroup("NAV_BAR"), false, changed::incrementAndGet);
        assertEquals(Set.of(new OfGroup("NAV_BAR")), hidden);
        assertEquals(1, changed.get());
        ShotLegend.toggle(hidden, new OfGroup("NAV_BAR"), true, changed::incrementAndGet);
        assertEquals(Set.of(), hidden);
        assertEquals(2, changed.get());
    }

    private static List<Boolean> visible(Pane pane) {
        Node nested = ((Pane) pane.getChildren().get(2)).getChildren().getFirst();
        return List.of(pane.getChildren().get(0).isVisible(), pane.getChildren().get(1).isVisible(),
                nested.isVisible());
    }
}
