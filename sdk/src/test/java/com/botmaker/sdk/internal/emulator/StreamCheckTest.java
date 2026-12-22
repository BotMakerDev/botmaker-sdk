// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** When a run stops believing its video stream. */
class StreamCheckTest {

    private static final Supplier<BufferedImage> NOT_ASKED = () -> {
        throw new AssertionError("no screencap is taken here");
    };

    private final StreamCheck check = new StreamCheck();
    private final BufferedImage password = page(Color.WHITE);
    private final BufferedImage twoStep = page(Color.BLUE);

    @Test
    void aStreamThatStalledGivesTheScreenAndIsBehind() {
        assertSame(password, check.picture(() -> password, NOT_ASKED, 0));
        assertSame(password, check.picture(() -> password, NOT_ASKED, StreamCheck.QUIET_MS - 1));
        assertSame(twoStep, check.picture(() -> password, () -> twoStep, StreamCheck.QUIET_MS));
        assertTrue(check.behind());
    }

    @Test
    void aStillScreenIsAskedOncePerQuietTimeAndKeepsItsStream() {
        check.picture(() -> password, NOT_ASKED, 0);
        assertSame(password, check.picture(() -> password, () -> page(Color.WHITE), StreamCheck.QUIET_MS));
        assertSame(password, check.picture(() -> password, NOT_ASKED, 2 * StreamCheck.QUIET_MS - 1));
        assertFalse(check.behind());
    }

    @Test
    void aStreamThatSendsPicturesIsBelieved() {
        check.picture(() -> password, NOT_ASKED, 0);
        assertSame(twoStep, check.picture(() -> twoStep, NOT_ASKED, 10 * StreamCheck.QUIET_MS));
        assertFalse(check.behind());
    }

    @Test
    void aScreenThatChangedWhileItWasReadIsNotAStall() {
        check.picture(() -> password, NOT_ASKED, 0);
        BufferedImage[] stream = {password};
        assertSame(twoStep, check.picture(() -> stream[0], () -> {
            stream[0] = page(Color.BLUE);
            return twoStep;
        }, StreamCheck.QUIET_MS));
        assertFalse(check.behind());
    }

    @Test
    void aMissingPictureOrScreencapIsNoStall() {
        assertNull(check.picture(() -> null, NOT_ASKED, 0));
        check.picture(() -> password, NOT_ASKED, 0);
        assertSame(password, check.picture(() -> password, () -> null, StreamCheck.QUIET_MS));
        assertFalse(check.behind());
    }

    private static BufferedImage page(Color color) {
        BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 40, 40);
        g.dispose();
        return image;
    }
}
