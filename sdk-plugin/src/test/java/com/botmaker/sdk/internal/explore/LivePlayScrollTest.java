// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.Reach;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the run's drag of a list starts: on no words, so on no price, and on no input of the map. */
class LivePlayScrollTest {

    private static final Rect LIST = new Rect(0, 100, 300, 400);

    /** A still game: each drag is kept, and nothing moves. */
    private static final class Still implements Reach {
        List<TextResult> texts = List.of();
        boolean unread;
        /** Where every picture is found; null: nowhere. */
        Rect found;
        final List<Point> starts = new ArrayList<>();
        final List<Integer> turns = new ArrayList<>();
        boolean wheels;
        long now;

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(300, 600, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public List<TextResult> read(BufferedImage frame) {
            if (unread) throw new Reach.TextUnread(new IllegalStateException("no text"));
            return texts;
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return Optional.ofNullable(found);
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            throw new AssertionError("a list is never pressed");
        }

        @Override
        public void keys(Combo combo) {}

        @Override
        public void type(String text, boolean clears, boolean submits) {}

        @Override
        public void scroll(Point at, int notches) {
            turns.add(notches);
        }

        @Override
        public boolean wheels() {
            return wheels;
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            starts.add(from);
        }

        @Override
        public long nowMs() {
            return now;
        }

        @Override
        public void pause(long ms) {
            now += ms;
        }
    }

    private static Optional<Boolean> scroll(Still game) {
        return LivePlay.scrollOn(game, Optional.of(MapFixtures.screen(Setup.named("Errands"),
                MapFixtures.click("reward").never("it buys"))), LIST, Axes.VERTICAL);
    }

    private static List<TextResult> words(Rect at) {
        return List.of(new TextResult("25 gems", at, 90, TextResult.Level.LINE));
    }

    @Test
    void aListThatDoesNotMoveIsAtItsEnd() {
        Still game = new Still();
        assertEquals(Optional.of(false), scroll(game));
        assertEquals(1, game.starts.size());
        assertTrue(game.turns.isEmpty(), "a phone has no wheel");
    }

    @Test
    void aListOfAPcGameThatNoDragMovesIsGivenTheWheel() {
        Still game = new Still();
        game.wheels = true;
        assertEquals(Optional.of(false), scroll(game));
        assertEquals(1, game.starts.size(), "the drag first");
        assertEquals(List.of(-3), game.turns);
    }

    @Test
    void theDragStartsOffTheWordsShown() {
        Still game = new Still();
        game.texts = words(new Rect(0, 100, 250, 400));
        scroll(game);
        assertTrue(game.starts.getFirst().x() >= 250, game.starts.toString());

        game.texts = words(LIST);
        assertTrue(scroll(game).isEmpty());
        assertEquals(1, game.starts.size(), "nothing is dragged");
    }

    /** One the run never presses is on the map all the same. */
    @Test
    void theDragStartsOffTheInputsOfTheMap() {
        Still game = new Still();
        game.found = new Rect(0, 100, 250, 400);
        scroll(game);
        assertTrue(game.starts.getFirst().x() >= 250, game.starts.toString());
    }

    @Test
    void nothingIsDraggedWhenTheWordsWereNotRead() {
        Still game = new Still();
        game.unread = true;
        assertTrue(scroll(game).isEmpty());
        assertTrue(game.starts.isEmpty());
    }

    @Test
    void aBoxTooSmallForADragIsNoList() {
        Still game = new Still();
        assertTrue(LivePlay.scrollOn(game, Optional.empty(), new Rect(0, 100, 300, 40), Axes.VERTICAL).isEmpty());
        assertFalse(LivePlay.scrollOn(game, Optional.empty(), LIST, Axes.VERTICAL).isEmpty());
    }
}
