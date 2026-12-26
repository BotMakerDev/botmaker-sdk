// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.vision.Features.Tokens;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The model tests read it from the probe folder and are skipped without it; the night tests read the probe's frames
 * of Home and the bot's views of its island, local only (no game frame is committed).
 */
class RelitTest {

    private static final Path PROBE = Path.of(System.getProperty("user.home"),
            ".cache/botmaker-probes/relit-2026-12-08");
    /** The int8 model a run uses on the CPU; {@code -Drelit.model=model.onnx -Drelit.gpu=true} checks the GPU's. */
    private static final Path MODEL = PROBE.resolve("model/onnx").resolve(System.getProperty("relit.model",
            "model_int8.onnx"));
    private static final boolean GPU = Boolean.getBoolean("relit.gpu");
    private static final Path VIEWS = Path.of(System.getProperty("user.home"), "BotMakerProjects/SwordXStaff/src/main/"
            + "resources/plugins/com_github_botmakerdev/botmaker_sdk/screens/HOME@island");
    /** The probe's five objects on Home, cut from its first frame. */
    private static final Map<String, Rect> OBJECTS = new LinkedHashMap<>();
    private static final Rect ISLAND = new Rect(0, 236, 1080, 1586);

    static {
        OBJECTS.put("chest", new Rect(230, 1290, 150, 100));
        OBJECTS.put("porthole", new Rect(250, 705, 90, 120));
        OBJECTS.put("archwin", new Rect(735, 690, 230, 160));
        OBJECTS.put("wallmap", new Rect(285, 1090, 125, 80));
        OBJECTS.put("hud", new Rect(561, 62, 38, 38));
    }

    private static Features features;
    private final Map<ImageTemplate, BufferedImage> pictures = new IdentityHashMap<>();

    @BeforeAll
    static void load() {
        if (Files.isRegularFile(MODEL)) {
            features = (GPU ? Features.loadOnGpu(MODEL) : Features.load(MODEL)).orElseThrow();
        }
    }

    @AfterAll
    static void close() {
        if (features != null) features.close();
    }

    private Relit relit() {
        assumeTrue(features != null, "no probe model at " + MODEL);
        return new Relit(features, picture -> Optional.ofNullable(pictures.get(picture)));
    }

    private ImageTemplate picture(String name, BufferedImage image, Rect place) {
        ImageTemplate picture = ImageTemplate.of(name, image).at(place);
        pictures.put(picture, image);
        return picture;
    }

    @Test
    void findsAGeneratedObjectDarkened() {
        Relit relit = relit();
        BufferedImage object = object();
        BufferedImage day = noise(540, 960, 1);
        paste(day, object, 300, 520);
        BufferedImage night = darkenedBlue(day);
        ImageTemplate picture = picture("object", object, new Rect(300, 520, object.getWidth(), object.getHeight()));

        Reach.Found found = relit.find(picture, relit.frame(night), night, null).orElseThrow();

        assertNear(new Point(300, 520), found.place(), 14);
    }

    @Test
    void aLookAlikeFarAwayLosesToTheNearCopy() {
        Relit relit = relit();
        BufferedImage object = object();
        BufferedImage frame = noise(540, 960, 2);
        paste(frame, object, 40, 80);
        paste(frame, object, 340, 700);
        ImageTemplate picture = picture("object", object, new Rect(340, 700, object.getWidth(), object.getHeight()));

        Reach.Found found = relit.find(picture, relit.frame(frame), frame, new Point(400, 750)).orElseThrow();

        assertNear(new Point(340, 700), found.place(), 14);
    }

