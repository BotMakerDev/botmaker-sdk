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

/** A scrolling area surveyed as views on a game that scrolls a plane under a fixed header (2026-11-28, 2026-12-08). */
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
    void aListIsTakenAsViewsToItsEnd() {
        Game game = new Game(plane(W, 1000, 2));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.wheel(-3), Axes.VERTICAL, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        Rect box = new Rect(0, TOP, W, H - TOP);
        assertEquals(box, surveyed.box());
        assertTrue(surveyed.ended(), "a jump that moved nothing is the end");
        // 150 px a jump over 660 px of scrolling: views at 0, 150, 300, 450, 600, and the short last one at 660.
        assertEquals(6, surveyed.views().size(), surveyed.views().keySet().toString());
        assertEquals(1, surveyed.columns());
        assertEquals(6, surveyed.rows());
        for (int i = 0; i < 6; i++) {
            BufferedImage view = surveyed.views().get(new AreaSurvey.View(0, i));
            assertEquals(box.width(), view.getWidth());
            assertEquals(box.height(), view.getHeight());
            if (i == 0) continue;
            BufferedImage before = surveyed.views().get(new AreaSurvey.View(0, i - 1));
            int dy = Math.abs(FrameShift.shift(before, view, Axes.VERTICAL).orElseThrow().y());
            assertTrue(dy > 1 && dy < box.height(), "view " + i + " overlaps the one before: " + dy);
        }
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
        assertEquals(6, surveyed.views().size(), "the whole list: " + surveyed.views().keySet());
        assertEquals(0, game.y, "back at the top");
    }

    @Test
    void aListLongerThanItsMostIsLeftEndless() {
        Game game = new Game(plane(W, 4000, 3));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.wheel(-3), Axes.VERTICAL, 4, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertFalse(surveyed.ended(), "no end within its most jumps");
    }

    @Test
    void aTwoWayAreaIsViewsInAGrid() {
        Game game = new Game(plane(700, 800, 4));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)),
                Axes.BOTH, 20, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertTrue(surveyed.ended(), "a jump down that moved nothing is the end, not an endless map");
        // Jumps of three quarters of the box: across 0, 225, 400; down 0, 255, 460.
        assertEquals(3, surveyed.columns());
        assertEquals(3, surveyed.rows());
        for (int c = 0; c < 3; c++) {
            for (int r = 0; r < 3; r++) {
                assertTrue(surveyed.views().containsKey(new AreaSurvey.View(c, r)), "view " + c + "," + r);
            }
        }
        assertEquals(9, surveyed.views().size());
        assertTrue(surveyed.back(), "scrolled back to its start");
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
        assertTrue(surveyed.ended(), "the jump that shifted nothing is the end");
        // Across 0, 225, 450, 600.
        assertEquals(4, surveyed.columns(), surveyed.views().keySet().toString());
        assertEquals(1, surveyed.rows());
        assertTrue(surveyed.back(), "scrolled back to its start");
        assertEquals(0, game.x, "back at its left edge");
        assertTrue(game.scrolls <= 14, "to the end and back, not its most each way: " + game.scrolls);
    }

    /**
     * A content a little longer than its box: the first jump shows its end, two views (2026-12-08). One no longer
     * than its box moves nothing, and holds no area ({@link #aScreenWhereNothingScrollsHoldsNoArea}).
     */
    @Test
    void aContentBarelyLongerThanItsBoxIsTwoViews() {
        Game game = new Game(plane(W, H - TOP + 30, 8));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.wheel(-3), Axes.VERTICAL, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertTrue(surveyed.ended());
        assertEquals(2, surveyed.views().size(), surveyed.views().keySet().toString());
        assertEquals(0, game.y);
    }

    @Test
    void aScreenWhereNothingScrollsHoldsNoArea() {
        Game game = new Game(plane(W, H - TOP, 5));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.wheel(-3), Axes.VERTICAL, 30, null);
        assertFalse(surveyed.found());
        assertTrue(surveyed.why().contains("Nothing moved"), surveyed.why());
        assertFalse(AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)), Axes.BOTH, 30, null)
                .found(), "a two-way area that moves nothing holds none");
        assertFalse(AreaSurvey.of(game, Scroll.wheel(-3), Axes.BOTH, 30, null).found(), "a two-way area is dragged");
    }
}
