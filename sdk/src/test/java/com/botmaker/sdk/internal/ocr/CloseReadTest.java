// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.ocr;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.text.TextResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** {@link CloseRead} on buttons drawn as a game's are: a label in one colour on a shaded button of another. */
class CloseReadTest {

    private static final Rect PLACE = new Rect(480, 300, 260, 84);

    @BeforeEach
    void requireTesseract() {
        assumeTrue(tesseractAvailable(), "no system libtesseract on this machine");
    }

    /** As in {@link OcrEngineTest}: a machine without the system library has no OCR to test. */
    private static boolean tesseractAvailable() {
        try {
            Class.forName("net.sourceforge.tess4j.TessAPI");
            return true;
        } catch (Throwable noNative) {
            return false;
        }
    }

    private static BufferedImage frame() {
        BufferedImage frame = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = frame.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(60, 120, 170), 0, 720, new Color(120, 200, 140)));
        g.fillRect(0, 0, 1280, 720);
        g.dispose();
        return frame;
    }

    private static BufferedImage button(BufferedImage frame, Rect at, Color fill, Color ink, String label) {
        Graphics2D g = frame.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0, at.y(), fill, 0, at.y() + at.height(), fill.darker()));
        g.fillRoundRect(at.x(), at.y(), at.width(), at.height(), 18, 18);
        g.setColor(ink);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
        g.drawString(label, at.x() + 40, at.y() + 52);
        g.dispose();
        return frame;
    }

    private static String read(BufferedImage frame) {
        return CloseRead.around(frame, PLACE).stream().map(TextResult::text).collect(Collectors.joining(" | "));
    }

    @Test
    void aLabelOnAColouredButtonIsRead() {
        for (Ink ink : Ink.values()) {
            String read = read(button(frame(), PLACE, ink.fill, ink.ink, "Buy and sell"));
            assertTrue(read.contains("Buy and sell"), ink + " read as: " + read);
        }
    }

    @Test
    void aPriceOnAColouredButtonIsRead() {
        for (Ink ink : Ink.values()) {
            String read = read(button(frame(), PLACE, ink.fill, ink.ink, "$4.99"));
            assertTrue(read.contains("4.99"), ink + " read as: " + read);
        }
    }

    @Test
    void aPriceBesideAnIconIsReadWhereItIs() {
        Rect icon = new Rect(400, 300, 60, 60);
        List<TextResult> read = CloseRead.around(
                button(frame(), new Rect(480, 290, 200, 84), new Color(210, 120, 30), Color.WHITE, "$4.99"), icon);
        TextResult price = read.stream().filter(line -> line.text().contains("4.99")).findFirst().orElseThrow();
        assertEquals(520, price.bounds().x(), 6);
        assertEquals(323, price.bounds().y(), 8);
    }

    @Test
    void whatShowsNoWordsReadsAsNone() {
        assertEquals("", read(frame()));
        assertEquals(List.of(), CloseRead.around(frame(), new Rect(5000, 5000, 10, 10)));
    }

    private enum Ink {
        WHITE_ON_ORANGE(new Color(240, 160, 40), Color.WHITE),
        WHITE_ON_BLUE(new Color(60, 120, 220), Color.WHITE),
        YELLOW_ON_RED(new Color(170, 40, 40), new Color(255, 220, 90)),
        BROWN_ON_GOLD(new Color(250, 220, 90), new Color(80, 45, 20));

        final Color fill;
        final Color ink;

        Ink(Color fill, Color ink) {
            this.fill = fill;
            this.ink = ink;
        }
    }
}
