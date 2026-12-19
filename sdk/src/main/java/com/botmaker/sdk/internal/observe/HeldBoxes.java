// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.observe;

import com.botmaker.sdk.api.geometry.Rect;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The boxes a run told its watchers, each with the pixels it was told on, so the run can say which no longer show
 * what they boxed. A screen is told only once the walk knows it, which may be seconds after the game left the one
 * before (a Google sign-in, 2026-12-16: 12 s): its boxes would hang over the next screen until then.
 *
 * <p>A box is gone when what is under it no longer has the same shape. Only the shape counts, so a page dimmed behind
 * a dialog or greyed while it loads keeps its boxes. Thread-safe.
 */
public final class HeldBoxes {

    /** The most boxes kept, the oldest dropped first. */
    static final int MAX_BOXES = 64;
    /** The most samples taken along a box's side: enough to tell words apart, few enough for every look. */
    private static final int SAMPLES = 48;
    /** How alike the pixels must stay, from -1 to 1: the same words dimmed keep over 0.9, other content is near 0. */
    private static final double ALIKE = 0.6;
    /** The spread of grey levels under which pixels are one flat colour, with no shape to compare. */
    private static final double FLAT = 3;

    /** A box's grey levels, sampled on a grid, less their mean; {@code spread} is their standard deviation. */
    private record Shape(double[] levels, double spread) {

        static Shape of(BufferedImage frame, Rect box) {
            int across = Math.min(SAMPLES, box.width());
            int down = Math.min(SAMPLES, box.height());
            double[] levels = new double[across * down];
            double sum = 0;
            for (int row = 0; row < down; row++) {
                for (int column = 0; column < across; column++) {
                    int rgb = frame.getRGB(box.x() + column * box.width() / across,
                            box.y() + row * box.height() / down);
                    double grey = 0.299 * (rgb >> 16 & 0xff) + 0.587 * (rgb >> 8 & 0xff) + 0.114 * (rgb & 0xff);
                    levels[row * across + column] = grey;
                    sum += grey;
                }
            }
            double mean = sum / levels.length;
            double squares = 0;
            for (int i = 0; i < levels.length; i++) {
                levels[i] -= mean;
                squares += levels[i] * levels[i];
            }
            return new Shape(levels, Math.sqrt(squares / levels.length));
        }

        boolean isLike(Shape other) {
            boolean flat = spread < FLAT;
            if (flat || other.spread < FLAT) return flat && other.spread < FLAT;
            double product = 0;
            for (int i = 0; i < levels.length; i++) product += levels[i] * other.levels[i];
            return product / (levels.length * spread * other.spread) >= ALIKE;
        }
    }

    private final Map<Rect, Shape> held = new LinkedHashMap<>();

    /** Keeps {@code box}, in {@code frame}'s pixels, as it looks on it; one that leaves the frame is not kept. */
    public synchronized void hold(BufferedImage frame, Rect box) {
        if (!isOn(frame, box)) return;
        held.remove(box);
        held.put(box, Shape.of(frame, box));
        if (held.size() > MAX_BOXES) held.remove(held.keySet().iterator().next());
    }

    /** The boxes that no longer show on {@code frame} what they did, each answered once and forgotten. */
    public synchronized List<Rect> goneOn(BufferedImage frame) {
        List<Rect> gone = new ArrayList<>();
        for (Iterator<Map.Entry<Rect, Shape>> each = held.entrySet().iterator(); each.hasNext(); ) {
            Map.Entry<Rect, Shape> box = each.next();
            if (isOn(frame, box.getKey()) && box.getValue().isLike(Shape.of(frame, box.getKey()))) continue;
            gone.add(box.getKey());
            each.remove();
        }
        return gone;
    }

    private static boolean isOn(BufferedImage frame, Rect box) {
        return box.width() > 0 && box.height() > 0 && box.x() >= 0 && box.y() >= 0
                && box.x() + box.width() <= frame.getWidth() && box.y() + box.height() <= frame.getHeight();
    }
}
