// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A cut that another screen's shot shows near its place is said with the button there and the ready {@code unlike}
 * call: Google's Accept passed for Try again on another page (0.82, 2026-12-02), and the live frame alone never shows
 * that page.
 */
class CrossScreenTwinsTest {

    private static final Size FRAME = new Size(400, 300);
    private static final int SIZE = 40;
    private static final Rect PLACE = new Rect(120, 80, SIZE, SIZE);

    private static BufferedImage noise(int width, int height, long seed) {
        Random random = new Random(seed);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) image.setRGB(x, y, random.nextInt(0xFFFFFF));
        }
        return image;
    }

    private static BufferedImage shotWith(BufferedImage patch, int x, int y) {
        BufferedImage shot = noise(FRAME.width(), FRAME.height(), 11);
        shot.getGraphics().drawImage(patch, x, y, null);
        return shot;
    }

    private static final BufferedImage CUT = noise(SIZE, SIZE, 7);

    @Test
    void aCutMatchingAnotherScreensShotIsSaid() {
        ShotTwins.Other other = new ShotTwins.Other("Try again", shotWith(CUT, 124, 84),
                Map.of("try_again", new Rect(124, 84, SIZE, SIZE)));
        List<String> said = ShotTwins.said(List.of(other), Set.of(), "Home", "accept", CUT, PLACE, FRAME, 0.8);
        assertEquals(1, said.size(), said.toString());
        assertTrue(said.getFirst().contains("try_again on Try again"), said.getFirst());
        assertTrue(said.getFirst().contains("set_input screen Home picture accept unlike [try_again]"),
                said.getFirst());
    }

    @Test
    void aCutOnlyOnItsOwnShotSaysNothing() {
        ShotTwins.Other other = new ShotTwins.Other("Settings", noise(FRAME.width(), FRAME.height(), 3),
                Map.of("gear", PLACE));
        assertTrue(ShotTwins.said(List.of(other), Set.of(), "Home", "accept", CUT, PLACE, FRAME, 0.8).isEmpty());
    }

    @Test
    void aTwinFarFromTheCutsPlaceIsNoTwin() {
        ShotTwins.Other other = new ShotTwins.Other("Try again", shotWith(CUT, 300, 220),
                Map.of("try_again", new Rect(300, 220, SIZE, SIZE)));
        assertTrue(ShotTwins.said(List.of(other), Set.of(), "Home", "accept", CUT, PLACE, FRAME, 0.8).isEmpty(),
                "a run looks near the place first");
    }

    @Test
    void aTwinAlreadyUnlikedIsNotSaidAgain() {
        ShotTwins.Other other = new ShotTwins.Other("Try again", shotWith(CUT, 124, 84),
                Map.of("try_again", new Rect(124, 84, SIZE, SIZE)));
        assertTrue(ShotTwins.said(List.of(other), Set.of("try_again"), "Home", "accept", CUT, PLACE, FRAME, 0.8)
                .isEmpty());
    }

    @Test
    void theSamePictureOnAnotherScreenIsNoTwin() {
        ShotTwins.Other other = new ShotTwins.Other("Shop", shotWith(CUT, 120, 80), Map.of("accept", PLACE));
        assertTrue(ShotTwins.said(List.of(other), Set.of(), "Home", "accept", CUT, PLACE, FRAME, 0.8).isEmpty());
    }

    @Test
    void theSamePictureBesideAnotherButtonIsNoTwin() {
        ShotTwins.Other other = new ShotTwins.Other("Shop", shotWith(CUT, 124, 84),
                Map.of("try_again", new Rect(124, 84, SIZE, SIZE), "accept", new Rect(124, 84, SIZE, SIZE)));
        assertTrue(ShotTwins.said(List.of(other), Set.of(), "Home", "accept", CUT, PLACE, FRAME, 0.8).isEmpty());
    }

    @Test
    void aButtonOfAnotherScreenFoundHereIsFlagged() {
        String flag = ShotTwins.foreign("accept", Set.of("Terms"), Set.of("Try again")).orElseThrow();
        assertTrue(flag.contains("Terms's, not Try again's"), flag);
        assertTrue(flag.contains("set_input screen Terms picture accept unlike ["), flag);
    }

    @Test
    void aButtonOfTheScreenShownIsNoTwin() {
        assertTrue(ShotTwins.foreign("accept", Set.of("Terms", "Home"), Set.of("Home")).isEmpty());
        assertTrue(ShotTwins.foreign("logo", Set.of(), Set.of("Home")).isEmpty(), "no button's picture");
        assertTrue(ShotTwins.foreign("accept", Set.of("Terms"), Set.of()).isEmpty(), "no screen shown");
    }

    @Test
    void aTwinNoButtonNamesIsSaidByItsPlace() {
        ShotTwins.Other other = new ShotTwins.Other("Try again", shotWith(CUT, 124, 84), Map.of());
        List<String> said = ShotTwins.said(List.of(other), Set.of(), "Home", "accept", CUT, PLACE, FRAME, 0.8);
        assertEquals(1, said.size(), said.toString());
        assertTrue(said.getFirst().contains("Try again's shot at 124,84"), said.getFirst());
    }
}
