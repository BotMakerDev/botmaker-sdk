// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.shared.opencv.OpenCvNative;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A scrolling area's content put back together from overlapping crops of its frames (2026-11-28). */
class StitchTest {

    private static final int SCREEN_W = 300;
    private static final int SCREEN_H = 400;

    @BeforeAll
    static void loadOpenCv() {
        OpenCvNative.ensureLoaded();
    }

    /** A plane of grey blocks of 8 px, so the correlation has shapes to hold. */
    private static int[][] plane(int width, int height, long seed) {
        Random random = new Random(seed);
        int[][] blocks = new int[height / 8 + 1][width / 8 + 1];
        for (int[] row : blocks) {
            for (int i = 0; i < row.length; i++) row[i] = 20 + random.nextInt(216);
        }
        int[][] plane = new int[height][width];
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) plane[j][i] = blocks[j / 8][i / 8];
        }
        return plane;
    }

    private static int grey(int v) {
        int c = Math.max(0, Math.min(255, v));
        return c << 16 | c << 8 | c;
    }

    /**
     * A screen: a header of its own above {@code top}, then the box showing {@code content} from {@code (x, y)}, with a
     * little noise on every pixel, and a red button floating at the box's bottom right when {@code button}.
     */
    private static BufferedImage frame(int[][] header, int top, int[][] content, int x, int y, boolean button,
                                       Random noise) {
        BufferedImage image = new BufferedImage(SCREEN_W, SCREEN_H, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < SCREEN_H; j++) {
            for (int i = 0; i < SCREEN_W; i++) {
                int v = j < top ? header[j][i] : content[y + j - top][x + i];
                image.setRGB(i, j, grey(v + noise.nextInt(5) - 2));
            }
        }
        if (button) {
            for (int j = SCREEN_H - 70; j < SCREEN_H - 30; j++) {
                for (int i = SCREEN_W - 70; i < SCREEN_W - 30; i++) image.setRGB(i, j, 0xD03020);
            }
        }
        return image;
    }

    /** The share of the content's shown pixels within 8 of the plane at the same place. */
    private static double matching(BufferedImage content, int[][] plane) {
        long shown = 0;
        long same = 0;
        for (int j = 0; j < content.getHeight(); j++) {
            for (int i = 0; i < content.getWidth(); i++) {
                int argb = content.getRGB(i, j);
                if ((argb >>> 24) == 0) continue;
                shown++;
                if (Math.abs((argb & 0xFF) - plane[j][i]) <= 8) same++;
            }
        }
        return shown == 0 ? 0 : (double) same / shown;
    }

    private static void near(List<Integer> expected, List<Point> places, boolean down) {
        assertEquals(expected.size(), places.size(), "one place a frame: " + places);
        for (int i = 0; i < expected.size(); i++) {
            int got = down ? places.get(i).y() : places.get(i).x();
            assertTrue(Math.abs(got - expected.get(i)) <= 1, "frame " + i + " at " + expected.get(i) + ", read "
                    + places);
        }
    }

    @Test
    void aTallListIsPutBackTogetherUnderAFloatingButton() {
        int[][] header = plane(SCREEN_W, 60, 1);
        int[][] list = plane(SCREEN_W, 1200, 2);
        Random noise = new Random(3);
        // The box is 340 tall; each scroll moves 170 until the list's end at 860.
        List<Integer> offsets = List.of(0, 170, 340, 510, 680, 850, 860, 860);
        List<BufferedImage> frames = new ArrayList<>();
        for (int y : offsets) frames.add(frame(header, 60, list, 0, y, true, noise));
        Stitch.Stitched stitched = Stitch.of(frames, Axes.VERTICAL, 20).orElseThrow();
        assertEquals(new Rect(0, 60, SCREEN_W, 340), stitched.box(), "the box is where the frames moved");
        assertTrue(stitched.ended(), "a scroll that moved nothing is the end");
        near(List.of(0, 170, 340, 510, 680, 850, 860), stitched.places(), true);
        assertTrue(Math.abs(stitched.content().getHeight() - 1200) <= 1, "as tall as the list");
        assertTrue(matching(stitched.content(), list) > 0.99, "the list, not the button");
    }

    @Test
    void aWideListIsPutTogetherAcross() {
        int[][] header = plane(SCREEN_W, 100, 4);
        int[][] list = plane(800, 300, 5);
        Random noise = new Random(6);
        List<Integer> offsets = List.of(0, 150, 300, 450, 500, 500);
        List<BufferedImage> frames = new ArrayList<>();
        for (int x : offsets) frames.add(frame(header, 100, list, x, 0, false, noise));
        Stitch.Stitched stitched = Stitch.of(frames, new Rect(0, 100, SCREEN_W, 300), Axes.HORIZONTAL, 20)
                .orElseThrow();
        near(List.of(0, 150, 300, 450, 500), stitched.places(), false);
        assertTrue(stitched.ended());
        assertTrue(matching(stitched.content(), list) > 0.99);
    }

    @Test
    void aListThatEndsEarlyEndsAtItsShortScroll() {
        int[][] header = plane(SCREEN_W, 60, 7);
        int[][] list = plane(SCREEN_W, 400, 8);
        Random noise = new Random(9);
        List<BufferedImage> scrolled = List.of(frame(header, 60, list, 0, 0, false, noise),
                frame(header, 60, list, 0, 0, false, noise));
        assertTrue(Stitch.of(scrolled, Axes.VERTICAL, 20).isEmpty(), "frames that never moved hold no area");
        // One full step, then the end 60 px further: no frame stands still, the short scroll is the end.
        int[][] longer = plane(SCREEN_W, 600, 10);
        List<BufferedImage> early = List.of(frame(header, 60, longer, 0, 0, false, noise),
                frame(header, 60, longer, 0, 170, false, noise), frame(header, 60, longer, 0, 230, false, noise));
        Stitch.Stitched stitched = Stitch.of(early, Axes.VERTICAL, 20).orElseThrow();
        near(List.of(0, 170, 230), stitched.places(), true);
        assertTrue(stitched.ended(), "a scroll short of its step is the end");
    }

    @Test
    void aListLongerThanItsMostScrollsIsEndless() {
        int[][] header = plane(SCREEN_W, 60, 11);
        int[][] list = plane(SCREEN_W, 2000, 12);
        Random noise = new Random(13);
        List<BufferedImage> frames = new ArrayList<>();
        for (int i = 0; i < 6; i++) frames.add(frame(header, 60, list, 0, i * 170, false, noise));
        Stitch.Stitched stitched = Stitch.of(frames, Axes.VERTICAL, 3).orElseThrow();
        near(List.of(0, 170, 340, 510), stitched.places(), true);
        assertFalse(stitched.ended(), "no end in its most scrolls: endless");
    }

    /**
     * A list as Android Settings draws one (B4b, 2026-11-28): a dark background, each row a bright title and a dimmer
     * line under it of its own lengths, mostly background between them.
     */
    private static int[][] sparseList(int width, int height, long seed) {
        Random random = new Random(seed);
        int[][] plane = new int[height][width];
        for (int[] row : plane) Arrays.fill(row, 30);
        for (int top = 10; top + 40 < height; top += 60) {
            int title = 60 + random.nextInt(width - 80);
            int line = 40 + random.nextInt(width - 60);
            int left = 10 + random.nextInt(20);
            for (int j = top; j < top + 12; j++) {
                for (int i = left; i < Math.min(width, left + title); i++) plane[j][i] = 220;
            }
            for (int j = top + 20; j < top + 28; j++) {
                for (int i = left; i < Math.min(width, left + line); i++) plane[j][i] = 140;
            }
        }
        return plane;
    }

    @Test
    void aSparseListIsTakenFromWhereItShowsClearNotUnderWhatFloatsAtTheBoxEdges() {
        int[][] list = sparseList(SCREEN_W, 1000, 30);
        Random noise = new Random(31);
        int top = 20;
        List<Integer> offsets = List.of(0, 120, 240, 360, 480, 600, 620, 620);
        List<BufferedImage> frames = new ArrayList<>();
        for (int k = 0; k < offsets.size(); k++) {
            BufferedImage image = new BufferedImage(SCREEN_W, SCREEN_H, BufferedImage.TYPE_INT_RGB);
            for (int j = 0; j < SCREEN_H; j++) {
                for (int i = 0; i < SCREEN_W; i++) {
                    int v = j < top ? 30 : list[offsets.get(k) + j - top][i];
                    // The bottom strip fades under the navigation bar.
                    if (j >= SCREEN_H - 40) v = 30 + (v - 30) / 3;
                    // Once scrolled, the search bar stays pinned at the box's top.
                    if (k > 0 && j >= top && j < top + 30 && i >= 10 && i < SCREEN_W - 10) v = 90;
                    // A scroll bar shows a while at the right edge.
                    if (k >= 2 && k <= 4 && i >= SCREEN_W - 6 && j >= top + 40 * k && j < top + 40 * k + 80) v = 120;
                    image.setRGB(i, j, grey(v + noise.nextInt(5) - 2));
                }
            }
            // The navigation bar's back arrow, the same in every frame.
            for (int j = SCREEN_H - 20; j < SCREEN_H - 10; j++) {
                for (int i = 145; i < 155; i++) image.setRGB(i, j, grey(220));
            }
            frames.add(image);
        }
        Stitch.Stitched stitched = Stitch.of(frames, Axes.VERTICAL, 20).orElseThrow();
        near(List.of(0, 120, 240, 360, 480, 600, 620), stitched.places(), true);
        BufferedImage content = stitched.content();
        // Every point but the last strip, which no frame shows clear, is the list's own.
        long shown = 0;
        long same = 0;
        for (int j = 0; j < content.getHeight() - 40; j++) {
            for (int i = 0; i < content.getWidth(); i++) {
                shown++;
                int want = list[j + stitched.box().y() - top][i + stitched.box().x()];
                if (Math.abs((content.getRGB(i, j) & 0xFF) - want) <= 8) same++;
            }
        }
        assertTrue((double) same / shown > 0.995, "the list, not its fade, its pinned bar or its scroll bar: "
                + same + " of " + shown);
    }

    @Test
    void aButtonFloatingMidBoxIsLeftOutWhereEachPointShowsInTwoFramesOnly() {
        int[][] header = plane(SCREEN_W, 60, 40);
        // Rows past the last frame's end: a place a pixel off makes the content a pixel taller.
        int[][] list = plane(SCREEN_W, 1210, 41);
        Random noise = new Random(42);
        // A step of half the box: each point shows in two frames, and under the button in the more central of them.
        List<Integer> offsets = List.of(0, 170, 340, 510, 680, 850, 860, 860);
        List<BufferedImage> frames = new ArrayList<>();
        for (int y : offsets) {
            BufferedImage image = frame(header, 60, list, 0, y, false, noise);
            for (int j = 180; j < 220; j++) {
                for (int i = 130; i < 170; i++) image.setRGB(i, j, 0xD03020);
            }
            frames.add(image);
        }
        Stitch.Stitched stitched = Stitch.of(frames, Axes.VERTICAL, 20).orElseThrow();
        near(List.of(0, 170, 340, 510, 680, 850, 860), stitched.places(), true);
        // Under the first frame's button and the last two frames' (one place apart), no frame shows the list clear.
        int red = 0;
        for (int j = 200; j < 900; j++) {
            for (int i = 0; i < stitched.content().getWidth(); i++) {
                if ((stitched.content().getRGB(i, j) & 0xFFFFFF) == 0xD03020) red++;
            }
        }
        assertEquals(0, red, "the button left out wherever another frame shows the list");
        assertTrue(matching(stitched.content(), list) > 0.99, "the list, not the button");
    }

    @Test
    void aTitleThatCollapsesOnTheFirstScrollLeavesTheBoxOfTheSecond() {
        int[][] tall = plane(SCREEN_W, 100, 14);
        int[][] collapsed = plane(SCREEN_W, 60, 15);
        int[][] list = plane(SCREEN_W, 1000, 16);
        Random noise = new Random(17);
        List<BufferedImage> frames = List.of(frame(tall, 100, list, 0, 0, false, noise),
                frame(collapsed, 60, list, 0, 100, false, noise), frame(collapsed, 60, list, 0, 270, false, noise),
                frame(collapsed, 60, list, 0, 440, false, noise));
        Stitch.Stitched stitched = Stitch.of(frames, Axes.VERTICAL, 20).orElseThrow();
        assertEquals(new Rect(0, 60, SCREEN_W, 340), stitched.box(), "the box after the title collapsed");
        near(List.of(0, 170, 340), stitched.places(), true);
    }

    @Test
    void aTwoWayAreaIsPutTogetherRowByRow() {
        int[][] header = plane(SCREEN_W, 100, 18);
        int[][] map = plane(750, 750, 19);
        Random noise = new Random(20);
        // Right to the end, a step down, left to the end, a step down, right again.
        int[][] row0 = {{0, 0}, {150, 0}, {300, 0}, {450, 0}, {450, 0}};
        int[][] row1 = {{450, 150}, {300, 150}, {150, 150}, {0, 150}, {0, 150}};
        int[][] row2 = {{0, 300}, {150, 300}, {300, 300}, {450, 300}, {450, 300}};
        int[][] row3 = {{450, 450}, {300, 450}, {150, 450}, {0, 450}, {0, 450}};
        // The step down that moved nothing: the map's bottom.
        int[][] row4 = {{0, 450}};
        List<List<BufferedImage>> rows = new ArrayList<>();
        for (int[][] row : List.of(row0, row1, row2, row3, row4)) {
            List<BufferedImage> frames = new ArrayList<>();
            for (int[] at : row) frames.add(frame(header, 100, map, at[0], at[1], false, noise));
            rows.add(frames);
        }
        Stitch.Stitched stitched = Stitch.ofRows(rows, new Rect(0, 100, SCREEN_W, 300), 20).orElseThrow();
        assertTrue(Math.abs(stitched.content().getWidth() - 750) <= 1, "as wide as the map");
        assertTrue(Math.abs(stitched.content().getHeight() - 750) <= 1, "as tall as the map");
        assertTrue(stitched.places().contains(new Point(0, 450)) || stitched.places().stream()
                .anyMatch(p -> Math.abs(p.x()) <= 1 && Math.abs(p.y() - 450) <= 1), "the last row's left end");
        assertTrue(matching(stitched.content(), map) > 0.99);
    }

    @Test
    void aStepPastHalfTheBoxIsReadWhereTheCorrelationFoldsIt() {
        int[][] header = plane(SCREEN_W, 100, 21);
        int[][] list = plane(SCREEN_W, 900, 22);
        Random noise = new Random(23);
        for (int step : List.of(150, 200)) {
            BufferedImage before = frame(header, 100, list, 0, 0, false, noise).getSubimage(0, 100, SCREEN_W, 300);
            BufferedImage after = frame(header, 100, list, 0, step, false, noise).getSubimage(0, 100, SCREEN_W, 300);
            Point shift = Stitch.shift(before, after, Axes.VERTICAL).orElseThrow();
            assertTrue(Math.abs(shift.y() + step) <= 1, "the list moved " + step + " up, read " + shift);
        }
    }

    @Test
    void aFlatColourIsNotPlaced() {
        BufferedImage flat = new BufferedImage(SCREEN_W, SCREEN_H, BufferedImage.TYPE_INT_RGB);
        BufferedImage other = new BufferedImage(SCREEN_W, SCREEN_H, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < SCREEN_H; j++) {
            for (int i = 0; i < SCREEN_W; i++) other.setRGB(i, j, 0x808080);
        }
        assertTrue(Stitch.of(List.of(flat, other, flat), new Rect(0, 60, SCREEN_W, 340), Axes.VERTICAL, 20)
                .isEmpty(), "flat crops place nowhere");
        assertEquals(Optional.empty(), Stitch.moved(flat, flat), "nothing moved");
    }
}
