// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.HeldList;
import com.botmaker.sdk.internal.screens.PressGate;
import com.botmaker.sdk.internal.screens.Reach;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the guards are given around a press, whatever finds the button: the text beside the place pressed. */
class LivePlayGuardTest {

    private static final BufferedImage FRAME = new BufferedImage(1000, 1000, BufferedImage.TYPE_INT_RGB);
    private static final ImageTemplate ANCHOR = picture("anchor");
    private static final Rect ANCHOR_AT = new Rect(100, 100, 50, 50);

    /** A game window showing the anchor and {@code lines}; null: its text cannot be read. */
    private static class Sheet implements Reach {

        private final List<TextResult> lines;

        Sheet(List<TextResult> lines) {
            this.lines = lines;
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(FRAME);
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return picture.id().equals(ANCHOR.id()) ? Optional.of(ANCHOR_AT) : Optional.empty();
        }

        @Override
        public List<TextResult> read(BufferedImage image) {
            if (lines == null) throw new TextUnread(new IllegalStateException("no OCR"));
            return lines;
        }

        @Override
        public List<TextResult> readClose(BufferedImage frame, Rect place) {
            return List.of();
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {}

        @Override
        public void keys(Combo combo) {}

        @Override
        public void type(String text, boolean clears, boolean submits) {}

        @Override
        public void scroll(Point at, int notches) {}

        @Override
        public void drag(Point from, Point to, Duration time) {}

        @Override
        public long nowMs() {
            return 0;
        }

        @Override
        public void pause(long ms) {}
    }

    private static TextResult line(String text, int x, int y) {
        return new TextResult(text, new Rect(x, y, 60, 20), 90, TextResult.Level.LINE);
    }

    private static Guards.Kind judged(Input input, Pick pick, TextResult... lines) {
        return judged(new Sheet(List.of(lines)), input, pick);
    }

    private static Guards.Kind judged(Reach reach, Input input, Pick pick) {
        return Guards.with(List.of()).check(input, LivePlay.around(reach, input, pick, null, () -> Foreground.UNKNOWN)).kind();
    }

    @Test
    void aWordsButtonIsJudgedByTheTextBesideItsWords() {
        Button open = Button.of(Caption.of(Words.of("Open"), Area.ofFrame(0, 0, 1, 1))).free();

        assertEquals(Guards.Kind.TEXT, judged(open, null, line("Open", 100, 100), line("€ 4.99", 170, 100)));
        assertEquals(Guards.Kind.NONE, judged(open, null, line("Open", 100, 100), line("€ 4.99", 100, 800)));
    }

    private static Guards.Kind asked(Reach reach, Button button, Rect place) {
        PressGate.Asked asked = new PressGate.Asked("HOME", null, button, null, place, reach.look().orElseThrow(), false);
        return Guards.with(List.of()).check(button, LivePlay.around(reach, asked, null, () -> Foreground.UNKNOWN)).kind();
    }

    /** A walk's press is judged at the place the walk found, else where its words are on the walk's own frame. */
    @Test
    void aWalksPressIsJudgedWhereItLands() {
        Sheet sheet = new Sheet(List.of(line("Open", 100, 100), line("€ 4.99", 170, 100)));
        Button open = Button.of(Caption.of(Words.of("Open"), Area.ofFrame(0, 0, 1, 1))).free();

        assertEquals(Guards.Kind.TEXT, asked(sheet, open, null));
        assertEquals(Guards.Kind.TEXT, asked(sheet, open, new Rect(100, 100, 60, 20)));
        assertEquals(Guards.Kind.NONE, asked(sheet, open, new Rect(100, 800, 60, 20)));
    }

    /** What only the closer read of the button's place sees refuses the press too; failed, it says nothing. */
    @Test
    void aPriceOnlyTheCloserReadSeesRefuses() {
        Rect place = new Rect(300, 300, 200, 80);
        Button open = Button.of(ANCHOR).free();
        assertEquals(Guards.Kind.TEXT, asked(closer(() -> List.of(line("$9.99", 340, 330))), open, place));
        assertEquals(Guards.Kind.NONE, asked(closer(() -> List.of(line("$9.99", 340, 700))), open, place));
        assertEquals(Guards.Kind.TEXT, asked(closer(() -> {
            throw new Reach.TextUnread(new IllegalStateException("no OCR"));
        }), open, place));
    }

    private static Reach closer(Supplier<List<TextResult>> read) {
        return new Sheet(List.of()) {
            @Override
            public List<TextResult> readClose(BufferedImage frame, Rect place) {
                return read.get();
            }
        };
    }

