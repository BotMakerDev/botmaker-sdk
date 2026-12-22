// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.internal.vision.FrameChange;

import java.awt.image.BufferedImage;
import java.util.function.Supplier;

/**
 * Whether a device's video stream still shows its screen. A stream sends nothing while the screen holds still, so one
 * that stalled looks the same as a still screen: a sign-in read the password page for over 8 seconds after the device
 * had left it, and stopped rather than type the password again (2026-12-22). Once no new picture came for
 * {@link #QUIET_MS}, a {@code screencap} says which it is, asked at most once per {@link #QUIET_MS}.
 *
 * <p>Not thread-safe: its caller holds the stream's lock.
 */
final class StreamCheck {

    /** How long a stream sends nothing before it is checked, and the least time between two checks. */
    static final long QUIET_MS = 1_000;

    private BufferedImage newest;
    /** When {@link #newest} was first seen or last compared with the screen. */
    private long checkedAt;
    private boolean behind;

    /**
     * The device's screen at {@code now}: the stream's newest picture, or the {@code screencap} that showed something
     * else; null while the stream has no picture.
     */
    BufferedImage picture(Supplier<BufferedImage> stream, Supplier<BufferedImage> screencap, long now) {
        BufferedImage streamed = stream.get();
        if (streamed == null) return null;
        if (streamed != newest) {
            newest = streamed;
            checkedAt = now;
            return streamed;
        }
        if (now - checkedAt < QUIET_MS) return streamed;
        BufferedImage screen = screencap.get();
        checkedAt = now;
        if (!FrameChange.changed(streamed, screen)) return streamed;
        // the screen may have changed while it was read: a stream that has a newer picture is not behind
        behind = stream.get() == streamed;
        return screen;
    }

    /** Whether a check found the stream behind the screen: it is to be closed and started again. */
    boolean behind() {
        return behind;
    }
}
