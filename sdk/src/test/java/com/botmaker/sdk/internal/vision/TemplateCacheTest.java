// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.shared.opencv.OpenCvNative;
import com.botmaker.shared.opencv.OpencvManager;
import com.botmaker.shared.opencv.RawMatch;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Scalar;
import org.opencv.imgcodecs.Imgcodecs;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TemplateCacheTest {

    @BeforeAll
    static void loadOpenCv() {
        OpenCvNative.ensureLoaded();
    }

    private static Path png(Path dir, String name, int width, int height) throws IOException {
        Path file = dir.resolve(name);
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        return file;
    }

    private static Mat load(Path dir, String path) {
        return TemplateCache.load(path, dir, TemplateCacheTest.class.getClassLoader());
    }

    @Test
    void aPictureIsDecodedOnceAndEachCallerOwnsItsCopy(@TempDir Path dir) throws IOException {
        Path file = png(dir, "ore.png", 6, 4);

        Mat first = load(dir, "ore.png");
        first.release();
        // Same size, same modified time, no longer an image: only a read would notice.
        FileTime modified = Files.getLastModifiedTime(file);
        Files.write(file, new byte[(int) Files.size(file)]);
        Files.setLastModifiedTime(file, modified);
        Mat second = load(dir, "ore.png");

        assertFalse(second.empty(), "releasing one copy leaves the kept pixels whole");
        assertEquals(6, second.cols());
        second.release();
    }

    @Test
    void aFileChangedOnDiskIsReadAgain(@TempDir Path dir) throws IOException {
        Path file = png(dir, "ore.png", 6, 4);
        load(dir, "ore.png").release();

        png(dir, "ore.png", 9, 5);
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2000));
        Mat changed = load(dir, "ore.png");

        assertEquals(9, changed.cols());
        changed.release();
    }

    /** A PNG of 16 bits a channel, as some design tools write, is matched on an 8-bit frame like any other. */
    @Test
    void aPictureOf16BitsIsFound(@TempDir Path dir) {
        Mat cut = new Mat(24, 32, CvType.CV_8UC3);
        Core.randu(cut, 0, 256);
        Mat deep = new Mat();
        cut.convertTo(deep, CvType.CV_16U, 257);
        assertTrue(Imgcodecs.imwrite(dir.resolve("deep.png").toString(), deep));
        Mat frame = new Mat(120, 160, CvType.CV_8UC3, new Scalar(40, 80, 120));
        cut.copyTo(frame.submat(50, 74, 70, 102));

        Mat loaded = load(dir, "deep.png");

        assertEquals(CvType.CV_8UC3, loaded.type());
        assertEquals(0, Core.norm(cut, loaded, Core.NORM_INF), "each channel as it was in 8 bits");
        RawMatch found = OpencvManager.findBestMatch(loaded, frame, false, 0.9);
        assertEquals(70, found.x());
        assertEquals(50, found.y());
        for (Mat mat : List.of(cut, deep, frame, loaded)) mat.release();
    }

    /** Its see-through pixels stay see-through. */
    @Test
    void aPictureOf16BitsKeepsItsAlpha(@TempDir Path dir) {
        Mat deep = new Mat(4, 6, CvType.CV_16UC4, new Scalar(65535, 32896, 0, 0));
        assertTrue(Imgcodecs.imwrite(dir.resolve("clear.png").toString(), deep));

        Mat loaded = load(dir, "clear.png");

        assertArrayEquals(new double[]{255, 128, 0, 0}, loaded.get(1, 1));
        deep.release();
        loaded.release();
    }

    @Test
    void aMissingPictureNamesWhereItLooked(@TempDir Path dir) {
        RuntimeException e = assertThrows(RuntimeException.class, () -> load(dir, "gone.png"));

        assertTrue(e.getMessage().contains(dir.resolve("gone.png").toString()), e.getMessage());
    }
}
