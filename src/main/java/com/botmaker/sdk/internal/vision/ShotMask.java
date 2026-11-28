// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import org.opencv.core.Core;
import org.opencv.core.Mat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The user's data masked out of a shot (2026-11-28, the user's call): an element's shot keeps its whole row, the
 * boxes of the texts the agent judged the user's (a count, a name, a date) greyed, and beside it a mask,
 * {@code elements/printing.mask.png} for {@code elements/printing.png}, white where the pixels never change and black
 * over those boxes. Every match of the shot reads the mask as the picture's alpha ({@link #withMask}), so the
 * matcher's masked {@code matchTemplate} compares only the app's own pixels: a row whose count changed still matches.
 */
public final class ShotMask {

    /** The grey the user's boxes are painted on the shot, so the picture shows what is not compared. */
    static final Color GREY = new Color(128, 128, 128);

    private ShotMask() {}

    /** The mask beside {@code shot}: {@code elements/printing.png} → {@code elements/printing.mask.png}. */
    public static String maskOf(String shot) {
        int dot = shot.lastIndexOf('.');
        int slash = Math.max(shot.lastIndexOf('/'), shot.lastIndexOf('\\'));
        return dot > slash ? shot.substring(0, dot) + ".mask" + shot.substring(dot) : shot + ".mask";
    }

    /** Whether {@code path} is a shot's mask, never a picture of its own. */
    public static boolean isMask(String path) {
        return path.endsWith(".mask.png");
    }

    /** {@code boxes}, in {@code at}'s frame, moved into the shot cut at {@code at} and kept to it; empty ones dropped. */
    public static List<Rectangle> inShot(Rectangle at, List<Rectangle> boxes) {
        List<Rectangle> in = new ArrayList<>();
        for (Rectangle box : boxes) {
            Rectangle kept = box.intersection(at);
            if (kept.isEmpty()) continue;
            in.add(new Rectangle(kept.x - at.x, kept.y - at.y, kept.width, kept.height));
        }
        return List.copyOf(in);
    }

    /** The least share of a shot a mask keeps compared: below it the shot is all grey and matches anywhere. */
    public static final double LEAST_KEPT = 0.1;

    /** Whether {@code boxes} masked out of a {@code width} × {@code height} shot leave {@link #LEAST_KEPT} of it. */
    public static boolean leaves(int width, int height, List<Rectangle> boxes) {
        if (width <= 0 || height <= 0) return false;
        BufferedImage mask = mask(width, height, boxes);
        long kept = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) if ((mask.getRGB(x, y) & 0xFF) != 0) kept++;
        }
        return kept >= LEAST_KEPT * width * height;
    }

    /** A copy of {@code shot} with {@code boxes}, in its pixels, painted {@link #GREY}. */
    public static BufferedImage greyed(BufferedImage shot, List<Rectangle> boxes) {
        BufferedImage copy = new BufferedImage(shot.getWidth(), shot.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = copy.createGraphics();
        try {
            g.drawImage(shot, 0, 0, null);
            g.setColor(GREY);
            for (Rectangle box : boxes) g.fillRect(box.x, box.y, box.width, box.height);
        } finally {
            g.dispose();
        }
        return copy;
    }

    /** A {@code width} × {@code height} mask: white, compared, but black over {@code boxes}, never compared. */
    public static BufferedImage mask(int width, int height, List<Rectangle> boxes) {
        BufferedImage mask = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = mask.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
            g.setColor(Color.BLACK);
            for (Rectangle box : boxes) g.fillRect(box.x, box.y, box.width, box.height);
        } finally {
            g.dispose();
        }
        return mask;
    }

    /**
     * {@code image}, a decoded picture (gray, BGR or BGRA), with {@code mask}, one channel of its size, as its alpha:
     * a BGRA copy whose alpha is the mask, or the lower of the two where the picture had an alpha of its own.
     * {@code image} itself when the sizes differ: a mask of another picture masks nothing. Neither input is released.
     */
    public static Mat withMask(Mat image, Mat mask) {
        if (mask.rows() != image.rows() || mask.cols() != image.cols() || mask.channels() != 1) return image;
        List<Mat> channels = new ArrayList<>();
        Core.split(image, channels);
        List<Mat> bgra = new ArrayList<>();
        try {
            if (channels.size() == 1) {
                bgra.add(channels.getFirst());
                bgra.add(channels.getFirst());
                bgra.add(channels.getFirst());
            } else {
                bgra.addAll(channels.subList(0, 3));
            }
            Mat alpha = new Mat();
            if (channels.size() == 4) Core.min(channels.get(3), mask, alpha);
            else mask.copyTo(alpha);
            bgra.add(alpha);
            Mat merged = new Mat();
            Core.merge(bgra, merged);
            alpha.release();
            return merged;
        } finally {
            for (Mat channel : channels) channel.release();
        }
    }
}
