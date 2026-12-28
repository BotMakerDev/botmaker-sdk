// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.plugin.pictures.PictureCuts;
import com.botmaker.sdk.plugin.screen.CutShape;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A worker's cut is kept only when a later frame shows it once, where it was cut. */
class LaterFrameTest {

    private static final Rect TITLE = new Rect(40, 30, 60, 24);

    /** A plain frame with the same noisy patch at each of {@code places}. */
    private static BufferedImage frame(long seed, Rect... places) {
        BufferedImage frame = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
        for (Rect at : places) {
            Random noise = new Random(seed);
            for (int y = 0; y < at.height(); y++) {
                for (int x = 0; x < at.width(); x++) frame.setRGB(at.x() + x, at.y() + y, noise.nextInt(0xffffff));
            }
        }
        return frame;
    }

    private static Optional<String> gone(BufferedImage later) {
        BufferedImage saved = frame(1, TITLE);
        return PictureTools.gone(saved, later, PictureCuts.cut(saved, TITLE, CutShape.RECT, List.of()).orElseThrow(),
                0.8);
    }

    @Test
    void aCutStillThereOnceIsKept() {
        assertTrue(gone(frame(1, TITLE)).isEmpty());
    }

    @Test
    void aCutThatMovedOrChangedIsRefused() {
        assertTrue(gone(frame(1, new Rect(200, 200, 60, 24))).orElseThrow().contains("where it was cut"));
        assertTrue(gone(frame(2, TITLE)).orElseThrow().contains("where it was cut"));
    }

    @Test
    void aCutShownTwiceIsRefusedWithItsPlaces() {
        assertTrue(gone(frame(1, TITLE, new Rect(200, 200, 60, 24))).orElseThrow().contains("2 times"));
    }

    private static Optional<String> left(String was, String now, String cut, double differs) {
        return PictureTools.left(Optional.ofNullable(was), Optional.ofNullable(now), Optional.ofNullable(cut), differs,
                String::toLowerCase);
    }

    @Test
    void theGameLeftWhenTheMapNamesAnotherScreenOrTheWholePictureDiffers() {
        assertEquals(Optional.of("outpost"), left(null, "OUTPOST", null, 0.83));
        assertEquals(Optional.of("outpost"), left(null, "OUTPOST", "VICTORY", 0.3));
        assertEquals(Optional.of("home"), left("HOME", "HOME", null, 0.9), "a window over Home closed itself");
        assertTrue(left(null, null, null, 0.9).orElseThrow().contains("the map lacks"));
    }

    /** What moves on a screen that stayed is the cut's fault, whatever is recognised behind it. */
    @Test
    void theGameStayedWhenItsScreenStillShowsOrLittleDiffers() {
        assertTrue(left(null, null, null, 0.17).isEmpty());
        assertTrue(left(null, "HOME", null, 0.17).isEmpty());
        assertTrue(left("HOME", "HOME", null, 0.3).isEmpty());
        assertTrue(left(null, "VICTORY", "VICTORY", 0.9).isEmpty());
    }
}
