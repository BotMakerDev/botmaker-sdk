// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.geometry.Point;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A wheel's notches on an emulator are swipes of 120 px each that never leave the screen. */
class EmulatorScrollTest {

    @Test
    void aFewNotchesAreOneSwipe() {
        assertEquals(List.of(600), Emulator.swipeEnds(360, 2, 720));
        assertEquals(List.of(120), Emulator.swipeEnds(360, -2, 720));
        assertEquals(List.of(), Emulator.swipeEnds(360, 0, 720));
    }

    @Test
    void whatDoesNotFitIsSwipedAgain() {
        assertEquals(List.of(600, 600), Emulator.swipeEnds(360, 4, 720));
        assertEquals(List.of(0, 0, 0, 240), Emulator.swipeEnds(360, -10, 720));
    }

    @Test
    void aPlaceAtTheEdgeGetsOneShortSwipe() {
        assertEquals(List.of(719), Emulator.swipeEnds(700, 5, 720));
        assertEquals(List.of(0), Emulator.swipeEnds(50, -5, 720));
    }

    @Test
    void anUnknownHeightBoundsTheTopOnly() {
        assertEquals(List.of(960), Emulator.swipeEnds(360, 5, 0));
        assertEquals(List.of(0, 120), Emulator.swipeEnds(360, -5, 0));
    }

    @Test
    void aHeldDragStopsOnItsEndBeforeTheFingerIsLifted() {
        assertEquals("input motionevent DOWN 810 1335; input motionevent MOVE 540 1335; "
                + "input motionevent MOVE 270 1335; sleep 0.05; input motionevent MOVE 270 1335; "
                + "input motionevent UP 270 1335; ", Emulator.heldDrag(new Point(810, 1335), new Point(270, 1335)));
    }
}
