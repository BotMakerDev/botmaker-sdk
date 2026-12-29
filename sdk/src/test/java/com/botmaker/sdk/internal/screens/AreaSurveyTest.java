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
import java.util.List;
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
        boolean headerLit;
        /** A button that stays in place over the content. */
        boolean button;
        /** Whether a drag can be held at its end; those that were. */
        boolean holds;
        int held;
        /** The look that comes back all black, as a phone's capture did once; 0: none. */
        int black;
        int looks;
        /** The drags' ends that fell off the frame, where a phone drops the touch. */
        int offFrame;
        /** Where the last drag started. */
        Point from;
        /** Whether the game is a PC's with a list that takes the wheel and no drag. */
        boolean wheelOnly;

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
            if (looks == black) return Optional.of(new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB));
            if (headerLit) {
                // The header's lights change at each look, as Home's top bar does at night.
                int v = 30 + looks * 53 % 200;
                for (int j = 5; j < TOP - 5; j++) for (int i = 0; i < W; i++) frame.setRGB(i, j, v << 16 | v << 8 | v);
            }
            if (button) for (int j = TOP + 20; j < TOP + 60; j++) for (int i = 20; i < 70; i++) frame.setRGB(i, j, 0xF08090);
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
            for (Point p : List.of(from, to)) if (p.x() < 0 || p.x() >= W || p.y() < 0 || p.y() >= H) offFrame++;
            this.from = from;
            if (wheelOnly) return;
            move(from.x() - to.x(), from.y() - to.y());
        }

        @Override
        public boolean dragHeld(Point from, Point to) {
            if (!holds) return false;
            held++;
            drag(from, to, Duration.ZERO);
            return true;
        }

        @Override
        public boolean wheels() {
            return wheelOnly;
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
        // Jumps of half the box: across 0, 150, 300, 400; down 0, 170, 340, 460.
        assertEquals(4, surveyed.columns());
        assertEquals(4, surveyed.rows());
        for (int c = 0; c < 4; c++) {
            for (int r = 0; r < 4; r++) {
                assertTrue(surveyed.views().containsKey(new AreaSurvey.View(c, r)), "view " + c + "," + r);
            }
        }
        assertEquals(16, surveyed.views().size());
        assertTrue(surveyed.back(), "scrolled back to its start");
        assertEquals(new Point(0, 0), new Point(game.x, game.y), "back at its top left");
    }

    /**
     * Space Clicker's talent tree, 2026-12-29: arms around a middle and nothing in the corners, where a jump shows no
     * change though the camera moved. It was cut short at the first empty corner.
     */
    @Test
    void aTwoWayAreaShapedLikeAStarIsSeenToEachTip() {
        int[][] star = star();
        Game game = new Game(star);
        game.x = 600;
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)),
                Axes.BOTH, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertTrue(surveyed.ended());
        // Jumps of half the box from the top arm: columns 150 px apart, the first at the left tip, rows 170 px.
        for (AreaSurvey.View tip : List.of(new AreaSurvey.View(4, 0), new AreaSurvey.View(0, 4),
                new AreaSurvey.View(8, 4), new AreaSurvey.View(4, 8))) {
            BufferedImage view = surveyed.views().get(tip);
            assertTrue(view != null, "view " + tip + " of " + surveyed.views().keySet());
            assertEquals(star[tip.row() * 170 + 90][tip.column() * 150 + 100], view.getRGB(100, 90) & 255, "" + tip);
        }
        assertTrue(surveyed.back(), "scrolled back to its start");
        assertEquals(new Point(600, 0), new Point(game.x, game.y), "back where it began");
    }

    /** The same begun at its middle, with a button that stays in place on top: no jump goes into an empty corner. */
    @Test
    void aTwoWayAreaIsWalkedFromItsMiddleWhereItShowsSomething() {
        int[][] star = star();
        Game game = new Game(star);
        game.button = true;
        game.x = 600;
        game.y = 680;
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)),
                Axes.BOTH, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertTrue(surveyed.ended());
        for (AreaSurvey.View tip : List.of(new AreaSurvey.View(4, 0), new AreaSurvey.View(0, 4),
                new AreaSurvey.View(8, 4), new AreaSurvey.View(4, 8))) {
            assertTrue(surveyed.views().containsKey(tip), "view " + tip + " of " + surveyed.views().keySet());
        }
        assertFalse(surveyed.views().containsKey(new AreaSurvey.View(0, 0)), "an empty corner");
        assertTrue(surveyed.back(), "scrolled back to its start");
        assertEquals(new Point(600, 680), new Point(game.x, game.y), "back where it began");
        assertTrue(game.scrolls < 2 * surveyed.views().size(), game.scrolls + " jumps, " + surveyed.views().size() + " views");
    }

    @Test
    void aBlackCaptureIsNotAView() {
        for (int black = 3; black < 30; black++) {
            Game game = new Game(plane(700, 800, 4));
            game.holds = true;
            game.black = black;
            AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)),
                    Axes.BOTH, 20, null);
            assertTrue(surveyed.found(), surveyed.why());
            assertEquals(16, surveyed.views().size(), "black at look " + black);
            assertTrue(surveyed.back(), "black at look " + black);
            assertEquals(game.scrolls - 1, game.held, "every jump but the first, made before the box is known");
        }
    }

    @Test
    void aHeldDragThatWentItsLengthIsLookedAtOnce() {
        Game slow = new Game(plane(700, 800, 4));
        Game held = new Game(plane(700, 800, 4));
        held.holds = true;
        for (Game game : List.of(slow, held)) {
            AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)),
                    Axes.BOTH, 20, null);
            assertEquals(16, surveyed.views().size());
        }
        assertEquals(slow.scrolls, held.scrolls);
        assertTrue(held.looks <= slow.looks - 14, held.looks + " looks, " + slow.looks + " by slow drags");
    }

    /** Arms around a middle, one frame's area wide, and nothing in the corners. */
    private static int[][] star() {
        int[][] star = plane(1500, 1700, 4);
        for (int j = 0; j < star.length; j++) {
            for (int i = 0; i < star[j].length; i++) {
                if ((i < 600 || i >= 900) && (j < 680 || j >= 1020)) star[j][i] = 30;
            }
        }
        return star;
    }

    @Test
    void aTwoWayAreaBegunPartWayAlongSaysWhetherItCameBack() {
        for (int x : List.of(50, 150, 250)) {
            Game game = new Game(plane(800, 800, 4));
            game.x = x;
            AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)),
                    Axes.BOTH, 20, null);
            assertTrue(surveyed.found(), surveyed.why());
            assertEquals(game.x == x && game.y == 0, surveyed.back(), "from " + x + " to " + game.x + "," + game.y);
        }
    }

    @Test
    void aTwoWayAreaPastItsMostStopsThere() {
        // Wider and taller than three jumps, and one whose lights change at every look, so no jump looks like its end.
        Game wide = new Game(plane(3000, 3000, 4));
        wide.x = 1200;
        Game lit = new Game(plane(700, 800, 4));
        lit.animated = true;
        for (Game game : List.of(wide, lit)) {
            AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.NORTH, 150, Duration.ofMillis(300)),
                    Axes.BOTH, 3, null);
            assertTrue(surveyed.found(), surveyed.why());
            assertFalse(surveyed.ended());
            assertTrue(surveyed.views().size() <= 16, surveyed.views().size() + " views");
        }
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
        // Across 0, 150, 300, 450, 600.
        assertEquals(5, surveyed.columns(), surveyed.views().keySet().toString());
        assertEquals(1, surveyed.rows());
        assertTrue(surveyed.back(), "scrolled back to its start");
        assertEquals(0, game.x, "back at its left edge");
        assertTrue(game.scrolls <= 14, "to the end and back, not its most each way: " + game.scrolls);
    }

    /**
     * An area surveyed again keeps the box it has (2026-12-09): at night Home's top bar changes at each look, and a box
     * measured anew from what moved took it in.
     */
    @Test
    void anAreaSurveyedAgainKeepsItsBox() {
        assertKeepsItsBox();
    }

    /** An area left part way along is scrolled back to its start first, so no view before it is lost (2026-12-09). */
    @Test
    void anAreaLeftMidwayIsSurveyedFromItsStart() {
        Game game = new Game(plane(3 * W, H - TOP, 7));
        game.x = 300;
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.WEST, 150, Duration.ofMillis(300)),
                Axes.HORIZONTAL, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        // Across 0, 150, 300, 450, 600: as from the left edge.
        assertEquals(5, surveyed.columns(), surveyed.views().keySet().toString());
        assertEquals(0, game.x, "back at its left edge");
    }

    private static void assertKeepsItsBox() {
        Game game = new Game(plane(3 * W, H - TOP, 7));
        game.headerLit = true;
        Rect known = new Rect(0, TOP, W, H - TOP);
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.WEST, 150, Duration.ofMillis(300)),
                Axes.HORIZONTAL, 30, null, known);
        assertTrue(surveyed.found(), surveyed.why());
        assertEquals(known, surveyed.box(), "the box it had, not one taking in the lit header");
        assertEquals(5, surveyed.columns(), surveyed.views().keySet().toString());
    }

    /**
     * Home's island (2026-12-08): its layers move at their own speeds and its box holds the fixed HUD, so the shift
     * reads none after a jump that changed most of the box. Most of the box changed is a move.
     */
    @Test
    void aBoxMostlyChangedMovedThoughItsShiftReadsNone() {
        int[][] still = plane(W, 400, 3);
        int[][] ground = plane(W + 200, 120, 4);
        BufferedImage before = new BufferedImage(W, 400, BufferedImage.TYPE_INT_RGB);
        BufferedImage after = new BufferedImage(W, 400, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < 400; j++) {
            for (int i = 0; i < W; i++) {
                int was = j < 280 ? still[j][i] : ground[j - 280][i + 200];
                int now = j < 280 ? still[j][i] : ground[j - 280][i];
                before.setRGB(i, j, was << 16 | was << 8 | was);
                after.setRGB(i, j, now << 16 | now << 8 | now);
            }
        }
        assertTrue(AreaSurvey.moved(before, after, new Rect(0, 0, W, 400), Axes.HORIZONTAL));
        assertFalse(AreaSurvey.moved(before, before, new Rect(0, 0, W, 400), Axes.HORIZONTAL));
    }

    /**
     * A long drag from the box's centre ends off the frame (Home's island, 2026-12-08, 810 px from x 540), so every drag
     * is centred on the box: here one longer than half the frame.
     */
    @Test
    void aJumpIsDraggedInsideTheFrame() {
        Game game = new Game(plane(3 * W, H - TOP, 7));
        AreaSurvey.Surveyed surveyed = AreaSurvey.of(game, Scroll.drag(Order.WEST, W * 3 / 4, Duration.ofMillis(300)),
                Axes.HORIZONTAL, 30, null);
        assertTrue(surveyed.found(), surveyed.why());
        assertEquals(0, game.offFrame, "every drag starts and ends on the frame");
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

    private static Optional<AreaSurvey.Step> step(Game game, List<Rect> off) {
        return AreaSurvey.step(game, game.look().orElseThrow(), new Rect(0, TOP, W, H - TOP), Axes.VERTICAL, off);
    }

    /** A list read part by part (the explore run's): half its box a step, and still at its end. */
    @Test
    void aStepScrollsAListOnUntilItsEnd() {
        Game game = new Game(plane(W, 600, 9));

        assertTrue(step(game, List.of()).orElseThrow().moved());
        assertEquals(170, game.y, "half the box, so each part overlaps the next");
        assertTrue(step(game, List.of()).orElseThrow().moved());
        assertFalse(step(game, List.of()).orElseThrow().moved(), "its end");
        assertEquals(0, game.offFrame);
    }

    /** The box is low, so one notch a step: three would pass over rows that no part then shows. */
    @Test
    void aStepTurnsTheWheelWhereADragMovesNothing() {
        Game game = new Game(plane(W, 500, 9));
        game.wheelOnly = true;

        assertTrue(step(game, List.of()).orElseThrow().moved());
        assertEquals(50, game.y);
        for (int i = 0; i < 9 && step(game, List.of()).orElseThrow().moved(); i++) assertTrue(game.y > 50);
        assertFalse(step(game, List.of()).orElseThrow().moved(), "its end");
    }

    /** A drag that touched down on a button could press it. */
    @Test
    void aStepStartsOnNothingItIsToldToKeepOff() {
        Game game = new Game(plane(W, 600, 9));
        // Every place but a gap on the right.
        Rect off = new Rect(0, TOP, 220, H - TOP);

        assertTrue(step(game, List.of(off)).orElseThrow().moved());
        assertTrue(game.from.x() >= 220, game.from.toString());

        int scrolls = game.scrolls;
        assertTrue(step(game, List.of(new Rect(0, TOP, W, H - TOP))).isEmpty());
        assertEquals(scrolls, game.scrolls, "nothing is dragged with no place to start");
    }
}
