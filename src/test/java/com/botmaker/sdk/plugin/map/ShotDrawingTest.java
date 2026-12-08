// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.plugin.map.ScreenCanvas.Box;
import com.botmaker.sdk.plugin.map.ShotLayers.Custom;
import com.botmaker.sdk.plugin.map.ShotLayers.Markers;
import com.botmaker.sdk.plugin.map.ShotLayers.OfGroup;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How a shot draws custom data, its anchor and markers: nodes only, no toolkit. */
class ShotDrawingTest {

    @Test
    void customDataIsDashedAndTiedToItsAnchor() {
        List<Node> drawn = ScreenCanvas.customOn(new Box(10, 10, 20, 20), new Box(50, 10, 30, 20));
        assertEquals(2, drawn.size());
        assertTrue(drawn.getFirst().getStyleClass().contains("screen-shot-custom"));
        Line line = assertInstanceOf(Line.class, drawn.get(1));
        assertEquals(List.of(65.0, 20.0, 20.0, 20.0),
                List.of(line.getStartX(), line.getStartY(), line.getEndX(), line.getEndY()));
        assertTrue(line.getStyleClass().contains("screen-shot-anchor-line"));
        assertTrue(line.isMouseTransparent(), "only the box takes the hover");
        drawn.forEach(node -> assertEquals(new Custom(), node.getProperties().get(ShotLayers.Layer.class)));
    }

    @Test
    void anAnchorCarriesTheAnchorMark() {
        Text mark = assertInstanceOf(Text.class, ScreenCanvas.anchorMark(new Box(10, 10, 20, 20)));
        assertEquals("⚓", mark.getText());
        assertEquals(20, mark.getX(), "in the anchor's right corner, inside it");
        assertTrue(mark.getY() >= 10, "never above the anchor, off a shot whose edge it is on");
        assertTrue(mark.getStyleClass().contains("screen-shot-anchor"));
    }

    @Test
    void aReadoutIsPlacedFromItsAnchorsBox() {
        Area beside = Area.of(picture("top_power_icon"), 1.2, 0, 3, 1);
        assertEquals(new Box(124, 50, 60, 20), ScreenCanvas.placeOn(beside, new Box(100, 50, 20, 20)));
    }

    @Test
    void aMarkerIsADoubleLine() {
        List<Node> drawn = ScreenCanvas.markerOn(new Box(10, 10, 40, 20));
        assertEquals(2, drawn.size());
        Rectangle inner = assertInstanceOf(Rectangle.class, drawn.get(1));
        assertEquals(List.of(13.0, 13.0, 34.0, 14.0),
                List.of(inner.getX(), inner.getY(), inner.getWidth(), inner.getHeight()));
        drawn.forEach(node -> {
            assertTrue(node.getStyleClass().contains("screen-shot-marker"));
            assertEquals(new Markers(), node.getProperties().get(ShotLayers.Layer.class));
        });
    }

    @Test
    void aSpotIsACircle() {
        List<Node> drawn = ScreenCanvas.spotOn(new Box(10, 10, 20, 20), new Box(50, 10, 2, 2));
        Circle spot = assertInstanceOf(Circle.class, drawn.getFirst());
        assertEquals(List.of(51.0, 11.0), List.of(spot.getCenterX(), spot.getCenterY()), "at its press point");
        assertTrue(spot.getRadius() >= 4, "at least 8 px across, however small its place");
        assertTrue(spot.getStyleClass().contains("screen-shot-custom"));
        Line line = assertInstanceOf(Line.class, drawn.get(1));
        assertEquals(List.of(51.0, 11.0, 20.0, 20.0),
                List.of(line.getStartX(), line.getStartY(), line.getEndX(), line.getEndY()));
        drawn.forEach(node -> assertEquals(new Custom(), node.getProperties().get(ShotLayers.Layer.class)));
    }

    @Test
    void aMarkerUnderAnInputIsNotBoxedTwice() {
        Node marker = ShotLegend.under(ScreenCanvas.markerOn(new Box(10, 10, 40, 20)).getFirst(),
                new OfGroup("NAV_BAR"));
        Pane shot = new Pane(marker);
        ShotLegend.apply(shot, Set.of());
        assertFalse(marker.isVisible(), "the nav bar's box shows it");
        ShotLegend.apply(shot, Set.of(new OfGroup("NAV_BAR")));
        assertTrue(marker.isVisible(), "the nav bar unticked, the marker shows alone");
        ShotLegend.apply(shot, Set.of(new OfGroup("NAV_BAR"), new Markers()));
        assertFalse(marker.isVisible(), "with its own layer");
    }

    @Test
    void theBoardFindsItsGroupsPicturesToo() {
        List<String> ids = ShotLayersTest.map(3).shownPictures("HOME");
        assertTrue(ids.containsAll(List.of("gate", "nav_home", "top_power_icon")), ids.toString());
        assertTrue(!ShotLayersTest.map(3).pictures("HOME").contains("nav_home"), "pictures stays its own");
    }
}
