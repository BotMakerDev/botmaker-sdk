// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.ocr;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.text.OcrOptions;
import com.botmaker.sdk.api.text.OcrOptions.BinarizeMode;
import com.botmaker.sdk.api.text.TextResult;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.imgproc.Imgproc;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * The words on a small place of a frame and beside it, read closer than a read of the whole frame: that one splits the
 * picture into light and dark once, so a label on a coloured button falls on the button's side and is lost (one label
 * of 146 was read, and no price, on the kept pictures of the map benchmark, 2026-12-28).
 *
 * <p>Here the letters are told by their own colour, near white, light and dark by turns, and what is larger than a
 * letter (a border, a panel, an icon) is left out before the read.
 */
public final class CloseRead {

    /** What colour letters are looked for in. */
    private enum Ink {
        /** White, also on a light but coloured button. */
        WHITE,
        /** Any light colour: yellow on red. */
        LIGHT,
        DARK
    }

    /** The least of a white pixel's channels. */
    private static final int WHITE_FROM = 205;
    /** The least brightness of a light pixel. */
    private static final int LIGHT_FROM = 165;
    /** The most of a dark pixel's channels. */
    private static final int DARK_TO = 90;

    /** The highest letter, in pixels, on a frame of {@link #LETTER_SHARE} times that height or less. */
    private static final int LETTER_PX = 48;
    private static final int LETTER_SHARE = 12;
    /** From this thick on, a blob that fills its box is no letter: a bar, a dot of an icon. */
    private static final int THICK_PX = 12;
    private static final double FULL = 0.9;

    /** The least that is read on each side of the place: a price beside a small icon is wider than the icon. */
    private static final int SIDE_PX = 160;
    private static final int ABOVE_PX = 60;
    /** Blank around what is read: Tesseract misses letters on the edge. */
    private static final int PAD = 20;

    /** Sparse text, already black on white. */
    private static final OcrOptions OPTIONS = OcrOptions.defaults().level(TextResult.Level.LINE).upscale(3)
            .binarize(BinarizeMode.NONE).pageSegMode(11);

    private CloseRead() {}

    /**
     * The lines of text on {@code place} of {@code frame} and up to its own size beside it, each where it is on the
     * frame. One line may come more than once, read in two colours.
     */
    public static List<TextResult> around(BufferedImage frame, Rect place) {
        int sideways = Math.max(place.width(), SIDE_PX);
        int above = Math.max(place.height(), ABOVE_PX);
        int left = Math.max(0, place.x() - sideways);
        int top = Math.max(0, place.y() - above);
        int right = Math.min(frame.getWidth(), place.x() + place.width() + sideways);
        int bottom = Math.min(frame.getHeight(), place.y() + place.height() + above);
        if (right <= left || bottom <= top) return List.of();
        OcrNative.ensureOpenCvLoaded();
        int letter = Math.max(LETTER_PX, frame.getHeight() / LETTER_SHARE);
        List<TextResult> lines = new ArrayList<>();
        Mat part = OcrPreprocessor.bufferedImageToMat(frame.getSubimage(left, top, right - left, bottom - top));
        try {
            for (Ink ink : Ink.values()) {
                for (TextResult line : OcrEngine.recognize(letters(part, ink, letter), OPTIONS)) {
                    Rect at = line.bounds();
                    lines.add(new TextResult(line.text(), new Rect(at.x() + left - PAD, at.y() + top - PAD, at.width(),
                            at.height()), line.confidence(), line.level()));
                }
            }
        } finally {
            part.release();
        }
        return lines;
    }

    /** The blobs of {@code part} in {@code ink} that may be letters, {@code letter} high at most: black on white. */
    private static BufferedImage letters(Mat part, Ink ink, int letter) {
        Mat inked = inked(part, ink);
        Mat labels = new Mat();
        Mat stats = new Mat();
        Mat centres = new Mat();
        Mat page = new Mat(inked.rows() + 2 * PAD, inked.cols() + 2 * PAD, CvType.CV_8UC1, new Scalar(255));
        try {
            int blobs = Imgproc.connectedComponentsWithStats(inked, labels, stats, centres, 8, CvType.CV_32S);
            boolean[] kept = new boolean[blobs];
            // The first is what is not inked.
            for (int blob = 1; blob < blobs; blob++) {
                int width = (int) stats.get(blob, Imgproc.CC_STAT_WIDTH)[0];
                int height = (int) stats.get(blob, Imgproc.CC_STAT_HEIGHT)[0];
                int area = (int) stats.get(blob, Imgproc.CC_STAT_AREA)[0];
                boolean full = Math.min(width, height) > THICK_PX && area > FULL * width * height;
                kept[blob] = height <= letter && width <= letter * 4 / 3 && !full;
            }
            int[] row = new int[inked.cols()];
            byte[] out = new byte[inked.cols()];
            for (int y = 0; y < inked.rows(); y++) {
                labels.get(y, 0, row);
                for (int x = 0; x < row.length; x++) out[x] = (byte) (kept[row[x]] ? 0 : 255);
                page.put(y + PAD, PAD, out);
            }
            return OcrPreprocessor.matToBufferedImage(page);
        } finally {
            List.of(inked, labels, stats, centres, page).forEach(Mat::release);
        }
    }

    /** Where {@code part} is of {@code ink}: 255 there, 0 elsewhere. */
    private static Mat inked(Mat part, Ink ink) {
        Mat mask = new Mat();
        switch (ink) {
            case WHITE -> Core.inRange(part, new Scalar(WHITE_FROM, WHITE_FROM, WHITE_FROM),
                    new Scalar(255, 255, 255), mask);
            case DARK -> Core.inRange(part, new Scalar(0, 0, 0), new Scalar(DARK_TO, DARK_TO, DARK_TO), mask);
            case LIGHT -> {
                Imgproc.cvtColor(part, mask, Imgproc.COLOR_BGR2GRAY);
                Imgproc.threshold(mask, mask, LIGHT_FROM - 1, 255, Imgproc.THRESH_BINARY);
            }
        }
        return mask;
    }
}
