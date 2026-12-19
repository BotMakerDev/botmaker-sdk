// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.shared.opencv.OpenCvNative;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A part placed in the content of the surveyed area it shows in (2026-11-28). */
class AreaPlacesTest {

    private static final String CONTENT = "screens/SETTINGS@list.png";
    private static final Scrolling LIST = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.wheel(-3))
            .content(CONTENT).tall(4);

    @TempDir
    Path resources;

    @BeforeAll
    static void loadOpenCv() {
        OpenCvNative.ensureLoaded();
    }

    /** Grey blocks of 8 px, so the matcher has shapes to hold. */
    private static BufferedImage plane(int width, int height, long seed) {
        Random random = new Random(seed);
        int[][] blocks = new int[height / 8 + 1][width / 8 + 1];
        for (int[] row : blocks) for (int i = 0; i < row.length; i++) row[i] = 20 + random.nextInt(216);
        BufferedImage plane = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                int v = blocks[j / 8][i / 8];
                plane.setRGB(i, j, v << 16 | v << 8 | v);
            }
        }
        return plane;
    }

    /** A 400 px frame: a header above y 100, under it the box showing {@code content} from {@code y} down. */
    private static BufferedImage frame(BufferedImage content, int y) {
        BufferedImage frame = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
        frame.getGraphics().drawImage(plane(400, 100, 9), 0, 0, null);
        frame.getGraphics().drawImage(content.getSubimage(0, y, 400, 300), 0, 100, null);
        return frame;
    }

    /** A reach that only says where an area sits on a frame; placing matches the content itself. */
    private record Still() implements Reach {
        @Override
        public Optional<BufferedImage> look() {
            return Optional.empty();
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return Optional.empty();
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
        }

        @Override
        public void keys(Combo combo) {
        }

        @Override
        public void type(String text, boolean clears, boolean submits) {
        }

        @Override
        public void scroll(Point at, int notches) {
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
        }

        @Override
        public long nowMs() {
            return 0;
        }

        @Override
        public void pause(long ms) {
        }
    }

    /** Settings with a list under its top quarter, surveyed into {@link #CONTENT}. */
    private MapScreen settings(BufferedImage content) throws IOException {
        Path file = resources.resolve(CONTENT);
        Files.createDirectories(file.getParent());
        ImageIO.write(content, "png", file.toFile());
        return MapScreen.of(Setup.named("Settings")).withInput("list", LIST);
    }

    @Test
    void aPartInsideTheBoxIsPlacedWhereItSitsInTheViewOnTheContent() throws IOException {
        BufferedImage content = plane(400, 1200, 2);
        Optional<AreaPlaces.Placed> placed = AreaPlaces.of(new Still(), resources, 0.9,
                settings(content), frame(content, 600), new Rect(20, 200, 100, 40));
        assertTrue(placed.isPresent());
        assertEquals("list", placed.get().field());
        assertEquals(0.18, placed.get().across(), "its centre 70 px across a 400 px box");
        assertEquals(2.4, placed.get().down(), "600 px of content above the view, its centre 120 px into it: 720 of 300");
        assertEquals(0.25, placed.get().wide(), "100 px of a 400 px box");
        assertEquals(0.13, placed.get().tall(), "40 px of a 300 px box, to a hundredth");
    }

    /**
     * In an area of views (2026-12-08), a part is matched on each view and placed in the one where it sits nearest the
     * middle, in fractions of that view's box.
     */
    @Test
    void aPartIsPlacedInTheViewItShowsOnNearestItsMiddle() throws IOException {
        BufferedImage content = plane(400, 1200, 5);
        Scrolling island = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.wheel(-3))
                .views("screens/SETTINGS@list").rows(3);
        // Views a jump of 225 px apart: 0-300, 225-525, 450-750.
        for (int r = 0; r < 3; r++) {
            Path file = resources.resolve(island.viewFile(0, r));
            Files.createDirectories(file.getParent());
            ImageIO.write(content.getSubimage(0, r * 225, 400, 300), "png", file.toFile());
        }
        MapScreen screen = MapScreen.of(Setup.named("Settings")).withInput("list", island);
        // The frame shows 300-600; the part's centre is at 500 of the content: 275 into view 0-1, 50 into view 0-2.
        AreaPlaces.Placed placed = AreaPlaces.of(new Still(), resources, 0.9, screen, frame(content, 300),
                new Rect(20, 280, 100, 40)).orElseThrow();
        assertEquals(0, placed.column());
        assertEquals(2, placed.row(), "the view where it is nearest the middle");
        assertEquals(0.18, placed.across());
        assertEquals(0.17, placed.down(), "50 px into a 300 px box");
        Inside in = placed.of(null, new ImageTemplate("images/chest.png"));
        assertTrue(in.inView());
        assertEquals(2, in.row());
    }

    @Test
    void aPartOnWhatStaysOrOffTheContentIsNotPlaced() throws IOException {
        BufferedImage content = plane(400, 1200, 3);
        MapScreen settings = settings(content);
        assertTrue(AreaPlaces.of(new Still(), resources, 0.9, settings, frame(content, 300),
                new Rect(20, 20, 100, 40)).isEmpty(), "the header above the box");
        assertTrue(AreaPlaces.of(new Still(), resources, 0.9, settings, frame(plane(400, 1200, 4), 0),
                new Rect(20, 200, 100, 40)).isEmpty(), "not on the content: rows the survey did not see");
        MapScreen unsurveyed = MapScreen.of(Setup.named("Settings")).withInput("list",
                Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.wheel(-3)));
        assertTrue(AreaPlaces.of(new Still(), resources, 0.9, unsurveyed, frame(content, 0),
                new Rect(20, 200, 100, 40)).isEmpty(), "an area not surveyed holds no content");
    }

    @Test
    void aSavedPartPlacedInAnAreaIsPlacedByTheArea() {
        Element about = Element.byId("title").shot("elements/about_phone.png");
        AreaPlaces.Placed in = new AreaPlaces.Placed("list", 0.5, 2.7, 0, 0);
        ElementSaves.Part part = new ElementSaves.Part(ElementSaves.As.BUTTON, "About phone", about, false,
                new Rectangle(0, 300, 400, 60), null);
        MapScreen settings = MapScreen.of(Setup.named("Settings")).withInput("list", LIST);
        MapScreen saved = ElementSaves.withParts(settings, List.of(part.in(in)));
        Button button = (Button) saved.inputs().values().stream().filter(Button.class::isInstance).findFirst()
                .orElseThrow();
        assertEquals(Button.of(about), button, "the button itself holds no place");
        assertEquals(Inside.of(about, 0.5, 2.7), saved.insideOf(button));
        MapScreen unplaced = ElementSaves.withParts(settings, List.of(part));
        assertNull(unplaced.insideOf((Button) unplaced.inputs().values().stream().filter(Button.class::isInstance)
                .findFirst().orElseThrow()), "no area, no place");
    }

    @Test
    void aButtonSavedAgainOnceItsAreaIsSurveyedIsPlacedNotCopied() {
        // Settings' rows were saved before its list was surveyed; saved again, each takes its place (2026-11-28).
        Element about = Element.byId("title").shot("elements/about_phone.png");
        MapScreen before = MapScreen.of(Setup.named("Settings")).withInput("list", LIST)
                .withInput("aboutPhone", Button.of(about).free());
        ElementSaves.Part part = new ElementSaves.Part(ElementSaves.As.BUTTON, "About phone", about, false,
                new Rectangle(0, 300, 400, 60), null);
        MapScreen saved = ElementSaves.withParts(before, List.of(part.in(new AreaPlaces.Placed("list", 0.5, 2.7, 0,
                0))));
        assertEquals(List.of("list", "aboutPhone"), List.copyOf(saved.inputs().keySet()));
        assertEquals(Button.of(about).free(), saved.inputs().get("aboutPhone"), "its traits kept");
        assertEquals(List.of(Inside.of(about, 0.5, 2.7)), ((Scrolling) saved.inputs().get("list")).places());
    }

    @Test
    void aButtonSavedAgainInNoAreaIsWrittenAsSaved() {
        Element claim = Element.byId("claim");
        MapScreen before = MapScreen.of(Setup.named("Home")).withInput("claim", Button.of(claim));
        ElementSaves.Part repeated = new ElementSaves.Part(ElementSaves.As.BUTTON, "Claim", claim, true,
                new Rectangle(0, 300, 400, 60), null);
        MapScreen saved = ElementSaves.withParts(before, List.of(repeated));
        assertTrue(saved.inputs().values().contains(Button.of(claim).repeated()), "the new pick is kept");
    }
}
