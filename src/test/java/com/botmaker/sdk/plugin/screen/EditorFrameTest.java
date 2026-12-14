// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.screen;

import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditorFrameTest {

    /** HDMI 1920×1080 at (0, 215) and eDP 2592×1458 at (1921, 0), in device pixels: the desktop of 2026-12-14. */
    private static final List<Rectangle> MONITORS =
            List.of(new Rectangle(0, 215, 1920, 1080), new Rectangle(1921, 0, 2592, 1458));

    @Test
    void aFrameOnOneMonitorIsCoveredWhereItIs() {
        assertTrue(EditorFrame.withinOneMonitor(new Rectangle(1921, 0, 2592, 1458), MONITORS), "a whole monitor");
        assertTrue(EditorFrame.withinOneMonitor(new Rectangle(100, 300, 800, 600), MONITORS), "a window on HDMI");
    }

    @Test
    void aFrameAcrossMonitorsIsNot() {
        // The whole desktop: one stage cannot span two outputs on Wayland, which placed it at eDP's left edge.
        assertFalse(EditorFrame.withinOneMonitor(new Rectangle(0, 0, 4513, 1458), MONITORS));
        assertFalse(EditorFrame.withinOneMonitor(new Rectangle(1800, 300, 400, 300), MONITORS), "a window astride");
    }
}
