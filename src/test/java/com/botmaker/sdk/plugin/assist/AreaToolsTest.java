// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What survey_area writes of what it surveyed (2026-11-28). */
class AreaToolsTest {

    private static final BufferedImage FRAME = new BufferedImage(1000, 2000, BufferedImage.TYPE_INT_RGB);
    private static final ImageTemplate TITLE = new ImageTemplate("images/settings_title.png");

    @Test
    void theBoxIsMeasuredFromTheMarkerWhenItShowsOutsideIt() {
        Rect box = new Rect(0, 300, 1000, 1700);
        Area anchored = AreaTools.boxOf(box, TITLE, new Rect(100, 100, 200, 100), FRAME);
        assertEquals(TITLE, anchored.anchor());
        assertEquals(box, anchored.place(new Rect(100, 100, 200, 100)), "placed back where it was measured");
        Area ofFrame = AreaTools.boxOf(box, TITLE, new Rect(100, 400, 200, 100), FRAME);
        assertTrue(ofFrame.isOfFrame(), "a marker inside the box anchors nothing");
        assertEquals(Area.ofFrame(0, 0.15, 1, 0.85), ofFrame);
        assertEquals(Area.ofFrame(0, 0.15, 1, 0.85), AreaTools.boxOf(box, null, null, FRAME));
    }

    @Test
    void theContentSizeIsInBoxesNeverUnderOne() {
        assertEquals(3.1, AreaTools.boxes(1054, 340));
        assertEquals(1.0, AreaTools.boxes(300, 340));
    }

    @Test
    void anAreaIsScrolledAsItsAxesSay() {
        assertEquals(-5, AreaTools.scrollFor(Axes.VERTICAL, -5, FRAME).notches());
        assertEquals(Order.WEST, AreaTools.scrollFor(Axes.HORIZONTAL, null, FRAME).drag());
        assertEquals(333, AreaTools.scrollFor(Axes.BOTH, null, FRAME).px());
    }
}
