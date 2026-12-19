// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ❄ Freeze reads the game once, the frame it got kept: no live loop behind it any more. */
class LiveBoardTest {

    @Test
    void freezeGrabsOneFrame() {
        BufferedImage frame = new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB);
        AtomicInteger looks = new AtomicInteger();
        Optional<BufferedImage> got = LiveBoard.grabOne(() -> {
            looks.incrementAndGet();
            return Optional.of(frame);
        });
        assertEquals(1, looks.get());
        assertSame(frame, got.orElseThrow());
    }

    @Test
    void aFailedReadFreezesNothing() {
        assertTrue(LiveBoard.grabOne(() -> {
            throw new IllegalStateException("no device");
        }).isEmpty());
        assertTrue(LiveBoard.grabOne(Optional::empty).isEmpty());
    }
}
