// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.text;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertFalse;

/** {@link Text#waitForGone} on a screen that cannot be read: no frame reaches the OCR, so none of this needs it. */
class TextWaitTest {

    private static final Duration SHORT = Duration.ofMillis(250);

    @Test
    void noFrameIsNotATextGone() {
        assertFalse(Text.waitForGone("Loading", source(() -> null), SHORT));
        assertFalse(Text.lastMatchFound());
    }

    @Test
    void aCaptureThatFailsIsNotATextGone() {
        assertFalse(Text.waitForGone("Loading", source(() -> {
            throw new IllegalStateException("the device went away");
        }), SHORT));
    }

    private static CaptureSource source(Supplier<BufferedImage> frames) {
        return new CaptureSource() {
            @Override
            public BufferedImage capture() {
                return frames.get();
            }

            @Override
            public Point origin() {
                return new Point(0, 0);
            }
        };
    }
}