    /** A dark frame with a light block of {@code size} at ({@code x}, {@code y}), as a price drawn there. */
    private static BufferedImage drawn(int x, int y, int size) {
        BufferedImage frame = new BufferedImage(1000, 1000, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = frame.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(x, y, size, size);
        g.dispose();
        return frame;
    }

    private static PressGate.Asked at(Button button, Rect place, BufferedImage frame) {
        return new PressGate.Asked("HOME", null, button, null, place, frame, false);
    }

    /** What is beside a press is compared with what its text was read in, with no text read. */
    @Test
    void whatIsBesideAPressIsComparedWithoutReading() {
        Button open = Button.of(ANCHOR).free();
        Rect place = new Rect(300, 300, 400, 200);
        BufferedImage empty = new BufferedImage(1000, 1000, BufferedImage.TYPE_INT_RGB);
        Beside read = LivePlay.around(new Sheet(List.of()), at(open, place, empty), null, () -> Foreground.UNKNOWN)
                .beside().orElseThrow();
        Sheet unreadable = new Sheet(null);

        assertFalse(read.differs(LivePlay.beside(unreadable, at(open, place, empty), null).orElseThrow()));
        assertTrue(read.differs(LivePlay.beside(unreadable, at(open, place, drawn(720, 380, 6)), null).orElseThrow()),
                "a price as small as a digit, beside a large button");
        assertFalse(read.differs(LivePlay.beside(unreadable, at(open, place, drawn(20, 900, 60)), null).orElseThrow()),
                "far from it");
        assertTrue(read.differs(LivePlay.beside(unreadable, at(open, new Rect(300, 300, 300, 200), empty), null)
                .orElseThrow()), "another size");
    }

    /** Where words are is itself a text read: with no place given, nothing is compared. */
    @Test
    void wordsWithNoPlaceHaveNoPictureBesideThem() {
        Button open = Button.of(Caption.of(Words.of("Open"), Area.ofFrame(0, 0, 1, 1))).free();

        assertEquals(Optional.empty(), LivePlay.beside(new Sheet(null), at(open, null, FRAME), null));
        assertTrue(LivePlay.beside(new Sheet(null), at(open, new Rect(100, 100, 60, 20), FRAME), null).isPresent());
    }

    @Test
    void aSpotIsJudgedByTheTextBesideItsArea() {
        Button rows = Button.lines(Area.of(ANCHOR, 1, 0, 1, 1)).free();

        assertEquals(Guards.Kind.TEXT, judged(rows, null, line("€ 4.99", 210, 110)));
        assertEquals(Guards.Kind.NONE, judged(rows, null, line("€ 4.99", 100, 800)));
    }

    /** Nothing says where the press lands, so a price anywhere refuses it. */
    @Test
    void aButtonNotPlacedIsJudgedByAllTheText() {
        assertEquals(Guards.Kind.TEXT, judged(click("missing").free(), null, line("€ 4.99", 100, 800)));
        assertEquals(Guards.Kind.NONE, judged(click("missing").free(), null, line("Open", 100, 800)));
    }

    /** The button comes up after the screen: a price elsewhere on it, read before, is not beside the button. */
    @Test
    void aButtonDrawnLateIsJudgedWhereItShows() {
        AtomicInteger looks = new AtomicInteger();
        Reach late = new Sheet(List.of(line("€ 4.99", 100, 800))) {
            @Override
            public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
                return looks.incrementAndGet() < 3 ? Optional.empty() : super.find(picture, frame);
            }
        };

        assertEquals(Guards.Kind.NONE, judged(late, Button.of(ANCHOR).free(), null));
    }

    @Test
    void aFailedReadRefusesAFreePress() {
        Button open = Button.of(Caption.of(Words.of("Open"), Area.ofFrame(0, 0, 1, 1))).free();

        assertEquals(Guards.Kind.TEXT, judged(new Sheet(null), open, null));
        assertEquals(Guards.Kind.TEXT, judged(new Sheet(null), Button.of(ANCHOR).free(), null));
    }

    /** The press lands ten widths from the picture it is measured from: only a price there counts. */
    @Test
    void aButtonBesideAPictureIsJudgedWhereItIsPressed() {
        Button beside = Button.beside(ANCHOR, 10, 0).free();

        assertEquals(Guards.Kind.TEXT, judged(beside, null, line("€ 4.99", 660, 110)));
        assertEquals(Guards.Kind.NONE, judged(beside, null, line("€ 4.99", 160, 110)));
    }

    /** Three cells four widths apart: the way's own cell is judged, each one when all are pressed. */
    @Test
    void aGridIsJudgedAtTheCellPressed() {
        Button cells = Button.of(ANCHOR).grid(Grid.of(1, 3, 4, 0)).free();
        TextResult besideTheThird = line("€ 4.99", 650, 110);

        assertEquals(Guards.Kind.NONE, judged(cells, Pick.cell(1, 2), besideTheThird));
        assertEquals(Guards.Kind.TEXT, judged(cells, Pick.cell(1, 3), besideTheThird));
        assertEquals(Guards.Kind.TEXT, judged(cells, Pick.each(null), besideTheThird));
    }

    /** A button is on the screen when its picture is found; one whose text could not be read is the guards' to say. */
    @Test
    void aButtonShowsWhereItIsFound() {
        assertTrue(LivePlay.shows(new Sheet(List.of()), click(ANCHOR.id())));
        assertFalse(LivePlay.shows(new Sheet(List.of()), click("elsewhere")));
        assertTrue(LivePlay.shows(new Sheet(null), Button.of(Caption.of(Words.of("Shop"), Area.ofFrame(0, 0, 1, 1)))));
    }

    /** A list's member is judged where its list is, as it is pressed: a copy of it elsewhere lets no price through. */
    @Test
    void aListsMemberIsJudgedAlongItsList() {
        ImageTemplate member = ANCHOR.at(new Rect(700, 700, 50, 50));
        Button button = Button.of(member).free();
        HeldList list = new HeldList(Scroll.wheel(1), List.of(member));
        Reach sheet = new Sheet(List.of(line("€ 4.99", 760, 700)));

        assertEquals(Guards.Kind.NONE, judged(sheet, button, null), "the copy outside the list");
        assertEquals(Guards.Kind.TEXT, Guards.with(List.of()).check(button,
                LivePlay.around(sheet, button, null, list, () -> Foreground.UNKNOWN)).kind());
    }
}
