// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.MapForm.Kind;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.map.ScreenCards.RowState;
import javafx.geometry.Rectangle2D;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A surveyed area as 🗺's panel draws it: where, which parts, and how its view scrolls (layout B, 2026-11-28). */
class AreaScrollTest {

    private static final String CONTENT = "screens/SETTINGS@list.png";

    @TempDir
    Path resources;

    private static Row row(String field) {
        return new Row(field, Kind.BUTTON, field, field, RowState.UNTRIED, "untried", "button", null, null, List.of(), "",
                PartKey.own(field));
    }

    @Test
    void aSurveyedAreaIsDrawnOverItsBoxWithThePartsPlacedInIt() throws IOException {
        Path file = resources.resolve(CONTENT);
        Files.createDirectories(file.getParent());
        ImageIO.write(new BufferedImage(400, 1200, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        ImageTemplate aboutPicture = ImageTemplate.of("about", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
        Scrolling list = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.wheel(-3)).content(CONTENT).tall(4)
                .places(List.of(Inside.of(aboutPicture, 0.5, 2.7)));
        Button about = Button.of(aboutPicture);
        Button picture = Button.of(ImageTemplate.of("back", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB)));
        MapScreen screen = MapScreen.of(Setup.named("Settings")).withInput("list", list).withInput("about", about)
                .withInput("back", picture);
        List<Row> rows = List.of(row("about"), row("back"));

        List<AreaScroll.Drawn> drawn = AreaScroll.of(screen, rows, null, 400, 400, resources);
        assertEquals(1, drawn.size());
        assertEquals(new Rect(0, 100, 400, 300), drawn.getFirst().box());
        assertEquals(List.of("about"), drawn.getFirst().parts().stream().map(p -> p.row().field()).toList());
        assertEquals(2.7, drawn.getFirst().parts().getFirst().down());
        assertTrue(AreaScroll.inOne(drawn, rows.getFirst()), "drawn in its area, not on the shot");
        assertTrue(!AreaScroll.inOne(drawn, rows.get(1)), "what stays is drawn on the shot");

        MapScreen unsurveyed = MapScreen.of(Setup.named("Settings")).withInput("list",
                Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.wheel(-3)));
        assertTrue(AreaScroll.of(unsurveyed, rows, null, 400, 400, resources).isEmpty());
        MapScreen across = MapScreen.of(Setup.named("Settings")).withInput("list", list.wide(3));
        assertTrue(AreaScroll.of(across, rows, null, 400, 400, resources).isEmpty(),
                "an area that scrolls across is not drawn through its content");
    }

