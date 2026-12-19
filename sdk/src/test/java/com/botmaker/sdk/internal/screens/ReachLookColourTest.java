// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A button's looks that score alike are told apart by colour: a match scores shapes, not brightness, so Google's greyed
 * "Tap Yes" row scored 0.99 on the row shown normal and the run skipped it as greyed (GoogleSignIn, 2026-12-15).
 */
class ReachLookColourTest {

    private static final Rect ROW = new Rect(60, 912, 630, 62);
    private static final ImageTemplate TAP_YES = new ImageTemplate("images/list_tap_yes_choice.png").at(ROW);
    private static final ImageTemplate TAP_YES_GREYED = new ImageTemplate("images/list_tap_yes_choice_greyed.png").at(ROW);
    private static final Button BUTTON = Button.of(TAP_YES).looks(List.of(Look.of(TAP_YES_GREYED, State.DISABLED)));

    /** A frame where each picture scores as given at {@link #ROW}, its colours off by as given; none given: unread. */
    private static final class Frame implements Reach {
        final Map<String, Double> scores = new HashMap<>();
        final Map<String, Double> off = new HashMap<>();

        Frame with(ImageTemplate picture, double score, Double colourOff) {
            scores.put(picture.id(), score);
            if (colourOff != null) off.put(picture.id(), colourOff);
            return this;
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(1080, 1920, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return scores.containsKey(picture.id()) ? Optional.of(ROW) : Optional.empty();
        }

        @Override
        public List<Optional<Found>> findEachScored(List<ImageTemplate> pictures, BufferedImage frame) {
            return pictures.stream().map(p -> Optional.ofNullable(scores.get(p.id())).map(s -> new Found(ROW, s)))
                    .toList();
        }

        @Override
        public OptionalDouble colourOff(ImageTemplate picture, Rect found, BufferedImage frame) {
            Double d = off.get(picture.id());
            return d == null ? OptionalDouble.empty() : OptionalDouble.of(d);
        }

        @Override public void press(Point at, Gesture gesture, Duration hold) {}
        @Override public void keys(Combo combo) {}
        @Override public void type(String text, boolean clears, boolean submits) {}
        @Override public void scroll(Point at, int notches) {}
        @Override public void drag(Point from, Point to, Duration time) {}
        @Override public long nowMs() { return 0; }
        @Override public void pause(long ms) {}
    }

    private static Reach.Seen seen(Frame frame) {
        return frame.seen(BUTTON, frame.look().orElseThrow()).orElseThrow();
    }

    @Test
    void aRowShownNormalIsNotTakenForItsGreyLookThatScoresAlike() {
        Frame frame = new Frame().with(TAP_YES, 1.00, 0.01).with(TAP_YES_GREYED, 0.99, 0.30);
        assertEquals(State.NORMAL, seen(frame).state());
    }

    @Test
    void aRowShownGreyIsGreyWhateverTheScores() {
        Frame frame = new Frame().with(TAP_YES, 1.00, 0.30).with(TAP_YES_GREYED, 0.99, 0.01);
        assertEquals(State.DISABLED, seen(frame).state());
    }

    @Test
    void colourUnreadKeepsTheGreyLookOnATie() {
        Frame frame = new Frame().with(TAP_YES, 1.00, null).with(TAP_YES_GREYED, 0.99, null);
        assertEquals(State.DISABLED, seen(frame).state());
    }

    @Test
    void aLookClearlyBetterIsNotOverruledByColour() {
        Frame frame = new Frame().with(TAP_YES, 0.95, 0.30).with(TAP_YES_GREYED, 0.80, 0.01);
        assertEquals(State.NORMAL, seen(frame).state());
    }

    @Test
    void offMeasuresThePixelsAsCut() {
        BufferedImage cut = new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB);
        BufferedImage frame = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 2; y++) {
            for (int x = 0; x < 4; x++) {
                cut.setRGB(x, y, 0x808080);
                frame.setRGB(10 + x, 5 + y, 0x808080);
            }
        }
        assertEquals(0, ShadeFit.off(cut, 1, frame, new Rect(10, 5, 4, 2)), 1e-9);
        assertTrue(ShadeFit.off(cut, 1, frame, new Rect(0, 0, 4, 2)) > 0.4);
        assertEquals(-1, ShadeFit.off(cut, 1, frame, new Rect(30, 30, 4, 2)));
    }
}
