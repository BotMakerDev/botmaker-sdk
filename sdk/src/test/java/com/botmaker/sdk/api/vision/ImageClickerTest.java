// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.vision;

import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The clicks over a group read one capture, and a click on every place ends with the run. */
class ImageClickerTest {

    private static final int SIZE = 32;

    @TempDir
    Path dir;
    private BotSettings was;

    @BeforeEach
    void noDelay() {
        was = BotSettings.current();
        BotSettings.use(was.foundDelay(0).notFoundDelay(0).randomizeClicks(false));
    }

    @AfterEach
    void putBack() {
        BotSettings.use(was);
    }

    /** Serves one frame, counts the captures and keeps the clicks; interrupts its thread at the {@code stopAt}th. */
    private static final class Screen implements CaptureSource {
        private final BufferedImage frame;
        private final int stopAt;
        private final List<Point> clicks = new ArrayList<>();
        private int captures;

        Screen(BufferedImage frame, int stopAt) {
            this.frame = frame;
            this.stopAt = stopAt;
        }

        @Override
        public BufferedImage capture() {
            captures++;
            return frame;
        }

        @Override
        public Point origin() {
            return new Point(0, 0);
        }

        @Override
        public void click(Point p) {
            clicks.add(p);
            if (clicks.size() == stopAt) Thread.currentThread().interrupt();
        }
    }

    @Test
    void theFirstOfAGroupsPicturesIsClickedOffOneCapture() throws IOException {
        List<ImageTemplate> pictures = new ArrayList<>();
        for (int i = 0; i < 5; i++) pictures.add(picture(i));
        BufferedImage shown = noise(400, 300, 99);
        shown.getGraphics().drawImage(patch(4), 200, 100, null);
        shown.getGraphics().drawImage(patch(3), 40, 20, null);
        Screen screen = new Screen(shown, 0);

        assertTrue(ImageClicker.clickAny(ImageTemplateGroup.of(pictures.toArray(ImageTemplate[]::new)), screen));

        assertEquals(1, screen.captures);
        assertEquals(List.of(new Point(40 + SIZE / 2, 20 + SIZE / 2)), screen.clicks, "the group's order, not the best");
        assertEquals(pictures.get(3).id(), Vision.lastMatch().templateId());
    }

    @Test
    void theBestAndEveryPlaceOfAGroupAreReadOffOneCapture() throws IOException {
        ImageTemplateGroup group = ImageTemplateGroup.of(picture(1), picture(2), picture(3));
        BufferedImage shown = noise(400, 300, 99);
        shown.getGraphics().drawImage(patch(2), 200, 100, null);
        Screen best = new Screen(shown, 0);
        assertTrue(ImageFinder.findBest(group, best));
        assertEquals(1, best.captures);
        Screen all = new Screen(shown, 0);
        assertEquals(1, ImageFinder.findAll(group, all));
        assertEquals(1, all.captures);
        Screen clicked = new Screen(shown, 0);
        assertEquals(1, ImageClicker.clickAll(group, clicked));
        assertEquals(1, clicked.captures);
    }

    /** A run that is stopped clicks no further place, and the count is of the clicks made. */
    @Test
    void aStopEndsTheClicksOnEveryPlace() throws IOException {
        ImageTemplate picture = picture(1);
        BufferedImage shown = noise(400, 300, 99);
        for (int i = 0; i < 4; i++) shown.getGraphics().drawImage(patch(1), 20 + i * 90, 50, null);
        ImageTemplateGroup group = ImageTemplateGroup.of(picture);

        Screen one = new Screen(shown, 2);
        assertEquals(2, stopped(() -> ImageClicker.clickAll(picture, one)));
        assertEquals(2, one.clicks.size());
        Screen each = new Screen(shown, 2);
        assertEquals(2, stopped(() -> ImageClicker.clickAll(group, each)));
        assertEquals(2, each.clicks.size());
        Screen compared = new Screen(shown, 2);
        assertEquals(2, stopped(() -> ImageClicker.clickAllCompare(group, ImageTemplateGroup.of(), compared)));
        assertEquals(2, compared.clicks.size());
        Screen last = new Screen(shown, 2);
        int[] clicked = new int[1];
        stopped(() -> {
            ImageFinder.ifFindAny(group, last, found -> clicked[0] = ImageClicker.clickAllLast());
            return 0;
        });
        assertEquals(2, clicked[0]);
        assertEquals(2, last.clicks.size());
    }

    private static int stopped(IntSupplier clicks) {
        try {
            return clicks.getAsInt();
        } finally {
            assertTrue(Thread.interrupted(), "the stop is kept for the run");
        }
    }

    private ImageTemplate picture(int seed) throws IOException {
        Path file = dir.resolve("p" + seed + ".png");
        ImageIO.write(patch(seed), "png", file.toFile());
        return new ImageTemplate(file.toString());
    }

    private static BufferedImage patch(int seed) {
        return noise(SIZE, SIZE, seed);
    }

    private static BufferedImage noise(int width, int height, int seed) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
        Random random = new Random(seed);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) image.setRGB(x, y, random.nextInt(0xFFFFFF));
        }
        return image;
    }
}
