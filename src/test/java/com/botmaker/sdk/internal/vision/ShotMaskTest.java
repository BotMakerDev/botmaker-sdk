// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.sdk.api.vision.ImageFinder;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.MatchResult;
import com.botmaker.sdk.internal.capture.StillSource;
import com.botmaker.shared.opencv.OpenCvNative;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The user's data masked out of an element's shot: a row whose count changed still matches it (2026-11-28). */
class ShotMaskTest {

    /** The row's summary, "1 print service on": the user's, another day "2 print services on". */
    private static final Rectangle COUNT = new Rectangle(200, 0, 190, 60);

    @TempDir
    Path dir;

    @BeforeAll
    static void loadOpenCv() {
        OpenCvNative.ensureLoaded();
    }

    /** Grey blocks of 8 px over {@code box} of {@code image}, so the matcher has shapes to hold. */
    private static void blocks(BufferedImage image, Rectangle box, long seed) {
        Random random = new Random(seed);
        int[][] grey = new int[box.height / 8 + 1][box.width / 8 + 1];
        for (int[] row : grey) for (int i = 0; i < row.length; i++) row[i] = 20 + random.nextInt(216);
        for (int y = 0; y < box.height; y++) {
            for (int x = 0; x < box.width; x++) {
                int v = grey[y / 8][x / 8];
                image.setRGB(box.x + x, box.y + y, v << 16 | v << 8 | v);
            }
        }
    }

    /** A 400 × 60 row: the app's own pixels, then its count drawn from {@code count}. */
    private static BufferedImage row(long count) {
        BufferedImage row = new BufferedImage(400, 60, BufferedImage.TYPE_INT_RGB);
        blocks(row, new Rectangle(0, 0, 400, 60), 1);
        blocks(row, COUNT, count);
        return row;
    }

    /** A 500 × 300 frame showing {@code row} at (50, 100). */
    private static StillSource frame(BufferedImage row) {
        BufferedImage frame = new BufferedImage(500, 300, BufferedImage.TYPE_INT_RGB);
        blocks(frame, new Rectangle(0, 0, 500, 300), 9);
        frame.getGraphics().drawImage(row, 50, 100, null);
        return new StillSource(frame);
    }

    @Test
    void aRowWhoseCountChangedMatchesItsMaskedShotAndNotAnUnmaskedOne() throws IOException {
        BufferedImage saved = row(2);
        Path masked = dir.resolve("printing.png");
        ImageIO.write(ShotMask.greyed(saved, List.of(COUNT)), "png", masked.toFile());
        ImageIO.write(ShotMask.mask(400, 60, List.of(COUNT)), "png",
                dir.resolve(ShotMask.maskOf("printing.png")).toFile());
        Path plain = dir.resolve("plain.png");
        ImageIO.write(saved, "png", plain.toFile());

        StillSource changed = frame(row(3));
        MatchResult found = ImageFinder.bestMatch(new ImageTemplate(masked.toString()), changed);
        assertTrue(found.isFound() && found.confidence() > 0.95, "masked, scored " + found.confidence());
        assertEquals(50, found.topLeft().x());
        assertEquals(100, found.topLeft().y());
        MatchResult unmasked = ImageFinder.bestMatch(new ImageTemplate(plain.toString()), changed);
        assertTrue(unmasked.confidence() < 0.8, "unmasked, scored " + unmasked.confidence());
    }

    @Test
    void aMaskSitsBesideItsShotAndIsNoPictureOfItsOwn() {
        assertEquals("elements/printing.mask.png", ShotMask.maskOf("elements/printing.png"));
        assertTrue(ShotMask.isMask("elements/printing.mask.png"));
        assertEquals(List.of(new Rectangle(10, 0, 20, 30)),
                ShotMask.inShot(new Rectangle(100, 200, 300, 30), List.of(new Rectangle(110, 190, 20, 60),
                        new Rectangle(0, 0, 10, 10))), "moved into the shot, kept to it, one off it dropped");
    }

    @Test
    void aMaskThatKeepsAlmostNothingIsNotKept() {
        assertTrue(ShotMask.leaves(100, 10, List.of(new Rectangle(0, 0, 50, 10))), "half stays compared");
        assertFalse(ShotMask.leaves(100, 10, List.of(new Rectangle(0, 0, 95, 10))), "5% is too little");
        assertFalse(ShotMask.leaves(100, 10, List.of(new Rectangle(0, 0, 95, 10), new Rectangle(0, 0, 95, 10))),
                "overlapping boxes count once, and still leave too little");
        assertTrue(ShotMask.leaves(100, 10, List.of(new Rectangle(0, 0, 60, 10), new Rectangle(0, 0, 60, 10))),
                "overlapping boxes count once");
    }
}
