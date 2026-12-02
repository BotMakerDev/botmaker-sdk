// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A button's look-alikes that are other buttons ({@link Button#unlike}): judged at the spot the button matched, a spot
 * the twin scores as well as the button there, within the compare margin, is not the button (Google's Accept passed
 * for Try again at 0.82, 2026-12-02).
 */
class ReachUnlikeTest {

    private static final Rect A = new Rect(100, 1700, 300, 80);
    private static final Rect B = new Rect(100, 400, 300, 80);
    private static final ImageTemplate ACCEPT = new ImageTemplate("images/accept.png").at(A);
    private static final ImageTemplate TRY_AGAIN = new ImageTemplate("images/try_again.png").at(A);

    /** A frame where each picture matches at its places with its scores, every score clearing the confidence. */
    private static final class Scores implements Reach {
        final Map<String, List<Found>> at = new HashMap<>();

        Scores with(ImageTemplate picture, Rect place, double score) {
            at.computeIfAbsent(picture.id(), id -> new ArrayList<>()).add(new Found(place, score));
            return this;
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(1080, 1920, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return best(picture).map(Found::place);
        }

        private Optional<Found> best(ImageTemplate picture) {
            return at.getOrDefault(picture.id(), List.of()).stream().max(Comparator.comparingDouble(Found::score));
        }

        @Override
        public List<Optional<Found>> findEachScored(List<ImageTemplate> pictures, BufferedImage frame) {
            return pictures.stream().map(this::best).toList();
        }

        @Override
        public List<Found> findAllScored(ImageTemplate picture, BufferedImage frame) {
            return at.getOrDefault(picture.id(), List.of());
        }

        @Override
        public List<Rect> findAll(ImageTemplate picture, BufferedImage frame) {
            return findAllScored(picture, frame).stream().map(Found::place).toList();
        }

        @Override
        public Optional<Found> findWithinScored(ImageTemplate picture, Rect area, BufferedImage frame) {
            return at.getOrDefault(picture.id(), List.of()).stream().filter(f -> area.contains(f.place().center()))
                    .max(Comparator.comparingDouble(Found::score));
        }

        @Override
        public double compareMargin() {
            return 0.05;
        }

        @Override public void press(Point at, Gesture gesture, Duration hold) {}
        @Override public void keys(Combo combo) {}
        @Override public void type(String text, boolean clears, boolean submits) {}
        @Override public void scroll(Point at, int notches) {}
        @Override public void drag(Point from, Point to, Duration time) {}
        @Override public long nowMs() { return 0; }
        @Override public void pause(long ms) {}
    }

    private static Optional<Reach.Seen> seen(Button button, Scores frame) {
        return frame.seen(button, frame.look().orElseThrow());
    }

    @Test
    void aSpotTheTwinOutscoresIsNotTheButton() {
        Scores frame = new Scores().with(ACCEPT, A, 0.82).with(TRY_AGAIN, A, 1.00);
        assertTrue(seen(Button.of(ACCEPT), frame).isPresent(), "without unlike the twin passes for the button");
        assertTrue(seen(Button.of(ACCEPT).unlike(List.of(TRY_AGAIN)), frame).isEmpty());
    }

    @Test
    void aTwinElsewhereLeavesTheButtonsOwnSpot() {
        Scores frame = new Scores().with(ACCEPT, A, 0.95).with(TRY_AGAIN, B, 1.00);
        assertEquals(A, seen(Button.of(ACCEPT).unlike(List.of(TRY_AGAIN)), frame).orElseThrow().place());
    }

    @Test
    void aTwinWithinTheMarginStillWins() {
        Scores frame = new Scores().with(ACCEPT, A, 0.90).with(TRY_AGAIN, A, 0.88);
        assertTrue(seen(Button.of(ACCEPT).unlike(List.of(TRY_AGAIN)), frame).isEmpty());
    }

    @Test
    void theButtonClearOfTheMarginIsSeen() {
        Scores frame = new Scores().with(ACCEPT, A, 0.98).with(TRY_AGAIN, A, 0.90);
        assertTrue(seen(Button.of(ACCEPT).unlike(List.of(TRY_AGAIN)), frame).isPresent());
    }

    @Test
    void eachCopyOfARepeatedButtonIsJudgedOnItsSpot() {
        Scores frame = new Scores().with(ACCEPT, A, 0.85).with(TRY_AGAIN, A, 1.00).with(ACCEPT, B, 0.97);
        List<Reach.Seen> copies = frame.copies(Button.of(ACCEPT).repeated().unlike(List.of(TRY_AGAIN)), null, Order.NORTH,
                frame.look().orElseThrow());
        assertEquals(List.of(B), copies.stream().map(Reach.Seen::place).toList());
    }

    @Test
    void unlikeAddsNoLook() {
        Button button = Button.of(ACCEPT).unlike(List.of(TRY_AGAIN));
        assertEquals(List.of(ACCEPT), button.allLooks().stream().map(Look::picture).toList());
        assertEquals(List.of(TRY_AGAIN), button.unlike());
    }

    @Test
    void itsOwnPictureIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> Button.of(ACCEPT).unlike(List.of(ACCEPT)));
    }

    @Test
    void aLookOrKeptLookAddedAfterIsRefusedToo() {
        Button button = Button.of(ACCEPT).unlike(List.of(TRY_AGAIN));
        assertThrows(IllegalArgumentException.class,
                () -> button.looks(List.of(Look.of(TRY_AGAIN, State.DISABLED))));
        assertThrows(IllegalArgumentException.class, () -> button.keeps(TRY_AGAIN));
    }

    @Test
    void unlikeIsKeptThroughOtherLinks() {
        Button button = Button.of(ACCEPT).unlike(List.of(TRY_AGAIN)).repeated().marking();
        assertEquals(List.of(TRY_AGAIN), button.unlike());
    }
}
