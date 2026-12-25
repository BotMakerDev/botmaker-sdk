// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Rect;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;

/**
 * What a frame shows around the place of a press, the part its text is judged in ({@link Guards#near}): kept once the
 * text was read, it tells without reading again whether that text may have changed.
 */
public record Beside(BufferedImage picture) {

    /**
     * The side of the squares compared one by one, about a line of text high: a price is a small part of what is beside
     * a large button, and would be lost in a share of the whole. Taken around the part read too, since a text that
     * only touches it is judged.
     */
    private static final int CELL = 16;
    /** A channel moving less than this is the same pixel: capture noise, compression. */
    private static final int SAME = 24;
    /** How many pixels of a square must move for it to differ: fewer than one letter's. */
    private static final int MOVED = 12;

    /** What {@code frame} shows around {@code places}; empty with none. */
    static Optional<Beside> of(BufferedImage frame, List<Rect> places) {
        Rectangle around = places.stream().map(Guards::grown)
                .map(box -> new Rectangle(box.x(), box.y(), box.width(), box.height()))
                .reduce(Rectangle::union).orElse(null);
        if (frame == null || around == null) return Optional.empty();
        around.grow(CELL, CELL);
        Rectangle on = around.intersection(new Rectangle(frame.getWidth(), frame.getHeight()));
        if (on.isEmpty()) return Optional.empty();
        // A copy: a part of the frame would keep the whole frame.
        BufferedImage picture = new BufferedImage(on.width, on.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.drawImage(frame, -on.x, -on.y, null);
        g.dispose();
        return Optional.of(new Beside(picture));
    }

    /** Whether {@code now} shows something else: another size always does. */
    boolean differs(Beside now) {
        int width = picture.getWidth();
        int height = picture.getHeight();
        if (now.picture.getWidth() != width || now.picture.getHeight() != height) return true;
        int[] before = picture.getRGB(0, 0, width, height, null, 0, width);
        int[] after = now.picture.getRGB(0, 0, width, height, null, 0, width);
        for (int y = 0; y < height; y += CELL) {
            for (int x = 0; x < width; x += CELL) {
                // The last square of a row or a column is a whole one too.
                if (moved(before, after, width, height, Math.clamp(width - CELL, 0, x),
                        Math.clamp(height - CELL, 0, y)) >= MOVED) return true;
            }
        }
        return false;
    }

    /** How many pixels moved in the square at ({@code left}, {@code top}). */
    private static int moved(int[] before, int[] after, int width, int height, int left, int top) {
        int moved = 0;
        for (int y = top; y < Math.min(height, top + CELL); y++) {
            for (int x = left; x < Math.min(width, left + CELL); x++) {
                if (!same(before[y * width + x], after[y * width + x])) moved++;
            }
        }
        return moved;
    }

    private static boolean same(int a, int b) {
        return Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) < SAME
                && Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) < SAME
                && Math.abs((a & 0xFF) - (b & 0xFF)) < SAME;
    }
}
