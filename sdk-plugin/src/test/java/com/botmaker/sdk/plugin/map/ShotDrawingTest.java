// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.map.ScreenCanvas.Box;
import javafx.scene.Node;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How a shot draws its markers, and the pictures it looks for: nodes only, no toolkit. */
class ShotDrawingTest {

    @Test
    void aMarkerIsADoubleLine() {
        List<Node> drawn = ScreenCanvas.markerOn(new Box(10, 10, 40, 20));
        assertEquals(2, drawn.size());
        Rectangle inner = assertInstanceOf(Rectangle.class, drawn.get(1));
        assertEquals(List.of(13.0, 13.0, 34.0, 14.0),
                List.of(inner.getX(), inner.getY(), inner.getWidth(), inner.getHeight()));
        drawn.forEach(node -> {
            assertTrue(node.getStyleClass().contains("screen-shot-marker"));
            assertTrue(node.isMouseTransparent(), "never clicked");
        });
    }

    @Test
    void aScreensGroupsPicturesAreLookedForToo() {
        List<String> ids = GroupMaps.map(3).shownPictures("HOME");
        assertTrue(ids.containsAll(List.of("gate", "nav_home", "top_power_icon")), ids.toString());
        assertTrue(!GroupMaps.map(3).pictures("HOME").contains("nav_home"), "pictures stays its own");
    }
}
