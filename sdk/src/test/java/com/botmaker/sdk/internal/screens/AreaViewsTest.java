// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.sdk.internal.vision.Images;
import com.botmaker.shared.opencv.OpenCvNative;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The walk of an area surveyed as views: jumps, then recognises the view it landed on (2026-12-08). */
class AreaViewsTest {

    private static final int W = 300;
    private static final int H = 400;
    private static final int TOP = 60;
    /** A jump: half the box, as the survey took the views. */
    private static final int JUMP = W / 2;
    private static final Rect BOX = new Rect(0, TOP, W, H - TOP);
    private static final Scrolling AREA = Scrolling.of(Area.ofFrame(0, 0.15, 1, 0.85),
            Scroll.drag(Order.WEST, 200, Duration.ofMillis(300))).axes(Axes.HORIZONTAL).views("screens/HOME@island")
            .columns(4).rows(1);
    private static final ImageTemplate PART = new ImageTemplate("images/portal.png");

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
     * A game: a header above {@link #TOP}, under it the box showing a plane four views wide from the view's place. A
     * drag moves the view by its length, stopped at the plane's edges; flinging, every second drag moves twice as far.
     */
    private static final class Game implements Reach {
        final int[][] header = plane(W, TOP, 1);
        final int[][] content;
        int x;

        Game() {
            this(W + 3 * JUMP);
        }

        Game(int wide) {
            content = plane(wide, H - TOP, 2);
        }

        int end() {
            return content[0].length - W;
        }
        int drags;
        long now;
        boolean flings;
        /** Every drag goes 30 px further than asked, as Home's island coasts. */
        boolean drifts;
        boolean covered;
        boolean animated;
        int looks;
        /** The picture {@link #find} really looks for; every other is not found. */
        ImageTemplate sought;
        /** What {@link #views(Scrolling)} answers, as a survey saved them. */
        Map<AreaSurvey.View, BufferedImage> surveyed = Map.of();
        Point pressed;

        @Override
        public Optional<BufferedImage> look() {
            BufferedImage frame = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            for (int j = 0; j < H; j++) {
                for (int i = 0; i < W; i++) {
                    int v = j < TOP ? header[j][i] : covered ? 128 : content[j - TOP][x + i];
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
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            drags++;
            int dx = from.x() - to.x();
            if (flings && drags % 2 == 0) dx *= 2;
            if (drifts) dx += Integer.signum(dx) * 30;
            x = Math.max(0, Math.min(content[0].length - W, x + dx));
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
            if (picture != sought) return Optional.empty();
            MatchResult match = ImageFinder.bestMatch(picture, new StillSource(frame));
            return match.isFound() && match.confidence() >= 0.9 ? Optional.of(match.rect()) : Optional.empty();
        }

        @Override
        public Map<AreaSurvey.View, BufferedImage> views(Scrolling area) {
            return surveyed;
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            pressed = at;
        }

        @Override
        public void keys(Combo combo) {
        }

        @Override
        public void type(String text, boolean clears, boolean submits) {
        }
    }

    /** The four views the survey took: the box at each jump. */
    private static Map<AreaSurvey.View, BufferedImage> views(Game game) {
        return views(game, 0, JUMP, 2 * JUMP, 3 * JUMP);
    }

    /** The views the survey took, the box with the view at each of {@code xs}, in order. */
    private static Map<AreaSurvey.View, BufferedImage> views(Game game, int... xs) {
        Map<AreaSurvey.View, BufferedImage> views = new LinkedHashMap<>();
        int was = game.x;
        for (int c = 0; c < xs.length; c++) {
            game.x = xs[c];
            views.put(new AreaSurvey.View(c, 0), Images.cut(game.look().orElseThrow(), BOX));
        }
        game.x = was;
        return views;
    }

    /** Back from the end view, which the survey took short of a whole jump where the area stopped. */
    @Test
    void aJumpBackFromTheShortEndViewStillLandsOnAView() {
        Game game = new Game(W + 2 * JUMP + 100);
        Map<AreaSurvey.View, BufferedImage> views = views(game, 0, JUMP, 2 * JUMP, game.end());
        game.x = game.end();
        Optional<BufferedImage> now = AreaViews.to(game, AREA, in(1), game.look().orElseThrow(), views);
        assertTrue(now.isPresent());
        assertEquals(Optional.of(new AreaSurvey.View(1, 0)), AreaViews.which(now.get(), BOX, views));
    }

    @Test
    void aViewWithNoPictureIsNotJumpedToBlind() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game);
        views.remove(new AreaSurvey.View(3, 0));
        assertTrue(AreaViews.to(game, AREA, in(3), game.look().orElseThrow(), views).isEmpty());
        assertEquals(0, game.drags);
    }

    /** A list dragged east (its start at the right) numbers its views by that drag: the walk jumps the same way. */
    @Test
    void aListJumpsAlongItsOwnScroll() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game, game.end(), game.end() - JUMP, game.end() - 2 * JUMP,
                0);
        game.x = game.end();
        Scrolling eastward = Scrolling.of(Area.ofFrame(0, 0.15, 1, 0.85),
                Scroll.drag(Order.EAST, 200, Duration.ofMillis(300))).axes(Axes.HORIZONTAL)
                .views("screens/HOME@island").columns(4).rows(1);
        Optional<BufferedImage> now = AreaViews.to(game, eastward, in(2), game.look().orElseThrow(), views);
        assertTrue(now.isPresent());
        assertEquals(game.end() - 2 * JUMP, game.x);
        assertEquals(2, game.drags);
    }

    private static Inside in(int column) {
        return Inside.of(PART, 0.5, 0.5, 0.1, 0.1).column(column).row(0);
    }

    @Test
    void aPartInAFarViewIsReachedByJumps() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game);
        Optional<BufferedImage> now = AreaViews.to(game, AREA, in(3), game.look().orElseThrow(), views);
        assertTrue(now.isPresent());
        assertEquals(Optional.of(new AreaSurvey.View(3, 0)), AreaViews.which(now.get(), BOX, views));
        assertEquals(3, game.drags);
    }

    @Test
    void aFlingThatOvershootsIsCaughtByRecognition() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game);
        game.flings = true;
        // One view, then a fling two further: past view 2, and back.
        Optional<BufferedImage> now = AreaViews.to(game, AREA, in(2), game.look().orElseThrow(), views);
        assertTrue(now.isPresent());
        assertEquals(Optional.of(new AreaSurvey.View(2, 0)), AreaViews.which(now.get(), BOX, views));
        assertEquals(2 * JUMP, game.x);
    }

    @Test
    void nothingRecognisedGivesUp() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game);
        game.covered = true;
        assertTrue(AreaViews.to(game, AREA, in(3), game.look().orElseThrow(), views).isEmpty());
        assertTrue(game.drags <= 1, "jumped " + game.drags + " times blind");
    }

    @Test
    void aPartInTheShownViewNeedsNoJump() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game);
        game.x = JUMP;
        BufferedImage frame = game.look().orElseThrow();
        assertEquals(Optional.of(frame), AreaViews.to(game, AREA, in(1), frame, views));
        assertEquals(0, game.drags);
    }

    /**
     * A view a little off where the survey took it (Home's island drifts with its sky, 2026-12-08): the box's centre
     * crop is searched inside each view, so a 30 px shift is still that view.
     */
    @Test
    void aViewThirtyPixelsOffIsStillRecognised() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game);
        game.x = 2 * JUMP + 30;
        assertEquals(Optional.of(new AreaSurvey.View(2, 0)), AreaViews.which(game.look().orElseThrow(), BOX, views));
        game.x = JUMP - 30;
        assertEquals(Optional.of(new AreaSurvey.View(1, 0)), AreaViews.which(game.look().orElseThrow(), BOX, views));
    }

    /** A walk whose every jump lands 30 px long still reaches its view, drift adding up over the jumps. */
    @Test
    void aWalkThatDriftsEachJumpStillLands() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game);
        game.drifts = true;
        Optional<BufferedImage> now = AreaViews.to(game, AREA, in(2), game.look().orElseThrow(), views);
        assertTrue(now.isPresent());
        assertEquals(2 * JUMP + 60, game.x);
        assertEquals(2, game.drags);
    }

    /**
     * A button placed in view 2 but drawn 40 px off its place's rectangle: the walk jumps by view, never by the
     * rectangle, and the press goes where the button is found on the frame it landed on.
     */
    @Test
    void aPlacedButtonIsFoundAwayFromItsRectangle() {
        Game game = new Game();
        int side = 30;
        // In view 2 (content 300..600) only: the box's centre there is content x 450, the button 40 px right of it.
        int left = 2 * JUMP + W / 2 + 40;
        int top = (H - TOP) / 2 - side / 2;
        BufferedImage cut = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < side; j++) {
            for (int i = 0; i < side; i++) {
                int v = i == j || i == side - 1 - j || i < 2 || j < 2 || i >= side - 2 || j >= side - 2 ? 0 : 255;
                game.content[top + j][left + i] = v;
                cut.setRGB(i, j, v << 16 | v << 8 | v);
            }
        }
        game.surveyed = views(game);
        ImageTemplate picture = ImageTemplate.of("chest", cut);
        game.sought = picture;
        try {
            Button button = Button.of(picture);
            Scrolling area = AREA.places(List.of(Inside.of(picture, 0.5, 0.5, 0.1, 0.1).column(2).row(0)));
            assertTrue(game.perform(button, null, area, null, game.look().orElseThrow()));
            assertEquals(2 * JUMP, game.x);
            assertEquals(2, game.drags);
            assertEquals(new Point(W / 2 + 40 + side / 2, TOP + top + side / 2), game.pressed);
        } finally {
            picture.close();
        }
    }

    @Test
    void anAnimatedPatchStillRecognisesItsView() {
        Game game = new Game();
        Map<AreaSurvey.View, BufferedImage> views = views(game);
        game.animated = true;
        Optional<BufferedImage> now = AreaViews.to(game, AREA, in(2), game.look().orElseThrow(), views);
        assertTrue(now.isPresent());
        assertEquals(2 * JUMP, game.x);
        assertEquals(2, game.drags);
    }
}
