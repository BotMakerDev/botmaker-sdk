// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.map.ScreenCards.RowState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

    private static Row row(String field, Button button) {
        return new Row(field, button, field, field, RowState.UNTRIED, "untried", "button", null, null, List.of(), "",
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
        List<Row> rows = List.of(row("about", about), row("back", picture));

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
        AreaScroll.Placed part = AreaScroll.of(screen, List.of(row("about", about)), null, 400, 400, resources)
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

    @Test
    void theViewStaysOnItsContentAndTheBarSaysWhere() {
        assertEquals(0, AreaScroll.clamp(-40, 300, 1200));
        assertEquals(900, AreaScroll.clamp(5000, 300, 1200), "the bottom of the content at the box's bottom");
        assertEquals(0, AreaScroll.clamp(50, 300, 200), "a content shorter than its box never scrolls");
        assertEquals(75, AreaScroll.barHeight(300, 1200), "its share of the box");
        assertEquals(0, AreaScroll.barTop(0, 300, 1200));
        assertEquals(225, AreaScroll.barTop(900, 300, 1200), "at the end: the bar's bottom at the box's bottom");
    }
}
