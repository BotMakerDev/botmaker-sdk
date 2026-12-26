// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.capture;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The part of a source a region reads, at its edges. */
class RegionSourceTest {

    private static final CaptureSource PARENT = new CaptureSource() {
        @Override
        public BufferedImage capture() {
            return new BufferedImage(100, 80, BufferedImage.TYPE_INT_RGB);
        }

        @Override
        public Point origin() {
            return new Point(1000, 500);
        }
    };

    /** A region that starts before its source is cut there: it reads no pixel past the edge it was asked to end at. */
    @Test
    void aRegionStartingBeforeItsSourceEndsWhereItWasAskedTo() {
        CaptureSource region = new RegionSource(PARENT, new Rect(-10, -20, 40, 50));

        BufferedImage frame = region.capture();

        assertEquals(30, frame.getWidth());
        assertEquals(30, frame.getHeight());
        assertEquals(new Point(1000, 500), region.origin());
        assertEquals(new Rect(0, 0, 30, 30), region.subRegion());
    }

    @Test
    void aRegionPastTheFarEdgeIsCutThereAndOneOutsideIsNone() {
        BufferedImage frame = new RegionSource(PARENT, new Rect(90, 70, 40, 50)).capture();
        assertEquals(10, frame.getWidth());
        assertEquals(10, frame.getHeight());
        assertNull(new RegionSource(PARENT, new Rect(-40, 0, 40, 50)).capture());
        assertNull(new RegionSource(PARENT, new Rect(100, 0, 40, 50)).capture());
    }
}
