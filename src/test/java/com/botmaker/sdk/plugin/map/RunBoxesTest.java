// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.observe.RunEvent;
import com.botmaker.sdk.plugin.run.RunMarks;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The marks a watched run leaves on its live frame, scaled onto it. */
class RunBoxesTest {

    private static final RunEvent.Target PHONE = new RunEvent.Target("Pixel 10", 0, 0, 1080, 2400);

    @Test
    void scalesToFrame() {
        RunBoxes boxes = new RunBoxes();
        boxes.add(new RunEvent.Match(PHONE, null, new RunEvent.Rect(100, 200, 80, 40), 0.93, true), 0);

        List<RunBoxes.Box> drawn = boxes.at(0, 540, 1200);

        assertEquals(1, drawn.size());
        RunBoxes.Box box = drawn.getFirst();
        assertEquals(RunMarks.Kind.FOUND, box.kind());
        assertEquals(List.of(50.0, 100.0, 40.0, 20.0), List.of(box.x(), box.y(), box.width(), box.height()));
        assertEquals("93%", box.label());
    }

    @Test
    void notFoundNotDrawn() {
        RunBoxes boxes = new RunBoxes();
        boxes.add(new RunEvent.Match(PHONE, null, null, 0.4, false), 0);
        boxes.add(new RunEvent.Device("Pixel 10 copy 1"), 0);

        assertTrue(boxes.at(0, 540, 1200).isEmpty());
    }

    /** An area read is a box of its own kind, a scroll or a drag a line from its start by its way, both scaled. */
    @Test
    void readsAndSwipesAreMarked() {
        RunBoxes boxes = new RunBoxes();
        boxes.add(new RunEvent.Region(PHONE, new RunEvent.Rect(100, 200, 300, 40)), 0);
        boxes.add(new RunEvent.Swipe(PHONE, 540, 1800, 540, 600, 300), 0);

        List<RunBoxes.Box> at = boxes.at(0, 540, 1200);

        assertEquals(RunMarks.Kind.READ, at.get(0).kind());
        assertEquals(List.of(50.0, 100.0, 150.0, 20.0),
                List.of(at.get(0).x(), at.get(0).y(), at.get(0).width(), at.get(0).height()));
        assertEquals(RunMarks.Kind.SWIPE, at.get(1).kind());
        assertEquals(List.of(270.0, 900.0, 0.0, -600.0),
                List.of(at.get(1).x(), at.get(1).y(), at.get(1).width(), at.get(1).height()));
    }

    /** A mark fades out over the overlay's time, and is gone after it. */
    @Test
    void fadesThenGoes() {
        RunBoxes boxes = new RunBoxes();
        boxes.add(new RunEvent.Click(PHONE, 540, 1200, 1), 0);

        assertEquals(0.5, boxes.at(RunMarks.FADE_MILLIS / 2, 1080, 2400).getFirst().opacity(), 1e-9);
        assertTrue(boxes.at(RunMarks.FADE_MILLIS, 1080, 2400).isEmpty());
    }
}
