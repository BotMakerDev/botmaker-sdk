// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.plugin.map.PressBox.By;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What tells the box of a press: the map, the edges, the words, else a plain square. */
class PressBoxTest {

    private static final Rect BUTTON = new Rect(400, 300, 200, 60);
    private static final Point ON_IT = new Point(420, 330);
    private static final Function<BufferedImage, List<TextResult>> NO_WORDS = part -> List.of();

    @Test
    void aButtonOfTheMapComesFirstTheSmallestOfTwo() {
        Rect inner = new Rect(410, 310, 60, 40);
        PressBox found = PressBox.of(List.of(new Rect(300, 200, 500, 300), inner), drawn(), ON_IT, part -> {
            throw new AssertionError("nothing to read: the map says it");
        });
        assertEquals(new PressBox(inner, By.MAP, ""), found);
        assertTrue(found.told());
    }

    @Test
    void theEdgesTellAButtonAndTheWordsInItNameIt() {
        PressBox found = PressBox.of(List.of(), drawn(), ON_IT, reads("Shop", new Rect(470, 315, 60, 30), 95));
        assertEquals(By.EDGES, found.by());
        assertTrue(near(BUTTON, found.box()), found.toString());
        assertEquals("Shop", found.words());
        assertTrue(found.told());
    }

    @Test
    void aButtonWithNoWordsIsFoundButNotNamed() {
        PressBox found = PressBox.of(List.of(), drawn(), ON_IT, NO_WORDS);
        assertEquals(By.EDGES, found.by());
        assertFalse(found.told());
    }

    @Test
    void wordsWithNoEdgeAreTheirOwnBox() {
        PressBox found = PressBox.of(List.of(), plain(), new Point(500, 330),
                reads("Settings", new Rect(470, 315, 90, 30), 95));
        assertEquals(new PressBox(new Rect(466, 311, 98, 38), By.WORDS, "Settings"), found);
        assertTrue(found.told());
    }

    @Test
    void nothingThereIsAPlainSquareInsideTheFrame() {
        assertEquals(new PressBox(new Rect(476, 306, 48, 48), By.SQUARE, ""),
                PressBox.of(List.of(), plain(), new Point(500, 330), NO_WORDS));
        PressBox corner = PressBox.of(List.of(), plain(), new Point(2, 2), NO_WORDS);
        assertTrue(corner.box().x() == 0 && corner.box().y() == 0 && !corner.box().empty(), corner.toString());
        assertFalse(corner.told());
    }

    @Test
    void aGuessedOrAHalfWordNamesNothing() {
        assertEquals(By.SQUARE, PressBox.of(List.of(), plain(), new Point(500, 330),
                reads("Settings", new Rect(470, 315, 90, 30), 40)).by(), "OCR guessed");
        // Reading starts 240 left of the point: a line that begins there may begin before it.
        assertEquals(By.SQUARE, PressBox.of(List.of(), plain(), new Point(500, 330),
                reads("ettings", new Rect(260, 315, 300, 30), 95)).by(), "cut by the side of what was read");
    }

    /** As a row of buttons reads: the next one's word is near, and the one after is cut by the side of what is read. */
    @Test
    void theWordsOfAButtonAreItsOwnAndNotItsNeighbours() {
        Function<BufferedImage, List<TextResult>> row = part -> List.of(
                word("Free", 440, 316, 44, 24, part), word("gift", 492, 314, 36, 32, part),
                word("Battle", 566, 315, 60, 26, part), word("Ba", 640, 315, 20, 26, part));
        PressBox found = PressBox.of(List.of(), drawn(), new Point(450, 330), row);
        assertEquals("Free gift", found.words());
        assertTrue(near(BUTTON, found.box()), found.toString());
        assertEquals(new PressBox(new Rect(436, 310, 96, 40), By.WORDS, "Free gift"),
                PressBox.of(List.of(), plain(), new Point(450, 330), row), "with no edge, their box is their own too");
    }

    /** The reader misses a whole word when half of the next button is beside it. */
    @Test
    void aButtonNotReadAmongTheOthersIsReadAlone() {
        PressBox found = PressBox.of(List.of(), drawn(), ON_IT, part -> part.getWidth() == 480 ? List.of()
                : List.of(word("Shop", 470, 315, 60, 30, part)));
        assertEquals(By.EDGES, found.by());
        assertEquals("Shop", found.words());
    }

    private static TextResult word(String said, int x, int y, int width, int height, BufferedImage part) {
        return new TextResult(said, new Rect(x - originX(part), y - originY(part), width, height), 95,
                TextResult.Level.WORD);
    }

    /** A reader that finds {@code words} at {@code at} of the whole frame, on the part around the point it is given. */
    private static Function<BufferedImage, List<TextResult>> reads(String words, Rect at, float sure) {
        return part -> {
            assertTrue(part.getWidth() == 480 && part.getHeight() == 160, "only around the point");
            return List.of(new TextResult(words, at.translate(-originX(part), -originY(part)), sure,
                    TextResult.Level.LINE));
        };
    }

    private static int originX(BufferedImage part) {
        return -part.getRaster().getSampleModelTranslateX();
    }

    private static int originY(BufferedImage part) {
        return -part.getRaster().getSampleModelTranslateY();
    }

    private static boolean near(Rect wanted, Rect found) {
        return found.expand(6).intersection(wanted).equals(wanted) && found.area() <= wanted.expand(6).area();
    }

    private static BufferedImage plain() {
        return new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
    }

    private static BufferedImage drawn() {
        BufferedImage frame = plain();
        Graphics2D g = frame.createGraphics();
        g.setColor(new Color(190, 120, 20));
        g.fillRect(BUTTON.x(), BUTTON.y(), BUTTON.width(), BUTTON.height());
        g.dispose();
        return frame;
    }
}
