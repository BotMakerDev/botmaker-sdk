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
}