    /** The same picture object, its file cut again: found by what the file holds now. */
    @Test
    void aPictureRecutInPlaceIsLookedForAsItIsNow(@TempDir Path dir) throws Exception {
        Relit relit = new Relit(RelitTest::middleColour);
        Path file = dir.resolve("gem.png");
        ImageIO.write(plain(28, Color.RED), "png", file.toFile());
        ImageTemplate picture = new ImageTemplate(file.toString());
        BufferedImage red = plain(Relit.FRAME_WIDTH, Color.RED);
        BufferedImage blue = plain(Relit.FRAME_WIDTH, Color.BLUE);
        assertTrue(relit.find(picture, relit.frame(red), red, null).isPresent());

        ImageIO.write(plain(28, Color.BLUE), "png", file.toFile());
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2000));

        assertTrue(relit.find(picture, relit.frame(red), red, null).isEmpty(), "the old cut");
        assertTrue(relit.find(picture, relit.frame(blue), blue, null).isPresent(), "the new cut");
    }

    /** Two objects naming one file share its vectors; the same file read as frames has its own. */
    @Test
    void aFilesVectorsAreTakenOncePerFrames(@TempDir Path dir) throws Exception {
        Relit relit = new Relit(RelitTest::middleColour);
        Path file = dir.resolve("gem.png");
        ImageIO.write(plain(28, Color.RED), "png", file.toFile());
        BufferedImage red = plain(Relit.FRAME_WIDTH, Color.RED);

        relit.find(new ImageTemplate(file.toString()), relit.frame(red), red, null);
        relit.find(new ImageTemplate(file.toString()), relit.frame(red), red, null);
        assertEquals(1, relit.size());

        relit.find(new ImageTemplate(file.toString()).frames(2), relit.frame(red), red, null);
        assertEquals(2, relit.size());
    }

    @Test
    void aThousandPicturesLeaveTheOnesLastUsed() {
        List<ImageTemplate> read = new ArrayList<>();
        BufferedImage red = plain(28, Color.RED);
        Relit relit = new Relit(RelitTest::middleColour, picture -> {
            read.add(picture);
            return Optional.of(red);
        });
        BufferedImage frame = plain(Relit.FRAME_WIDTH, Color.RED);
        Rect window = new Rect(0, 0, 28, 28);
        ImageTemplate used = ImageTemplate.of("used", red);
        ImageTemplate first = ImageTemplate.of("first", red);

        relit.findAround(first, frame, window, null);
        for (int i = 0; i < 1_000; i++) {
            relit.findAround(used, frame, window, null);
            relit.findAround(ImageTemplate.of("picture" + i, red), frame, window, null);
        }
        relit.findAround(first, frame, window, null);

        assertEquals(256, relit.size());
        assertEquals(1, read.stream().filter(used::equals).count(), "used all along: kept");
        assertEquals(2, read.stream().filter(first::equals).count(), "used longest ago: dropped");
    }

    @Test
    void noViewWhenTwoViewsAreAlike() {
        Tokens a = tokens(4, 3, 7);
        Tokens b = tokens(4, 3, 8);
        AreaSurvey.View first = new AreaSurvey.View(0, 0);
        AreaSurvey.View second = new AreaSurvey.View(1, 0);

        assertEquals(Optional.empty(), Relit.view(a, Map.of(first, a, second, a)));
        assertEquals(Optional.of(first), Relit.view(a, Map.of(first, a, second, b)));
    }

    @Test
    void everyNightFrameFindsTheFiveObjectsAroundTheirPlaces() throws Exception {
        Relit relit = relit();
        List<Path> frames = frames();
        BufferedImage first = ImageIO.read(frames.getFirst().toFile());
        Map<String, ImageTemplate> cut = new LinkedHashMap<>();
        OBJECTS.forEach((name, rect) -> cut.put(name,
                picture(name, copy(first.getSubimage(rect.x(), rect.y(), rect.width(), rect.height())), rect)));
        StringBuilder misses = new StringBuilder();
        long ns = 0;
        int finds = 0;
        for (Path file : frames) {
            BufferedImage image = ImageIO.read(file.toFile());
            for (Map.Entry<String, Rect> object : OBJECTS.entrySet()) {
                Rect rect = object.getValue();
                // The window RunReach looks in: the place grown by 60 px or the picture's own size, each way.
                int margin = Math.max(60, Math.max(rect.width(), rect.height()));
                Rect window = new Rect(rect.x() - margin, rect.y() - margin, rect.width() + 2 * margin,
                        rect.height() + 2 * margin);
                Point near = new Point(rect.x() + rect.width() / 2, rect.y() + rect.height() / 2);
                long start = System.nanoTime();
                Optional<Reach.Found> found = relit.findAround(cut.get(object.getKey()), image, window, near);
                ns += System.nanoTime() - start;
                finds++;
                if (found.isEmpty() || distance(found.get().place(), rect) > 30) {
                    misses.append(file.getFileName()).append(' ').append(object.getKey()).append(' ')
                            .append(found.map(Reach.Found::place)).append('\n');
                }
            }
        }
        System.out.printf("around: %.0f ms a picture over %d finds%n", ns / 1e6 / finds, finds);
        assertTrue(misses.isEmpty(), "missed or off by over 30 px:\n" + misses);
    }

    @Test
    void everyNightFrameFindsTheFiveObjects() throws Exception {
        Relit relit = relit();
        List<Path> frames = frames();
        BufferedImage first = ImageIO.read(frames.getFirst().toFile());
        Map<String, ImageTemplate> cut = new LinkedHashMap<>();
        Map<String, float[]> wholes = new LinkedHashMap<>();
        OBJECTS.forEach((name, rect) -> {
            BufferedImage crop = copy(first.getSubimage(rect.x(), rect.y(), rect.width(), rect.height()));
            cut.put(name, picture(name, crop, rect));
            wholes.put(name, features.tokens(crop, Relit.OBJECT_SIZE, Relit.OBJECT_SIZE).image());
        });
        double lowestRight = 1;
        double highestWrong = -1;
        StringBuilder misses = new StringBuilder();
        for (Path file : frames) {
            BufferedImage image = ImageIO.read(file.toFile());
            Tokens frame = relit.frame(image);
            StringBuilder row = new StringBuilder(file.getFileName().toString());
            for (Map.Entry<String, Rect> object : OBJECTS.entrySet()) {
                Rect rect = object.getValue();
                Point near = new Point(rect.x() + rect.width() / 2, rect.y() + rect.height() / 2);
                Optional<Reach.Found> found = relit.find(cut.get(object.getKey()), frame, image, near);
                double right = Features.cosine(wholes.get(object.getKey()), features.tokens(
                        image.getSubimage(rect.x(), rect.y(), rect.width(), rect.height()),
                        Relit.OBJECT_SIZE, Relit.OBJECT_SIZE).image());
                lowestRight = Math.min(lowestRight, right);
                for (Map.Entry<String, Rect> other : OBJECTS.entrySet()) {
                    if (other.getKey().equals(object.getKey())) continue;
                    Rect o = other.getValue();
                    highestWrong = Math.max(highestWrong, Features.cosine(wholes.get(object.getKey()), features.tokens(
                            image.getSubimage(o.x(), o.y(), o.width(), o.height()),
                            Relit.OBJECT_SIZE, Relit.OBJECT_SIZE).image()));
                }
                row.append(String.format(" %s %.2f%s", object.getKey(), right,
                        found.map(f -> String.format("@%d,%d", f.place().x(), f.place().y())).orElse(" MISSED")));
                if (found.isEmpty() || distance(found.get().place(), rect) > 30) {
                    misses.append(file.getFileName()).append(' ').append(object.getKey()).append(' ')
                            .append(found.map(Reach.Found::place)).append('\n');
                }
            }
            System.out.println(row);
        }
        System.out.printf("objects: lowest right %.3f, highest wrong %.3f%n", lowestRight, highestWrong);
        assertTrue(misses.isEmpty(), "missed or off by over 30 px:\n" + misses);
    }

    @Test
    void everyFramePicksView6() throws Exception {
        Relit relit = relit();
        assumeTrue(Files.isDirectory(VIEWS), "no views at " + VIEWS);
        Map<AreaSurvey.View, Tokens> views = new LinkedHashMap<>();
        for (int column = 0; column < 8; column++) {
            views.put(new AreaSurvey.View(column, 0),
                    relit.view(ImageIO.read(VIEWS.resolve(column + "-0.png").toFile())));
        }
        double lowestLead = 1;
        StringBuilder wrong = new StringBuilder();
        for (Path file : frames()) {
            BufferedImage image = ImageIO.read(file.toFile());
            Tokens box = relit.view(image.getSubimage(ISLAND.x(), ISLAND.y(), ISLAND.width(), ISLAND.height()));
            double[] scores = views.values().stream().mapToDouble(view -> Relit.shifted(box, view)).toArray();
            double right = scores[6];
            double next = -1;
            for (int i = 0; i < scores.length; i++) if (i != 6) next = Math.max(next, scores[i]);
            lowestLead = Math.min(lowestLead, right - next);
            System.out.printf("%s view6 %.3f, lead %+.3f%n", file.getFileName(), right, right - next);
            Optional<AreaSurvey.View> picked = Relit.view(box, views);
            if (!picked.equals(Optional.of(new AreaSurvey.View(6, 0)))) {
                wrong.append(file.getFileName()).append(' ').append(picked).append('\n');
            }
        }
        System.out.printf("views: lowest lead of view 6 %.3f%n", lowestLead);
        assertTrue(wrong.isEmpty(), "not view 6:\n" + wrong);
    }

    private static List<Path> frames() throws Exception {
        Path folder = PROBE.resolve("frames");
        assumeTrue(Files.isDirectory(folder), "no probe frames at " + folder);
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> file.toString().endsWith(".png")).sorted().toList();
        }
    }

    /** A stand-in for the model: every vector is the colour of the image's middle pixel. */
    private static Tokens middleColour(BufferedImage image, int width, int height) {
        Color colour = new Color(image.getRGB(image.getWidth() / 2, image.getHeight() / 2));
        float[] vector = colour.getRGBColorComponents(null);
        float[][] patches = new float[width / Features.PATCH * (height / Features.PATCH)][];
        Arrays.fill(patches, vector);
        return new Tokens(width / Features.PATCH, height / Features.PATCH, vector, patches);
    }

    private static BufferedImage plain(int size, Color colour) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(colour);
        g.fillRect(0, 0, size, size);
        g.dispose();
        return image;
    }

    /** A thing of a few shapes and a word, unlike noise. */
    private static BufferedImage object() {
        BufferedImage image = new BufferedImage(150, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(240, 230, 200));
        g.fillRect(0, 0, 150, 120);
        g.setColor(new Color(180, 40, 30));
        g.fillRect(10, 50, 60, 60);
        g.setColor(new Color(240, 200, 20));
        g.fillOval(85, 10, 50, 50);
        g.setColor(new Color(30, 60, 160));
        g.fillPolygon(new int[]{10, 40, 70}, new int[]{45, 5, 45}, 3);
        g.setColor(Color.BLACK);
        g.setStroke(new BasicStroke(4));
        g.drawRect(2, 2, 146, 116);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
        g.drawString("OK", 88, 100);
        g.dispose();
        return image;
    }

    private static BufferedImage noise(int width, int height, long seed) {
        Random random = new Random(seed);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y += 4) {
            for (int x = 0; x < width; x += 4) {
                int rgb = random.nextInt(0x1000000);
                for (int dy = 0; dy < 4; dy++) for (int dx = 0; dx < 4; dx++) image.setRGB(x + dx, y + dy, rgb);
            }
        }
        return image;
    }

    private static void paste(BufferedImage on, BufferedImage what, int x, int y) {
        Graphics2D g = on.createGraphics();
        g.drawImage(what, x, y, null);
        g.dispose();
    }

    /** Half as bright, tinted blue. */
    private static BufferedImage darkenedBlue(BufferedImage day) {
        BufferedImage night = new BufferedImage(day.getWidth(), day.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < day.getHeight(); y++) {
            for (int x = 0; x < day.getWidth(); x++) {
                int rgb = day.getRGB(x, y);
                int r = (rgb >> 16 & 0xff) / 2;
                int g = (rgb >> 8 & 0xff) / 2;
                int b = Math.min(255, (rgb & 0xff) / 2 + 60);
                night.setRGB(x, y, r << 16 | g << 8 | b);
            }
        }
        return night;
    }

    private static BufferedImage copy(BufferedImage image) {
        BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        paste(out, image, 0, 0);
        return out;
    }

    /** Unit patches drawn from {@code seed}: two seeds give unlike grids. */
    private static Tokens tokens(int columns, int rows, long seed) {
        Random random = new Random(seed);
        float[][] patches = new float[columns * rows][];
        for (int i = 0; i < patches.length; i++) patches[i] = unit(random, 16);
        return new Tokens(columns, rows, unit(random, 16), patches);
    }

    private static float[] unit(Random random, int length) {
        float[] vector = new float[length];
        double sum = 0;
        for (int i = 0; i < length; i++) {
            vector[i] = (float) random.nextGaussian();
            sum += vector[i] * vector[i];
        }
        for (int i = 0; i < length; i++) vector[i] /= (float) Math.sqrt(sum);
        return vector;
    }

    private static void assertNear(Point expected, Rect found, int within) {
        assertTrue(Math.abs(found.x() - expected.x()) <= within && Math.abs(found.y() - expected.y()) <= within,
                "found at " + found + ", expected near " + expected);
    }

    private static double distance(Rect found, Rect expected) {
        return Math.hypot(found.x() + found.width() / 2.0 - expected.x() - expected.width() / 2.0,
                found.y() + found.height() / 2.0 - expected.y() - expected.height() / 2.0);
    }
}
