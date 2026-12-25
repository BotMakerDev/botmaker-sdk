// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * Where an emulator's app starts below its status bar, and a frame moved up to start there (2026-12-05, the user's
 * call). The same page is drawn 63 px lower on an Android Studio emulator than on Waydroid, which draws no status bar,
 * so a picture cut on one was looked for outside its place on the other. A frame starting at the app's top keeps every
 * place, cut or found, the same on both; the rows freed at the bottom are black, and input is moved back down.
 *
 * <p>The height is asked of the device at most every {@link #FRESH} ms, as a game going full screen hides the bar.
 */
final class ContentTop {

    /** How long a height read stays good, ms: {@code dumpsys window} costs a tenth of a second or more. */
    static final long FRESH = 1500;

    private final LongSupplier clock;
    private volatile int top;
    private volatile long readAt = Long.MIN_VALUE;

    ContentTop() {
        this(System::currentTimeMillis);
    }

    ContentTop(LongSupplier clock) {
        this.clock = clock;
    }

    /** The height, read again through {@code read} when the last read is older than {@link #FRESH}. */
    int of(IntSupplier read) {
        long now = clock.getAsLong();
        if (readAt == Long.MIN_VALUE || now - readAt >= FRESH) {
            top = Math.max(0, read.getAsInt());
            readAt = now;
        }
        return top;
    }

    /** The height of the last frame handed out: what its points are moved back by. */
    int last() {
        return top;
    }

    /** {@link #last()}, read through {@code read} when no frame was handed out yet. */
    int lastOr(IntSupplier read) {
        return readAt == Long.MIN_VALUE ? of(read) : top;
    }

    /** {@code frame} moved up {@code top} rows, the same size, black below; itself when there is nothing to move. */
    static BufferedImage raised(BufferedImage frame, int top) {
        if (frame == null || top <= 0 || top >= frame.getHeight()) return frame;
        int type = frame.getType() == BufferedImage.TYPE_CUSTOM ? BufferedImage.TYPE_INT_RGB : frame.getType();
        BufferedImage moved = new BufferedImage(frame.getWidth(), frame.getHeight(), type);
        Graphics2D g = moved.createGraphics();
        try {
            g.drawImage(frame, 0, -top, null);
        } finally {
            g.dispose();
        }
        return moved;
    }
}
