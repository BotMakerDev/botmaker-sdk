// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A part placed in a scrolling area's content, walked to and pressed on a game that scrolls a plane (2026-11-28). */
class AreaWalkTest {

    private static final int W = 300;
    private static final int H = 400;
    private static final int TOP = 60;
    private static final int TALL = 1200;

    @BeforeAll
    static void loadOpenCv() {
        OpenCvNative.ensureLoaded();
    }

    /** Grey blocks of 8 px, so the matcher and the correlation have shapes to hold. */
    private static BufferedImage plane(int width, int height, long seed) {
        Random random = new Random(seed);
        int[][] blocks = new int[height / 8 + 1][width / 8 + 1];
        for (int[] row : blocks) for (int i = 0; i < row.length; i++) row[i] = 20 + random.nextInt(216);
        BufferedImage plane = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                int v = blocks[j / 8][i / 8];
                plane.setRGB(i, j, v << 16 | v << 8 | v);
            }
        }
        return plane;
    }

    /**
     * A game: a header above {@link #TOP}, under it the box showing the content from the view's place. The wheel moves
     * the view 50 px a notch, a drag by its length, both stopped at the content's edges. It finds a picture as a run
     * does.
     */
    private static final class Game implements Reach {
        final BufferedImage header = plane(W, TOP, 1);
        final BufferedImage content;
        final List<Point> pressed = new ArrayList<>();
        int y;
        long now;

        Game(BufferedImage content) {
            this.content = content;
        }

        @Override
        public Optional<BufferedImage> look() {
            BufferedImage frame = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            frame.getGraphics().drawImage(header, 0, 0, null);
            frame.getGraphics().drawImage(content.getSubimage(0, y, W, H - TOP), 0, TOP, null);
            return Optional.of(frame);
        }

        @Override
        public Optional<BufferedImage> content(Scrolling area) {
            return Optional.of(content);
        }

        private void move(int dy) {
            y = Math.max(0, Math.min(content.getHeight() - (H - TOP), y + dy));
        }

        @Override
        public void scroll(Point at, int notches) {
            move(-notches * 50);
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            move(from.y() - to.y());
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
            MatchResult best = ImageFinder.bestMatch(picture, new StillSource(frame));
            return best.isFound() && best.confidence() >= 0.9 ? Optional.of(best.rect()) : Optional.empty();
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            pressed.add(at);
        }

        @Override
        public void keys(Combo combo) {
        }

        @Override
        public void type(String text, boolean clears, boolean submits) {
        }
    }

    private static Scrolling list(Scroll scroll) {
        return Scrolling.of(Area.ofFrame(0, TOP / (double) H, 1, (H - TOP) / (double) H), scroll)
                .content("screens/SETTINGS@list.png").tall(TALL / (double) (H - TOP));
    }

    /** The place of the content's pixel {@code x}, {@code y} in boxes of the list's box. */
    private static Inside at(Scrolling list, int x, int y) {
        return Inside.of(Element.byId("row"), x / (double) W, y / (double) (H - TOP));
    }

    @Test
    void aPartThreeBoxesDownIsScrolledToAndBack() {
        Game game = new Game(plane(W, TALL, 2));
        Scrolling list = list(Scroll.wheel(-3));
        BufferedImage walked = AreaWalk.to(game, list, at(list, 150, 1100), game.look().orElseThrow(), game.content)
                .orElseThrow();
        int shown = 1100 - game.y;
        assertTrue(shown >= 51 && shown <= 289, "the place shows inside the box's margins: " + shown);
        assertEquals(game.look().orElseThrow().getRGB(150, TOP + shown), walked.getRGB(150, TOP + shown),
                "the frame it answers is the game as it now stands");
        AreaWalk.to(game, list, at(list, 150, 40), walked, game.content).orElseThrow();
        assertEquals(0, game.y, "back at the top");
    }

    @Test
    void aDraggedAreaIsWalkedByTheDistance() {
        Game game = new Game(plane(W, TALL, 3));
        Scrolling list = list(Scroll.drag(Order.NORTH, 250, Duration.ofMillis(300)));
        AreaWalk.to(game, list, at(list, 150, 700), game.look().orElseThrow(), game.content).orElseThrow();
        int shown = 700 - game.y;
        assertTrue(shown >= 51 && shown <= 289, "the place shows inside the box's margins: " + shown);
    }

    @Test
    void aButtonInTheAreaIsWalkedToAndPressedWhereItShows() {
        Game game = new Game(plane(W, TALL, 4));
        Scrolling list = list(Scroll.wheel(-3));
        BufferedImage row = Images.cut(game.content, new Rect(100, 980, 100, 40));
        ImageTemplate picture = ImageTemplate.of("about", row);
        Inside place = at(list, 150, 1000);
        Scrolling placing = list.places(List.of(Inside.of(picture, place.across(), place.down())));
        Button about = Button.of(picture);
        // A way through an edge names the first copy when it names none: that is the button itself.
        assertTrue(game.perform(about, null, placing, Pick.first(), game.look().orElseThrow()),
                "pressed once it showed");
        assertEquals(1, game.pressed.size());
        Point pressed = game.pressed.getFirst();
        assertEquals(150, pressed.x(), 2);
        assertEquals(TOP + 1000 - game.y, pressed.y(), 2);
    }

    @Test
    void aPlacePastTheEndIsNotReached() {
        Game game = new Game(plane(W, TALL, 5));
        Scrolling list = list(Scroll.wheel(-3));
        assertTrue(AreaWalk.to(game, list, at(list, 150, 5000), game.look().orElseThrow(), game.content).isEmpty(),
                "past the content the survey saw");
        assertEquals(0, game.y, "and nothing scrolled");
    }

    @Test
    void aPlaceTheLastScrollBringsIsReached() {
        Game game = new Game(plane(W, TALL, 6));
        Scrolling list = list(Scroll.wheel(-3).most(1));
        assertTrue(AreaWalk.to(game, list, at(list, 150, 520), game.look().orElseThrow(), game.content).isPresent(),
                "two scrolls, the second showing it");
        assertEquals(300, game.y);
    }

    @Test
    void aBoxNotAtTheSizeItWasSurveyedAtIsNotWalked() {
        Game game = new Game(plane(W, TALL, 7));
        Scrolling resized = list(Scroll.wheel(-3)).tall(TALL / 300.0);
        assertTrue(AreaWalk.to(game, resized, at(resized, 150, 1000), game.look().orElseThrow(), game.content)
                .isEmpty(), "its content is in another size's pixels");
        assertEquals(0, game.y, "and nothing scrolled");
    }

    @Test
    void oneWayIsMovedAtATimeByAtMostItsLength() {
        assertEquals(0, AreaWalk.need(10, 3, 600, 2000), "3 px off the top: it shows, and 3 px would not scroll");
        assertEquals(-3, AreaWalk.step(Scroll.wheel(-3), 0, 400).notches());
        assertEquals(3, AreaWalk.step(Scroll.wheel(-3), 0, -400).notches());
        Scroll drag = Scroll.drag(Order.NORTH, 250, Duration.ofMillis(300));
        assertEquals(Order.SOUTH, AreaWalk.step(drag, 0, -100).drag());
        assertEquals(100, AreaWalk.step(drag, 0, -100).px());
        assertEquals(Order.WEST, AreaWalk.step(drag, 600, 40).drag());
        assertEquals(250, AreaWalk.step(drag, 600, 40).px());
        assertEquals(0, AreaWalk.need(150, 0, 340, 1200), "inside its margins");
        assertEquals(1100 - 170, AreaWalk.need(1100, 0, 340, 3000), "its middle brought to the place");
        assertEquals(1200 - 340, AreaWalk.need(1100, 0, 340, 1200), "no further than the content's end lets it");
        assertEquals(1200 - 340 - 100, AreaWalk.need(1190, 100, 340, 1200), "no further than the content's end");
        assertEquals(0, AreaWalk.need(20, 0, 340, 1200), "at the top already: as near as it gets");
    }
}
