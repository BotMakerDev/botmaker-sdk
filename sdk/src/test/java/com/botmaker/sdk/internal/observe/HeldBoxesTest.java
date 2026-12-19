// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.observe;

import com.botmaker.sdk.api.geometry.Rect;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Which of a run's boxes still show what they were told on. */
class HeldBoxesTest {

    private static final Rect BOX = new Rect(20, 20, 80, 24);

    @Test
    void theSameContentDimmedStays() {
        HeldBoxes boxes = new HeldBoxes();
        boxes.hold(bars(Color.WHITE, Color.BLACK, 10), BOX);

        assertEquals(List.of(), boxes.goneOn(bars(Color.WHITE, Color.BLACK, 10)));
        assertEquals(List.of(), boxes.goneOn(bars(Color.WHITE, new Color(190, 190, 190), 10)), "greyed");
        assertEquals(List.of(), boxes.goneOn(bars(new Color(90, 90, 90), Color.BLACK, 10)), "behind a dialog");
    }

    @Test
    void otherContentOrNoneIsGoneOnce() {
        HeldBoxes boxes = new HeldBoxes();
        boxes.hold(bars(Color.WHITE, Color.BLACK, 10), BOX);
        assertEquals(List.of(BOX), boxes.goneOn(bars(Color.WHITE, Color.BLACK, 17)));
        assertEquals(List.of(), boxes.goneOn(bars(Color.WHITE, Color.BLACK, 17)), "told once");

        boxes.hold(bars(Color.WHITE, Color.BLACK, 10), BOX);
        assertEquals(List.of(BOX), boxes.goneOn(bars(Color.WHITE, Color.WHITE, 10)), "an empty page");
    }

    @Test
    void aFlatBoxIsGoneOnceSomethingShowsInIt() {
        HeldBoxes boxes = new HeldBoxes();
        boxes.hold(bars(Color.WHITE, Color.WHITE, 10), BOX);

        assertEquals(List.of(), boxes.goneOn(bars(Color.LIGHT_GRAY, Color.LIGHT_GRAY, 10)));
        assertEquals(List.of(BOX), boxes.goneOn(bars(Color.WHITE, Color.BLACK, 10)));
    }

    @Test
    void aBoxOffTheFrameIsNotKept() {
        HeldBoxes boxes = new HeldBoxes();
        BufferedImage frame = bars(Color.WHITE, Color.BLACK, 10);
        boxes.hold(frame, new Rect(180, 20, 80, 24));
        assertEquals(List.of(), boxes.goneOn(frame));
    }

    /** A page of upright bars, {@code step} pixels apart: content whose shape the step decides. */
    private static BufferedImage bars(Color page, Color ink, int step) {
        BufferedImage image = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(page);
        g.fillRect(0, 0, 200, 100);
        g.setColor(ink);
        for (int x = 0; x < 200; x += step) g.fillRect(x, 0, step / 2, 100);
        g.dispose();
        return image;
    }
}