    @Test
    void aPartWithItsSizeIsDrawnAtItAndOneWithoutAsAMark() throws IOException {
        Path file = resources.resolve(CONTENT);
        Files.createDirectories(file.getParent());
        ImageIO.write(new BufferedImage(400, 1200, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        ImageTemplate aboutPicture = ImageTemplate.of("about", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
        Scrolling list = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.wheel(-3)).content(CONTENT).tall(4)
                .places(List.of(Inside.of(aboutPicture, 0.5, 2.7, 0.9, 0.2)));
        Button about = Button.of(aboutPicture);
        MapScreen screen = MapScreen.of(Setup.named("Settings")).withInput("list", list).withInput("about", about);
        AreaScroll.Placed part = AreaScroll.of(screen, List.of(row("about")), null, 400, 400, resources)
                .getFirst().parts().getFirst();
        assertEquals(new AreaScroll.Rect2D(20, 780, 360, 60), part.boxIn(400, 300), "0.9 x 0.2 of a 400 x 300 box");
        AreaScroll.Placed unsized = new AreaScroll.Placed(part.row(), 0.5, 2.7, 0, 0);
        assertEquals(new AreaScroll.Rect2D(192, 802, AreaScroll.PART, AreaScroll.PART), unsized.boxIn(400, 300));
    }

    @Test
    void aBoxWhoseCentreIsInsideAnAreaIsOverIt() {
        Map<String, ScreenCanvas.Box> areas = Map.of("list", new ScreenCanvas.Box(0, 100, 400, 300));
        assertEquals(Optional.of("list"), AreaScroll.over(areas, new ScreenCanvas.Box(20, 340, 100, 40)),
                "a row saved before the survey, its centre in the list's box: listed, not boxed still");
        assertEquals(Optional.empty(), AreaScroll.over(areas, new ScreenCanvas.Box(20, 60, 100, 60)),
                "its centre above the box: on what stays");
        assertEquals(Optional.empty(), AreaScroll.over(Map.of(), new ScreenCanvas.Box(20, 200, 10, 10)));
    }

    /** {@code n} view pictures of {@code folder}, at {@code views}. */
    private void viewFiles(String folder, AreaSurvey.View... views) throws IOException {
        for (AreaSurvey.View view : views) {
            Path file = resources.resolve(folder + "/" + view.column() + "-" + view.row() + ".png");
            Files.createDirectories(file.getParent());
            ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        }
    }

    private static AreaScroll.Viewed one(MapScreen screen, List<Row> rows, Path resources) {
        List<AreaScroll.Viewed> viewed = AreaScroll.viewed(screen, rows, null, 400, 400, resources);
        assertEquals(1, viewed.size());
        return viewed.getFirst();
    }

    @Test
    void aViewedAreaDrawsOneThumbnailPerView() throws IOException {
        viewFiles("screens/SETTINGS@list", new AreaSurvey.View(0, 0), new AreaSurvey.View(0, 1),
                new AreaSurvey.View(0, 2));
        ImageTemplate aboutPicture = ImageTemplate.of("about", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
        Scrolling list = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.wheel(-3)).views("screens/SETTINGS@list")
                .columns(1).rows(3).places(List.of(Inside.of(aboutPicture, 0.5, 0.4).column(0).row(2)));
        Button about = Button.of(aboutPicture);
        MapScreen screen = MapScreen.of(Setup.named("Settings")).withInput("list", list).withInput("about", about);
        List<Row> rows = List.of(row("about"));

        AreaScroll.Viewed viewed = one(screen, rows, resources);
        assertEquals(new Rect(0, 100, 400, 300), viewed.box());
        assertEquals(List.of(List.of(new AreaSurvey.View(0, 0), new AreaSurvey.View(0, 1), new AreaSurvey.View(0, 2))),
                AreaScroll.grid(viewed), "a list's views in one strip, in its order");
        assertEquals(List.of("about"), viewed.parts().get(new AreaSurvey.View(0, 2)).stream()
                .map(p -> p.row().field()).toList(), "the part marked on its view");
        assertTrue(AreaScroll.inViews(List.of(viewed), rows.getFirst()), "drawn in its view, not on the shot");
        assertTrue(AreaScroll.of(screen, rows, null, 400, 400, resources).isEmpty(), "never drawn as a content");
    }

    @Test
    void aTwoWayAreaDrawsAGrid() throws IOException {
        viewFiles("screens/HOME@island", new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0),
                new AreaSurvey.View(0, 1), new AreaSurvey.View(1, 1));
        Scrolling island = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.drag(Order.WEST, 200,
                Duration.ofMillis(300))).axes(Axes.BOTH).views("screens/HOME@island").columns(2).rows(2);
        MapScreen screen = MapScreen.of(Setup.named("Home")).withInput("island", island);
        assertEquals(List.of(List.of(new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0)),
                        List.of(new AreaSurvey.View(0, 1), new AreaSurvey.View(1, 1))),
                AreaScroll.grid(one(screen, List.of(), resources)), "row by row, columns across");
    }

    /** The arrow keys walk the strip (2026-12-09): a grid by rows and columns, one line both ways, never past an end. */
    @Test
    void theArrowKeysStepThroughTheViews() throws IOException {
        viewFiles("screens/HOME@island", new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0),
                new AreaSurvey.View(0, 1), new AreaSurvey.View(1, 1));
        Scrolling grid = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.drag(Order.WEST, 200,
                Duration.ofMillis(300))).axes(Axes.BOTH).views("screens/HOME@island").columns(2).rows(2);
        AreaScroll.Viewed two = one(MapScreen.of(Setup.named("Home")).withInput("island", grid), List.of(), resources);
        AreaSurvey.View start = new AreaSurvey.View(0, 0);
        assertEquals(new AreaSurvey.View(1, 0), AreaScroll.step(two, start, 1, 0), "right: the next column");
        assertEquals(new AreaSurvey.View(0, 1), AreaScroll.step(two, start, 0, 1), "down: the next row");
        assertEquals(start, AreaScroll.step(two, start, -1, 0), "left of the first: stays");
        assertEquals(start, AreaScroll.step(two, start, 0, -1), "above the first row: stays");

        viewFiles("screens/HOME@ragged", new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0),
                new AreaSurvey.View(2, 0), new AreaSurvey.View(0, 1), new AreaSurvey.View(2, 1));
        AreaScroll.Viewed ragged = one(MapScreen.of(Setup.named("Home")).withInput("island",
                grid.views("screens/HOME@ragged").columns(3)), List.of(), resources);
        assertEquals(new AreaSurvey.View(2, 0), AreaScroll.step(ragged, new AreaSurvey.View(2, 1), 0, -1),
                "up from a row missing a column: the same column, not the same place in the row");

        Scrolling line = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.drag(Order.WEST, 200,
                Duration.ofMillis(300))).axes(Axes.HORIZONTAL).views("screens/HOME@island").columns(2).rows(1);
        viewFiles("screens/HOME@strip", new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0),
                new AreaSurvey.View(2, 0));
        AreaScroll.Viewed strip = one(MapScreen.of(Setup.named("Home")).withInput("island",
                line.views("screens/HOME@strip").columns(3)), List.of(), resources);
        AreaSurvey.View middle = new AreaSurvey.View(1, 0);
        assertEquals(new AreaSurvey.View(2, 0), AreaScroll.step(strip, middle, 1, 0), "right: the next");
        assertEquals(new AreaSurvey.View(2, 0), AreaScroll.step(strip, middle, 0, 1), "down: the next too");
        assertEquals(new AreaSurvey.View(0, 0), AreaScroll.step(strip, middle, 0, -1), "up: the one before");
        assertEquals(new AreaSurvey.View(2, 0), AreaScroll.step(strip, new AreaSurvey.View(2, 0), 1, 0),
                "past the last: stays");
    }

    @Test
    void aSidewaysAreaIsDrawn() throws IOException {
        viewFiles("screens/HOME@island", new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0),
                new AreaSurvey.View(2, 0));
        Scrolling island = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.drag(Order.WEST, 200,
                Duration.ofMillis(300))).axes(Axes.HORIZONTAL).views("screens/HOME@island").columns(4).rows(1);
        MapScreen screen = MapScreen.of(Setup.named("Home")).withInput("island", island);
        AreaScroll.Viewed viewed = one(screen, List.of(), resources);
        assertEquals(3, viewed.views().size(), "the view with no picture left out");
        assertEquals(1, AreaScroll.grid(viewed).size(), "one strip across");
    }

    @Test
    void selectingAPartShowsItsView() throws IOException {
        viewFiles("screens/HOME@island", new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0),
                new AreaSurvey.View(2, 0));
        ImageTemplate portalPicture = ImageTemplate.of("portal", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
        Scrolling island = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.drag(Order.WEST, 200,
                        Duration.ofMillis(300))).axes(Axes.HORIZONTAL).views("screens/HOME@island").columns(3).rows(1)
                .places(List.of(Inside.of(portalPicture, 0.3, 0.6).column(2).row(0)));
        Button portal = Button.of(portalPicture);
        MapScreen screen = MapScreen.of(Setup.named("Home")).withInput("island", island).withInput("portal", portal);
        AreaScroll.Viewed viewed = one(screen, List.of(row("portal")), resources);

        assertEquals(new AreaSurvey.View(0, 0), AreaScroll.shown(viewed, null, null), "the start, at first");
        assertEquals(new AreaSurvey.View(1, 0), AreaScroll.shown(viewed, null, new AreaSurvey.View(1, 0)),
                "the view clicked in the strip stays");
        assertEquals(new AreaSurvey.View(2, 0), AreaScroll.shown(viewed, "portal", new AreaSurvey.View(1, 0)),
                "a part picked shows its view");
        assertEquals(new AreaSurvey.View(1, 0), AreaScroll.shown(viewed, "back", new AreaSurvey.View(1, 0)),
                "a part of no view here changes nothing");
        assertEquals(new AreaSurvey.View(0, 0), AreaScroll.shown(viewed, null, new AreaSurvey.View(5, 0)),
                "a view gone since: the start");
    }

    @Test
    void aPartOfAViewWithNoPictureStaysOnTheShot() throws IOException {
        viewFiles("screens/HOME@island", new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0));
        ImageTemplate portalPicture = ImageTemplate.of("portal", new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB));
        Scrolling island = Scrolling.of(Area.ofFrame(0, 0.25, 1, 0.75), Scroll.drag(Order.WEST, 200,
                        Duration.ofMillis(300))).axes(Axes.HORIZONTAL).views("screens/HOME@island").columns(3).rows(1)
                .places(List.of(Inside.of(portalPicture, 0.3, 0.6).column(2).row(0)));
        Button portal = Button.of(portalPicture);
        MapScreen screen = MapScreen.of(Setup.named("Home")).withInput("island", island).withInput("portal", portal);
        List<Row> rows = List.of(row("portal"));
        AreaScroll.Viewed viewed = one(screen, rows, resources);
        assertTrue(viewed.parts().isEmpty(), "its view's picture is gone: nowhere to draw it");
        assertTrue(!AreaScroll.inViews(List.of(viewed), rows.getFirst()), "so it is drawn on the shot, never lost");
        assertEquals(new AreaSurvey.View(0, 0), AreaScroll.shown(viewed, "portal", null), "never a view with no picture");
    }

    @Test
    void theViewStaysOnItsContentAndTheBarSaysWhere() {
        assertEquals(0, AreaScroll.clamp(-40, 300, 1200));
        assertEquals(900, AreaScroll.clamp(5000, 300, 1200), "the bottom of the content at the box's bottom");
        assertEquals(0, AreaScroll.clamp(50, 300, 200), "a content shorter than its box never scrolls");
        assertEquals(75, AreaScroll.barHeight(300, 1200), "its share of the box");
        assertEquals(0, AreaScroll.barTop(0, 300, 1200));
        assertEquals(225, AreaScroll.barTop(900, 300, 1200), "at the end: the bar's bottom at the box's bottom");
    }

    /** With nothing else to say which view to show, it is the one the screen's own picture shows. */
    @Test
    void theViewLikeTheScreensPictureIsFound() {
        Image left = plain(40, 40, Color.DARKBLUE);
        Image right = plain(40, 40, Color.ORANGE);
        WritableImage shot = plain(100, 100, Color.WHITE);
        for (int x = 20; x < 80; x++) {
            for (int y = 20; y < 80; y++) shot.getPixelWriter().setColor(x, y, Color.DARKORANGE);
        }
        AreaSurvey.View second = new AreaSurvey.View(1, 0);
        Map<AreaSurvey.View, Image> views = new LinkedHashMap<>();
        views.put(new AreaSurvey.View(0, 0), left);
        views.put(second, right);
        assertEquals(Optional.of(second), AreaScroll.nearest(views,
                new AreaScroll.Seen(shot, new Rectangle2D(20, 20, 60, 60))));
        assertEquals(Optional.empty(), AreaScroll.nearest(Map.of(), new AreaScroll.Seen(shot,
                new Rectangle2D(20, 20, 60, 60))));
    }

    private static WritableImage plain(int width, int height, Color colour) {
        WritableImage image = new WritableImage(width, height);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) image.getPixelWriter().setColor(x, y, colour);
        }
        return image;
    }
}
