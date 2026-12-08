// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.shared.opencv.OpenCvNative;
import com.botmaker.shared.opencv.OpencvManager;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.imgproc.Imgproc;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * How far a view moved between two frames, read off their pixels by phase correlation: what a node out of view on
 * both sides of a scroll is placed by, where no node shows on both.
 */
final class FrameShift {

    /** How sure the correlation must be: a frame of noise or of one flat colour answers below it. */
    static final double LEAST_RESPONSE = 0.2;

    /** Two pixels this close in each channel are the same: compression and dithering move a pixel a little. */
    private static final int SAME = 6;

    static {
        OpenCvNative.ensureLoaded();
    }

    private FrameShift() {
    }

    /**
     * How far the content of {@code before} moved to show as {@code after}, in pixels: right and down are positive.
     * Empty when the frames differ in size or the correlation is not sure of it.
     */
    static Optional<Point> of(BufferedImage before, BufferedImage after) {
        if (before.getWidth() != after.getWidth() || before.getHeight() != after.getHeight()) return Optional.empty();
        Mat a = null;
        Mat b = null;
        Mat window = new Mat();
        try {
            a = gray(before);
            b = gray(after);
            Imgproc.createHanningWindow(window, a.size(), CvType.CV_32F);
            double[] response = new double[1];
            org.opencv.core.Point shift = Imgproc.phaseCorrelate(a, b, window, response);
            if (!(response[0] >= LEAST_RESPONSE)) return Optional.empty();
            return Optional.of(new Point((int) Math.round(shift.x), (int) Math.round(shift.y)));
        } finally {
            if (a != null) a.release();
            if (b != null) b.release();
            window.release();
        }
    }

    /**
     * The box where {@code before} and {@code after} differ: what moved. Empty when they are the same or differ in
     * size.
     */
    static Optional<Rect> moved(BufferedImage before, BufferedImage after) {
        if (before.getWidth() != after.getWidth() || before.getHeight() != after.getHeight()) return Optional.empty();
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < before.getHeight(); y++) {
            for (int x = 0; x < before.getWidth(); x++) {
                if (same(before.getRGB(x, y), after.getRGB(x, y))) continue;
                left = Math.min(left, x);
                top = Math.min(top, y);
                right = Math.max(right, x);
                bottom = Math.max(bottom, y);
            }
        }
        return right < 0 ? Optional.empty() : Optional.of(new Rect(left, top, right - left + 1, bottom - top + 1));
    }

    /**
     * How far the content moved from {@code before} to {@code after} along {@code axes}, in pixels. Phase correlation
     * reads a shift only up to half the crop each way and folds a longer one onto a shorter; of the shifts it could
     * mean, the one whose overlap matches best is taken. Empty when the correlation is not sure.
     */
    static Optional<Point> shift(BufferedImage before, BufferedImage after, Axes axes) {
        Optional<Point> read = of(before, after);
        if (read.isEmpty()) return axes == Axes.BOTH ? Optional.empty() : searched(before, after, axes);
        // Along the axis only: a list that drifts a pixel across is the correlation's noise, not the list's.
        int x = axes.across() ? read.get().x() : 0;
        int y = axes.down() ? read.get().y() : 0;
        int w = before.getWidth();
        int h = before.getHeight();
        Point best = null;
        double least = Double.MAX_VALUE;
        for (int cx : axes.across() ? new int[]{x, x - w, x + w} : new int[]{0}) {
            for (int cy : axes.down() ? new int[]{y, y - h, y + h} : new int[]{0}) {
                double differs = differs(before, after, cx, cy);
                if (differs < least) {
                    least = differs;
                    best = new Point(cx, cy);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * The shift along one axis whose overlap matches best, tried every two pixels then each pixel around the best: the
     * correlation's answer near half a crop, where it is least sure. Empty when no shift matches clearly better than
     * the rest (one flat colour matches everywhere).
     */
    private static Optional<Point> searched(BufferedImage before, BufferedImage after, Axes axes) {
        int size = axes.down() ? before.getHeight() : before.getWidth();
        int reach = size * 9 / 10;
        List<Double> all = new ArrayList<>();
        int best = 0;
        double least = Double.MAX_VALUE;
        for (int d = -reach; d <= reach; d += 2) {
            double differs = axes.down() ? differs(before, after, 0, d) : differs(before, after, d, 0);
            all.add(differs);
            if (differs < least) {
                least = differs;
                best = d;
            }
        }
        for (int d = best - 1; d <= best + 1; d++) {
            double differs = axes.down() ? differs(before, after, 0, d) : differs(before, after, d, 0);
            if (differs < least) {
                least = differs;
                best = d;
            }
        }
        double median = all.stream().sorted().toList().get(all.size() / 2);
        if (!(least < median / 2)) return Optional.empty();
        return Optional.of(axes.down() ? new Point(0, best) : new Point(best, 0));
    }

    /**
     * How much {@code after} differs from {@code before} moved by {@code (dx, dy)}, on average over their overlap;
     * the most when they overlap by less than a tenth.
     */
    private static double differs(BufferedImage before, BufferedImage after, int dx, int dy) {
        int w = before.getWidth();
        int h = before.getHeight();
        int x0 = Math.max(0, dx);
        int y0 = Math.max(0, dy);
        int x1 = Math.min(w, w + dx);
        int y1 = Math.min(h, h + dy);
        if ((x1 - x0) * 10 < w || (y1 - y0) * 10 < h) return Double.MAX_VALUE;
        long sum = 0;
        long count = 0;
        // Every other pixel each way: the overlap's blocks are far larger than that.
        for (int y = y0; y < y1; y += 2) {
            for (int x = x0; x < x1; x += 2) {
                int a = before.getRGB(x - dx, y - dy);
                int b = after.getRGB(x, y);
                sum += Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF));
                count++;
            }
        }
        return count == 0 ? Double.MAX_VALUE : (double) sum / count;
    }

    /** Whether two pixels are the same in each channel within {@link #SAME}. */
    private static boolean same(int a, int b) {
        return Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) <= SAME
                && Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) <= SAME && Math.abs((a & 0xFF) - (b & 0xFF)) <= SAME;
    }

    /** {@code image} as one channel of 32-bit floats, the form phase correlation reads. */
    private static Mat gray(BufferedImage image) {
        Mat bgr = OpencvManager.bufferedImageToMat(image);
        Mat gray = new Mat();
        Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY);
        bgr.release();
        Mat floats = new Mat();
        gray.convertTo(floats, CvType.CV_32F);
        gray.release();
        return floats;
    }
}
