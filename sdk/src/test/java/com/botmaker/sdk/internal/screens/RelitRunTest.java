// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.Shades;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.vision.Features;
import com.botmaker.sdk.internal.vision.Features.Tokens;
import com.botmaker.sdk.internal.vision.Patches;
import com.botmaker.shared.opencv.OpenCvNative;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A run's reach on a screen a relit shade names: a picture colour misses is looked for by the picture model, once per
 * frame, and only there. The model is a stand-in whose vectors are each patch's mean colour, so a dark red place is
 * a red picture's to it while colour, which matches texture, sees nothing.
 */
public class RelitRunTest {

    private static final int WIDTH = 540;
    private static final int HEIGHT = 960;

    @TempDir
    Path dir;

    @BeforeAll
    static void natives() {
        OpenCvNative.ensureLoaded();
    }

    @AfterEach
    void forget() {
        ShadeFit.use(Shades.none());
    }

    /** A screen of the given buttons, each a picture. */
    static final class Home extends Screen {
        public final Button chest;
        public final Button map;

        Home(ImageTemplate chest, ImageTemplate map) {
            this.chest = Button.of(chest);
            this.map = Button.of(map);
        }

        @Override
        public Setup setup() {
            return Setup.named("Home");
        }
    }

    /** Another screen, which no relit shade names. */
    static final class Shop extends Screen {
        public final Button buy;

        Shop(ImageTemplate buy) {
            this.buy = Button.of(buy);
        }

        @Override
        public Setup setup() {
            return Setup.named("Shop");
        }
    }

    /** The stand-in model: each patch's mean colour and a little constant, normalised; it counts each run. */
    public static final class MeanColour implements Patches {
        final AtomicInteger frames = new AtomicInteger();
        final AtomicInteger runs = new AtomicInteger();

