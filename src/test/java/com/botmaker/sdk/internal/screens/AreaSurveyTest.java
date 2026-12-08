// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.shared.opencv.OpenCvNative;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A scrolling area surveyed on a game that scrolls a plane under a fixed header (2026-11-28). */
class AreaSurveyTest {

    private static final int W = 300;
    private static final int H = 400;
    private static final int TOP = 60;

    @BeforeAll
    static void loadOpenCv() {
        OpenCvNative.ensureLoaded();
    }

    /** Grey blocks of 8 px, so the correlation has shapes to hold. */
    private static int[][] plane(int width, int height, long seed) {
        Random random = new Random(seed);
        int[][] blocks = new int[height / 8 + 1][width / 8 + 1];
        for (int[] row : blocks) for (int i = 0; i < row.length; i++) row[i] = 20 + random.nextInt(216);
        int[][] plane = new int[height][width];
        for (int j = 0; j < height; j++) for (int i = 0; i < width; i++) plane[j][i] = blocks[j / 8][i / 8];
        return plane;
    }

    /**
     * A game: a header above {@link #TOP}, under it the box showing {@code content} from the view's place. The wheel
     * moves the view 50 px a notch down, a drag by its length, both stopped at the content's edges.
     */
    private static final class Game implements Reach {
        final int[][] header = plane(W, TOP, 1);
        final int[][] content;
        int x;
        int y;
        int scrolls;
        long now;
        /** A patch inside the box that changes on every look, as a game's clouds and characters do; off: none. */
        boolean animated;
        int looks;

        Game(int[][] content) {
            this.content = content;
        }

        private void move(int dx, int dy) {
            x = Math.max(0, Math.min(content[0].length - W, x + dx));
            y = Math.max(0, Math.min(content.length - (H - TOP), y + dy));
            scrolls++;
        }

        @Override
        public Optional<BufferedImage> look() {
            BufferedImage frame = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            for (int j = 0; j < H; j++) {
                for (int i = 0; i < W; i++) {
                    int v = j < TOP ? header[j][i] : content[y + j - TOP][x + i];
                    frame.setRGB(i, j, v << 16 | v << 8 | v);
                }
            }
            looks++;
            if (animated) {
                int v = 40 + looks * 37 % 180;
                for (int j = TOP + 20; j < TOP + 44; j++) for (int i = 20; i < 44; i++) frame.setRGB(i, j, v << 16 | v << 8 | v);
            }
            return Optional.of(frame);
        }

        @Override
        public void scroll(Point at, int notches) {
            move(0, -notches * 50);
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            move(from.x() - to.x(), from.y() - to.y());
        }

        @Override
        public long nowMs() {
            return now;
        }

        @Override
        public void pause(long ms) {
            now += ms;
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return Optional.empty();
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
        }

        @Override
        public void keys(Combo combo) {
        }

        @Override
        public void type(String text, boolean clears, boolean submits) {
        }
    }

    @Test
    void aListIsScrolledToItsEndStitchedAndScrolledBack() {
        Game game = new Game(plane(W, 1000, 2));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.wheel(-3), Axes.VERTICAL, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertEquals(new Rect(0, TOP, W, H - TOP), surveyed.stitched().box());
        assertTrue(surveyed.stitched().ended(), "a scroll that moved nothing is the end");
        assertTrue(Math.abs(surveyed.stitched().content().getHeight() - 1000) <= 1,
                "the whole list: " + surveyed.stitched().content().getHeight());
        assertTrue(surveyed.back(), "scrolled back to its start");
        assertEquals(0, game.y, "back at the top");
    }

    /** A list left at its end (a survey that failed there) is scrolled back to its start and surveyed whole (2026-11-28). */
    @Test
    void aListLeftAtItsEndIsSurveyedFromItsStart() {
        Game game = new Game(plane(W, 1000, 6));
        game.y = 1000 - (H - TOP);
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.wheel(-3), Axes.VERTICAL, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertTrue(Math.abs(surveyed.stitched().content().getHeight() - 1000) <= 1,
                "the whole list: " + surveyed.stitched().content().getHeight());
        assertEquals(0, game.y, "back at the top");
    }

    @Test
    void aListLongerThanItsMostScrollsIsLeftEndless() {
        Game game = new Game(plane(W, 4000, 3));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.wheel(-3), Axes.VERTICAL, 4, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertFalse(surveyed.stitched().ended(), "no end within its most scrolls");
    }

    @Test
    void aTwoWayAreaIsSurveyedInRows() {
        Game game = new Game(plane(700, 800, 4));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)),
                Axes.BOTH, 20, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertTrue(surveyed.stitched().ended(), "a step down that moved nothing is the end, not an endless map");
        assertTrue(Math.abs(surveyed.stitched().content().getWidth() - 700) <= 1,
                "as wide as the map: " + surveyed.stitched().content().getWidth());
        assertTrue(Math.abs(surveyed.stitched().content().getHeight() - 800) <= 1,
                "as tall as the map: " + surveyed.stitched().content().getHeight());
        assertEquals(new Point(0, 0), new Point(game.x, game.y), "back at its top left");
    }

    /**
     * An area whose box never holds still (Home's island, 2026-12-08): its end is where the content stops shifting,
     * however much a patch inside it changes, so the survey makes no more scrolls than the content needs.
     */
    @Test
    void anAnimatedAreaEndsWhereItsContentStopsShifting() {
        Game game = new Game(plane(3 * W, H - TOP, 7));
        game.animated = true;
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.WEST, 150, Duration.ofMillis(300)),
                Axes.HORIZONTAL, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertTrue(surveyed.stitched().ended(), "the drag that shifted nothing is the end");
        assertTrue(surveyed.back(), "scrolled back to its start");
        assertEquals(0, game.x, "back at its left edge");
        assertTrue(game.scrolls <= 14, "to the end and back, not its most each way: " + game.scrolls);
    }

    @Test
    void aScreenWhereNothingScrollsHoldsNoArea() {
        Game game = new Game(plane(W, H - TOP, 5));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.wheel(-3), Axes.VERTICAL, 30, null);
        assertFalse(surveyed.found());
        assertTrue(surveyed.why().contains("Nothing moved"), surveyed.why());
        assertFalse(AreaSurvey.of(game, Scroll.wheel(-3), Axes.BOTH, 30, null).found(), "a two-way area is dragged");
    }
}
