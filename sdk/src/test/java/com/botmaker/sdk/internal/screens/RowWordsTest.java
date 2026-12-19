// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A ranked press by text: each row's words read beside its copy, and the row the list ranks first. */
class RowWordsTest {

    private static final ImageTemplate PHONE = new ImageTemplate("images/phone.png");

    /** Google's device sheet: three phone icons from the top, each device's name right of its icon. */
    private static final class Sheet implements Reach {
        final BufferedImage frame = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(frame);
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage on) {
            return findAll(picture, on).stream().findFirst();
        }

        @Override
        public List<Rect> findAll(ImageTemplate picture, BufferedImage on) {
            // Found in no order, as the matcher finds them.
            return picture.id().equals(PHONE.id())
                    ? List.of(new Rect(20, 300, 30, 30), new Rect(20, 100, 30, 30), new Rect(20, 200, 30, 30))
                    : List.of();
        }

        @Override
        public List<TextResult> read(BufferedImage image) {
            return List.of(line("Choose a device", 20, 40), line("Pixel 10", 60, 105), line("Galaxy", 60, 205),
                    line("S24", 140, 205), line("iPad", 60, 305));
        }

        private static TextResult line(String text, int x, int y) {
            return new TextResult(text, new Rect(x, y, 70, 20), 90, TextResult.Level.LINE);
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

        @Override
        public void scroll(Point at, int notches) {
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
        }

        @Override
        public long nowMs() {
            return 0;
        }

        @Override
        public void pause(long ms) {
        }
    }

    @Test
    void eachRowSaysTheWordsBesideItsCopyFromTheTop() {
        Sheet sheet = new Sheet();
        Button row = Button.of(PHONE).repeated();
        assertEquals(List.of("Pixel 10", "Galaxy S24", "iPad"), sheet.rowWords(row, sheet.frame),
                "the title above the rows belongs to none; a row's two lines join from the left");
    }

    @Test
    void aListOfWordsOnlyHasALineForEachRowInsideItsArea() {
        Sheet sheet = new Sheet();
        // Measured from the phone found first (20,300 30×30): x 50..290, y 90..330, so the title is outside.
        Button rows = Button.lines(Area.of(PHONE, 1, -7, 8, 8));
        assertEquals(List.of("Pixel 10", "Galaxy", "S24", "iPad"), sheet.rowWords(rows, sheet.frame),
                "each line inside is a row of its own, saying its own words only, from the top");
    }

    @Test
    void aListOfWordsOnlyHasNoRowsWhileItsAnchorIsNotShown() {
        Sheet sheet = new Sheet();
        Button rows = Button.lines(Area.of(new ImageTemplate("images/sheet.png"), 0, 1, 8, 8));
        assertEquals(List.of(), sheet.rowWords(rows, sheet.frame), "a closed sheet shows no row");
    }

    @Test
    void theRowTheListRanksFirstIsTaken() {
        List<String> rows = List.of("Pixel 10", "Galaxy S24", "iPad");
        assertEquals(OptionalInt.of(2), RowWords.first(List.of("iPad", "Pixel 10"), rows),
                "the list's order wins over the sheet's");
        assertEquals(OptionalInt.of(0), RowWords.first(List.of("Old phone", "pixel  10 "), rows),
                "an entry no row says is passed; case and spaces aside");
        assertEquals(OptionalInt.empty(), RowWords.first(List.of("Old phone"), rows), "none listed is shown");
        assertEquals(OptionalInt.empty(), RowWords.first(List.of(), rows), "an empty list ranks none");
    }

    @Test
    void theUserRanksEachRowWithWordsOnce() {
        assertEquals(List.of("Pixel 10", "iPad"), RowWords.choices(List.of("Pixel 10", " ", "iPad", "Pixel 10")));
    }
}