        @Override
        public Tokens tokens(BufferedImage image, int width, int height) {
            runs.incrementAndGet();
            if (width == 518) frames.incrementAndGet();
            int columns = width / Features.PATCH;
            int rows = height / Features.PATCH;
            float[][] patches = new float[columns * rows][];
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < columns; c++) {
                    int x0 = image.getWidth() * c / columns;
                    int y0 = image.getHeight() * r / rows;
                    int x1 = Math.max(x0 + 1, image.getWidth() * (c + 1) / columns);
                    int y1 = Math.max(y0 + 1, image.getHeight() * (r + 1) / rows);
                    patches[r * columns + c] = mean(image, x0, y0, x1, y1);
                }
            }
            return new Tokens(columns, rows, mean(image, 0, 0, image.getWidth(), image.getHeight()), patches);
        }

        private static float[] mean(BufferedImage image, int x0, int y0, int x1, int y1) {
            double[] sum = new double[3];
            int n = 0;
            for (int y = y0; y < y1; y += 2) {
                for (int x = x0; x < x1; x += 2) {
                    int rgb = image.getRGB(x, y);
                    sum[0] += rgb >> 16 & 0xff;
                    sum[1] += rgb >> 8 & 0xff;
                    sum[2] += rgb & 0xff;
                    n++;
                }
            }
            float[] v = {(float) (sum[0] / n / 255), (float) (sum[1] / n / 255), (float) (sum[2] / n / 255), 0.1f};
            double norm = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2] + v[3] * v[3]);
            for (int i = 0; i < v.length; i++) v[i] = (float) (v[i] / norm);
            return v;
        }
    }

    /** Noise around {@code red}, {@code green}, {@code blue}, each channel within {@code spread}. */
    public static BufferedImage noise(int width, int height, int red, int green, int blue, int spread, long seed) {
        Random random = new Random(seed);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int r = Math.clamp(red + random.nextInt(2 * spread + 1) - spread, 0, 255);
                int g = Math.clamp(green + random.nextInt(2 * spread + 1) - spread, 0, 255);
                int b = Math.clamp(blue + random.nextInt(2 * spread + 1) - spread, 0, 255);
                image.setRGB(x, y, r << 16 | g << 8 | b);
            }
        }
        return image;
    }

    /** A picture file of {@code image}, cut at {@code place} of a frame of this test's size. */
    private ImageTemplate picture(String name, BufferedImage image, Rect place) throws IOException {
        Path file = dir.resolve(name + ".png");
        ImageIO.write(image, "png", file.toFile());
        return new ImageTemplate(file.toString()).at(place);
    }

    /** A blue frame with a patch of {@code colour} noise over {@code place}, as night shows a picture. */
    private static BufferedImage night(Rect place, int red, int green, int blue, long seed) {
        BufferedImage frame = noise(WIDTH, HEIGHT, 20, 30, 90, 20, seed);
        BufferedImage shown = noise(place.width(), place.height(), red, green, blue, 20, seed + 1);
        frame.createGraphics().drawImage(shown, place.x(), place.y(), null);
        return frame;
    }

    private static final Rect CHEST = new Rect(100, 600, 84, 84);
    private static final Rect MAP = new Rect(360, 200, 84, 84);

    private ImageTemplate chest() throws IOException {
        return picture("chest", noise(84, 84, 200, 30, 20, 50, 1), CHEST);
    }

    private ImageTemplate map() throws IOException {
        return picture("map", noise(84, 84, 30, 200, 30, 50, 2), MAP);
    }

    @Test
    void aPictureOfARelitScreenColourMissesIsFoundByTheModel() throws IOException {
        ImageTemplate chest = chest();
        Home home = new Home(chest, map());
        ShadeFit.use(Shades.of(Shade.relit(home)));
        MeanColour model = new MeanColour();
        RunReach reach = new RunReach(() -> Optional.of(model));

        Optional<Rect> found = reach.find(chest, night(CHEST, 110, 20, 15, 3));

        assertTrue(found.isPresent(), "the dark red place is the red chest's to the model");
        assertTrue(Math.abs(found.get().center().x() - CHEST.center().x()) <= 30
                && Math.abs(found.get().center().y() - CHEST.center().y()) <= 30, "found at " + found.get());
    }

    @Test
    void aToolsShadesNameTheirScreenByReferenceAndAreTakenOnlyWhenChanged() throws IOException {
        ImageTemplate chest = chest();
        Home home = new Home(chest, map());
        ShadeFit.use(Shades.none());
        assertFalse(ShadeFit.relit(chest), "no shade handed over: nothing is relit");

        // As a tool reads them: the shade names HOME by a reference with no parts, which the map resolves.
        Shades shades = Shades.of(Shade.relit(BotConstants.screen("HOME")));
        int[] reads = {0};
        Function<Screen, MapScreen> map = screen -> {
            reads[0]++;
            return "HOME".equals(BotConstants.screenName(screen)) ? MapScreen.of(home) : null;
        };
        ShadeFit.useIfChanged(shades, map);
        assertTrue(ShadeFit.relit(chest), "the reference resolves to Home's pictures");
        // The same shades again keep what was read; another list is taken.
        ShadeFit.useIfChanged(new Shades(List.copyOf(shades.list())), map);
        assertTrue(ShadeFit.relit(chest));
        assertEquals(1, reads[0], "the map is read once for the same shades");
        ShadeFit.useIfChanged(Shades.none(), map);
        assertFalse(ShadeFit.relit(chest), "no relit shade any more");
    }

    @Test
    void aPictureGoneIsGoneWhenBothMiss() throws IOException {
        ImageTemplate chest = chest();
        Home home = new Home(chest, map());
        ShadeFit.use(Shades.of(Shade.relit(home)));
        MeanColour model = new MeanColour();
        RunReach reach = new RunReach(() -> Optional.of(model));
        // Nothing red anywhere: the popup's button closed.
        BufferedImage frame = noise(WIDTH, HEIGHT, 20, 30, 90, 20, 4);

        assertTrue(reach.find(chest, frame).isEmpty());
        assertTrue(reach.findEachScored(List.of(chest), frame).getFirst().isEmpty());
        assertFalse(reach.mayShowEach(List.of(chest), frame).getFirst());
        assertTrue(model.runs.get() > 0, "the model was asked, and found nothing");
    }

    @Test
    void oneWholeFramePassPerFrameForPicturesWithNoPlace() throws IOException {
        List<ImageTemplate> five = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Path file = dir.resolve("p" + i + ".png");
            ImageIO.write(noise(84, 84, 200, 30 + 10 * i, 20, 50, 10 + i), "png", file.toFile());
            five.add(new ImageTemplate(file.toString()));
        }
        Screen home = new Screen() {
            public final Button a = Button.of(five.get(0));
            public final Button b = Button.of(five.get(1));
            public final Button c = Button.of(five.get(2));
            public final Button d = Button.of(five.get(3));
            public final Button e = Button.of(five.get(4));

            @Override
            public Setup setup() {
                return Setup.named("Home");
            }
        };
        ShadeFit.use(Shades.of(Shade.relit(home)));
        MeanColour model = new MeanColour();
        RunReach reach = new RunReach(() -> Optional.of(model));
        BufferedImage frame = noise(WIDTH, HEIGHT, 20, 30, 90, 20, 5);

        reach.findEachScored(five, frame);
        reach.relitEach(five, frame);
        assertEquals(1, model.frames.get(), "five pictures missed, looked for twice, on one frame: one run on it");

        reach.relitEach(five, noise(WIDTH, HEIGHT, 20, 30, 90, 20, 6));
        assertEquals(2, model.frames.get(), "a new frame is run again");
    }

    @Test
    void aWalksMarkerPollFindsARelitPictureAtNight() throws IOException {
        ImageTemplate chest = chest();
        ShadeFit.use(Shades.of(Shade.relit(new Home(chest, map()))));
        MeanColour model = new MeanColour();
        RunReach reach = new RunReach(() -> Optional.of(model));
        BufferedImage frame = night(CHEST, 110, 20, 15, 15);

        assertTrue(reach.findEach(List.of(chest), frame).getFirst().isPresent());
        assertTrue(reach.findEachNear(List.of(chest), frame).getFirst().isPresent());
        assertEquals(0, model.frames.get(), "a placed picture is looked for around its place, never on the whole frame");
    }

    @Test
    void aModelThatFailsIsAMiss() throws IOException {
        ImageTemplate chest = chest();
        ShadeFit.use(Shades.of(Shade.relit(new Home(chest, map()))));
        RunReach reach = new RunReach(() -> Optional.of((image, width, height) -> {
            throw new IllegalStateException("onnx broke");
        }));

        assertTrue(reach.find(chest, night(CHEST, 110, 20, 15, 16)).isEmpty());
    }

    @Test
    void anUnnamedScreenNeverRunsTheModel() throws IOException {
        ImageTemplate buy = picture("buy", noise(84, 84, 200, 30, 20, 50, 7), CHEST);
        Shop shop = new Shop(buy);
        Home home = new Home(chest(), map());
        MeanColour model = new MeanColour();
        RunReach reach = new RunReach(() -> Optional.of(model));
        BufferedImage frame = night(CHEST, 110, 20, 15, 8);

        ShadeFit.use(Shades.none());
        assertTrue(reach.find(buy, frame).isEmpty());
        ShadeFit.use(Shades.of(Shade.relit(home)));
        assertTrue(reach.find(buy, frame).isEmpty());
        assertTrue(reach.findEachScored(List.of(buy), frame).getFirst().isEmpty());
        assertEquals(0, model.runs.get(), "Shop is no relit screen, by night or day: " + shop);
    }

    @Test
    void aRelitPictureIsLookedForByTheModelFirst() throws IOException {
        BufferedImage look = noise(84, 84, 200, 30, 20, 50, 1);
        ImageTemplate chest = picture("chest", look, CHEST);
        Home home = new Home(chest, map());
        ShadeFit.use(Shades.of(Shade.relit(home)));
        MeanColour model = new MeanColour();
        RunReach reach = new RunReach(() -> Optional.of(model));
        BufferedImage frame = noise(WIDTH, HEIGHT, 20, 30, 90, 20, 9);
        frame.createGraphics().drawImage(look, CHEST.x(), CHEST.y(), null);

        assertTrue(reach.find(chest, frame).isPresent());
        assertTrue(reach.findEachScored(List.of(chest), frame).getFirst().isPresent());
        assertTrue(reach.findEach(List.of(chest), frame).getFirst().isPresent());
        assertTrue(reach.findEachNear(List.of(chest), frame).getFirst().isPresent());
        assertTrue(model.runs.get() > 0, "a relit screen's picture is the model's first, even where colour sees it");
    }

    @Test
    void theNightViewIsPickedRelit() throws IOException {
        ImageTemplate chest = chest();
        Home home = new Home(chest, map());
        ShadeFit.use(Shades.of(Shade.relit(home)));
        MeanColour model = new MeanColour();
        RunReach reach = new RunReach(() -> Optional.of(model));
        Rect box = new Rect(0, 100, WIDTH, 700);
        Map<AreaSurvey.View, BufferedImage> views = new LinkedHashMap<>();
        views.put(new AreaSurvey.View(0, 0), noise(WIDTH, 700, 40, 200, 40, 3, 11));
        views.put(new AreaSurvey.View(1, 0), noise(WIDTH, 700, 220, 40, 40, 3, 12));
        // The second view by night: dark red, flat to colour.
        BufferedImage frame = noise(WIDTH, HEIGHT, 20, 20, 20, 2, 13);
        frame.createGraphics().drawImage(noise(WIDTH, 700, 90, 15, 15, 2, 14), box.x(), box.y(), null);

        assertTrue(AreaViews.which(frame, box, views).isEmpty(), "colour knows no view at night");
        assertEquals(Optional.of(new AreaSurvey.View(1, 0)), AreaViews.which(reach, chest, frame, box, views));
        assertEquals(Optional.empty(), AreaViews.which(reach, null, frame, box, views),
                "an area of no relit picture is never asked of the model");
        views.remove(new AreaSurvey.View(0, 0));
        assertEquals(Optional.empty(), AreaViews.which(reach, chest, frame, box, views),
                "a lone view leads nothing: a popup over the area would read as it");
    }
}
