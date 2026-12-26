// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.vision;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A template whose PNG is missing, renamed or no image is not "not on screen": a search for that one picture throws,
 * naming the file; in a group it is one error line, once for each picture, and the group's other pictures are still
 * found.
 */
class MissingTemplateTest {

    /**
     * A source that yields a real, structured frame — so nothing here can fail for want of a screen.
     *
     * <p>Deliberately <b>not</b> a uniform fill. Normalised correlation is degenerate on a zero-variance
     * region: a flat template against a flat frame scores 1.0 and "matches" everywhere, which would make an
     * absent-template test pass for entirely the wrong reason. A gradient has variance everywhere and matches
     * nothing in particular.
     */
    private static CaptureSource blankSource() {
        BufferedImage frame = new BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 240; y++) {
            for (int x = 0; x < 320; x++) {
                frame.setRGB(x, y, ((x * 7) & 0xFF) << 16 | ((y * 5) & 0xFF) << 8 | 0x40);
            }
        }
        return source(frame);
    }

    private static CaptureSource source(BufferedImage frame) {
        return new CaptureSource() {
            @Override
            public BufferedImage capture() {
                return frame;
            }

            @Override
            public Point origin() {
                return new Point(0, 0);
            }

            @Override
            public void click(Point p) {
            }
        };
    }

    @Test
    void loadingAMissingTemplateSaysSoWithItsPath(@TempDir Path dir) {
        Path absent = dir.resolve("no-such-button.png");
        ImageTemplate template = new ImageTemplate(absent.toString());

        RuntimeException failure = assertThrows(RuntimeException.class, template::getMat,
                "getMat() is where the precise diagnostic lives, and the finds pass it on");
        assertNotNull(failure.getMessage());
        assertTrue(failure.getMessage().contains("no-such-button.png"),
                "the message must name the file the user has to go find: " + failure.getMessage());
    }

    @Test
    void loadingAFileThatIsNotAnImageAlsoFails(@TempDir Path dir) throws Exception {
        assertThrows(RuntimeException.class, new ImageTemplate(notAnImage(dir).toString())::getMat,
                "a corrupt or truncated PNG is the same user-visible problem as a missing one");
    }

    @Test
    void aSearchForOnePictureThatCannotBeLoadedNamesIt(@TempDir Path dir) throws Exception {
        ImageTemplate missing = new ImageTemplate(dir.resolve("no-such-button.png").toString());
        ImageTemplate broken = new ImageTemplate(notAnImage(dir).toString());
        for (CaptureSource source : List.of(blankSource(), source(null))) namesThePicture(missing, source);

        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> ImageFinder.find(broken, blankSource()));
        assertTrue(failure.getMessage().contains("button.png"), failure::getMessage);
    }

    /** Every search for {@code missing} alone on {@code source}, with a frame or none, throws and names its file. */
    private static void namesThePicture(ImageTemplate missing, CaptureSource source) {
        List<Executable> searches = List.of(
                () -> ImageFinder.find(missing, source),
                () -> ImageFinder.findAll(missing, source),
                () -> ImageFinder.ifFind(missing, source, match -> { }),
                () -> ImageFinder.whileFind(missing, source, match -> { }),
                () -> ImageWaiter.waitFor(missing, source, Duration.ofSeconds(5)),
                () -> ImageWaiter.waitUntilGone(missing, source, Duration.ofSeconds(5)),
                () -> ImageClicker.click(missing, source),
                () -> ImageClicker.clickAll(missing, source),
                () -> ImageScroller.scrollAt(missing, 1, source),
                () -> ImageScroller.drag(missing, 0, 0.5, source),
                () -> ImageScroller.drag(missing, missing, source));
        for (int i = 0; i < searches.size(); i++) {
            RuntimeException failure = assertThrows(RuntimeException.class, searches.get(i), "search " + i);
            assertTrue(failure.getMessage().contains("no-such-button.png"), failure::getMessage);
        }
    }

    @Test
    void inAGroupItIsOneErrorLineAndTheOthersAreStillFound(@TempDir Path dir) throws Exception {
        ImageTemplate missing = new ImageTemplate(dir.resolve("gone-from-a-group.png").toString());
        ImageTemplate shown = checker(dir);
        ImageTemplateGroup group = ImageTemplateGroup.of(missing, shown);
        BufferedImage frame = blankSource().capture();
        frame.getGraphics().drawImage(ImageIO.read(dir.resolve("checker.png").toFile()), 100, 60, null);
        CaptureSource source = source(frame);

        String output = printed(() -> {
            assertTrue(ImageFinder.findAny(group, source));
            assertTrue(ImageFinder.findBest(group, source));
            assertTrue(ImageFinder.findAll(group, source) > 0);
            assertTrue(ImageFinder.ifFindAny(group, source, found -> assertTrue(found.has(shown))));
            assertTrue(ImageFinder.findCompare(group, ImageTemplateGroup.of(), source));
            assertTrue(ImageClicker.clickAny(group, source));
            assertTrue(ImageClicker.clickAll(group, source) > 0);
        });

        assertEquals(1, output.lines().filter(line -> line.contains("Failed to load image template")
                && line.contains("gone-from-a-group.png")).count(), output);
    }

    @Test
    void aLookAlikeThatCannotBeLoadedLeavesNoWinner(@TempDir Path dir) throws Exception {
        ImageTemplate missing = new ImageTemplate(dir.resolve("no-look-alike.png").toString());
        ImageTemplate shown = checker(dir);
        BufferedImage frame = blankSource().capture();
        frame.getGraphics().drawImage(ImageIO.read(dir.resolve("checker.png").toFile()), 100, 60, null);

        assertFalse(ImageFinder.findCompare(ImageTemplateGroup.of(shown), ImageTemplateGroup.of(missing),
                source(frame)));
    }

    /** An ordinary miss stays one: a picture that loads and is not on the frame is not found, and nothing throws. */
    @Test
    void aTemplateThatLoadsAndIsAbsentIsStillAnOrdinaryMiss(@TempDir Path dir) throws Exception {
        assertFalse(ImageFinder.find(checker(dir), blankSource()));
    }

    private static ImageTemplate checker(Path dir) throws Exception {
        Path real = dir.resolve("checker.png");
        BufferedImage img = new BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 24; x++) {
                img.setRGB(x, y, ((x / 4 + y / 4) % 2 == 0) ? 0x00FF00FF : 0x00003300);
            }
        }
        ImageIO.write(img, "png", real.toFile());
        return new ImageTemplate(real.toString());
    }

    private static Path notAnImage(Path dir) throws Exception {
        return Files.writeString(dir.resolve("button.png"), "this is not a PNG");
    }

    /** Runs {@code body} and returns everything it printed, stdout and stderr. */
    private static String printed(Runnable body) {
        PrintStream out = System.out;
        PrintStream err = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream sink = new PrintStream(captured, true, StandardCharsets.UTF_8);
        System.setOut(sink);
        System.setErr(sink);
        try {
            body.run();
        } finally {
            System.setOut(out);
            System.setErr(err);
        }
        return captured.toString(StandardCharsets.UTF_8);
    }
}
