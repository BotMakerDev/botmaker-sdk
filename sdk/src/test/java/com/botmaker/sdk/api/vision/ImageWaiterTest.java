// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.vision;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.internal.capture.core.RecordingNativeController;
import com.botmaker.sdk.internal.observe.BotObserver;
import com.botmaker.sdk.internal.observe.Bots;
import com.botmaker.sdk.internal.observe.ClickEvent;
import com.botmaker.shared.capture.NativeControllerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link ImageWaiter#waitAndClick} clicks as {@link ImageClicker} does: through the source, seen by observers. */
class ImageWaiterTest {

    private static final int SIZE = 48;

    private final List<Point> clicks = new ArrayList<>();
    private final List<Point> observed = new ArrayList<>();
    private final BotObserver observer = new BotObserver() {
        @Override
        public void onClick(ClickEvent event) {
            observed.add(event.point());
        }
    };
    private RecordingNativeController desktop;

    @BeforeEach
    void setUp() {
        desktop = new RecordingNativeController();
        NativeControllerFactory.setForTesting(desktop);
        Bots.addObserver(observer);
    }

    @AfterEach
    void tearDown() {
        Bots.removeObserver(observer);
        NativeControllerFactory.setForTesting(null);
    }

    @Test
    void waitAndClickGoesThroughTheSource(@TempDir Path tmp) throws Exception {
        BufferedImage patch = patch();
        BufferedImage frame = noise();
        frame.getGraphics().drawImage(patch, 150, 90, null);

        assertTrue(ImageWaiter.waitAndClick(template(patch, tmp), source(frame), Duration.ofSeconds(5)));

        assertEquals(1, clicks.size());
        Point click = clicks.getFirst();
        assertTrue(click.x() >= 150 && click.x() <= 150 + SIZE && click.y() >= 90 && click.y() <= 90 + SIZE,
                click::toString);
        assertEquals(clicks, observed);
        assertEquals(List.of(), desktop.events);
    }

    @Test
    void aPictureThatNeverShowsIsNotClicked(@TempDir Path tmp) throws Exception {
        assertFalse(ImageWaiter.waitAndClick(template(patch(), tmp), source(noise()), Duration.ofMillis(150)));

        assertEquals(List.of(), clicks);
        assertEquals(List.of(), observed);
    }

    @Test
    void noFrameIsNotAPictureGone(@TempDir Path tmp) throws Exception {
        assertFalse(ImageWaiter.waitUntilGone(template(patch(), tmp), source(null), Duration.ofMillis(250)));
        assertFalse(Vision.lastMatch().isFound());
    }

    @Test
    void aPictureTheFrameDoesNotShowIsGone(@TempDir Path tmp) throws Exception {
        assertTrue(ImageWaiter.waitUntilGone(template(patch(), tmp), source(noise()), Duration.ofSeconds(5)));
    }

    private CaptureSource source(BufferedImage frame) {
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
                clicks.add(p);
            }
        };
    }

    private static ImageTemplate template(BufferedImage patch, Path folder) throws Exception {
        Path file = folder.resolve("marker.png");
        ImageIO.write(patch, "png", file.toFile());
        return new ImageTemplate(file.toString());
    }

    private static BufferedImage patch() {
        BufferedImage patch = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_3BYTE_BGR);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                patch.setRGB(x, y, ((x * 5) & 0xFF) << 16 | ((y * 5) & 0xFF) << 8 | ((x * 3 + y * 7) & 0xFF));
            }
        }
        return patch;
    }

    private static BufferedImage noise() {
        BufferedImage frame = new BufferedImage(400, 300, BufferedImage.TYPE_3BYTE_BGR);
        Random random = new Random(11);
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = 0; x < frame.getWidth(); x++) frame.setRGB(x, y, random.nextInt(0xFFFFFF));
        }
        return frame;
    }
}
