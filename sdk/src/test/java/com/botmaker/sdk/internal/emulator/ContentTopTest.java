// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** A frame starts at the app's top, below the status bar, so a place cut on Waydroid holds on an AVD (2026-12-05). */
class ContentTopTest {

    @Test
    void aFrameMovesUpByTheBarKeepingItsSize() {
        BufferedImage frame = new BufferedImage(4, 10, BufferedImage.TYPE_INT_RGB);
        frame.setRGB(1, 3, 0xFF0000);

        BufferedImage moved = ContentTop.raised(frame, 3);

        assertEquals(4, moved.getWidth());
        assertEquals(10, moved.getHeight());
        assertEquals(0xFF0000, moved.getRGB(1, 0) & 0xFFFFFF, "row 3 is the app's first row");
        assertEquals(0, moved.getRGB(1, 9) & 0xFFFFFF, "the freed rows are black");
        assertSame(frame, ContentTop.raised(frame, 0), "no bar, the frame as it is");
    }

    @Test
    void theHeightIsAskedAgainOnlyOnceStale() {
        AtomicLong now = new AtomicLong(1000);
        AtomicInteger asked = new AtomicInteger();
        ContentTop top = new ContentTop(now::get);

        assertEquals(63, top.of(() -> { asked.incrementAndGet(); return 63; }));
        now.addAndGet(ContentTop.FRESH - 1);
        assertEquals(63, top.of(() -> { asked.incrementAndGet(); return 0; }));
        assertEquals(1, asked.get());
        now.addAndGet(1);
        assertEquals(0, top.of(() -> { asked.incrementAndGet(); return 0; }), "a game went full screen");
        assertEquals(0, top.last());
    }

    @Test
    void aPointGivenBeforeAnyFrameAsksForTheHeight() {
        AtomicLong now = new AtomicLong(1000);
        ContentTop top = new ContentTop(now::get);

        assertEquals(63, top.lastOr(() -> 63));
        now.addAndGet(ContentTop.FRESH * 2);
        assertEquals(63, top.lastOr(() -> 0), "the height of the last frame, however old");
    }
}
