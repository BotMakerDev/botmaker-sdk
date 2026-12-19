// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What survey_area writes of what it surveyed (2026-11-28). */
class AreaToolsTest {

    private static final BufferedImage FRAME = new BufferedImage(1000, 2000, BufferedImage.TYPE_INT_RGB);
    private static final ImageTemplate TITLE = new ImageTemplate("images/settings_title.png");

    @Test
    void theBoxIsMeasuredFromTheMarkerWhenItShowsOutsideIt() {
        Rect box = new Rect(0, 300, 1000, 1700);
        Area anchored = AreaTools.boxOf(box, TITLE, new Rect(100, 100, 200, 100), FRAME);
        assertEquals(TITLE, anchored.anchor());
        assertEquals(box, anchored.place(new Rect(100, 100, 200, 100)), "placed back where it was measured");
        Area ofFrame = AreaTools.boxOf(box, TITLE, new Rect(100, 400, 200, 100), FRAME);
        assertTrue(ofFrame.isOfFrame(), "a marker inside the box anchors nothing");
        assertEquals(Area.ofFrame(0, 0.15, 1, 0.85), ofFrame);
        assertEquals(Area.ofFrame(0, 0.15, 1, 0.85), AreaTools.boxOf(box, null, null, FRAME));
    }

    /**
     * A view is looked in at its place on a frame of the shot's size, so a picture is sized as on the game, and a part
     * found there comes back in the view's own pixels; one whose middle falls outside the box is not the view's
     * (2026-12-09).
     */
    @Test
    void aViewIsLookedInAtItsPlaceOnTheFrame() {
        Rect box = new Rect(0, 500, 1000, 1000);
        BufferedImage view = new BufferedImage(1000, 1000, BufferedImage.TYPE_INT_RGB);
        view.setRGB(10, 20, 0xFF0000);
        BufferedImage frame = AreaTools.onFrame(view, box, FRAME);
        assertEquals(FRAME.getWidth(), frame.getWidth());
        assertEquals(FRAME.getHeight(), frame.getHeight());
        assertEquals(0xFF0000, frame.getRGB(10, 520) & 0xFFFFFF, "the view's pixel sits at its place on the frame");
        assertEquals(Optional.of(new Rect(100, 200, 50, 40)),
                AreaTools.inView(Optional.of(new Rect(100, 700, 50, 40)), box));
        assertTrue(AreaTools.inView(Optional.of(new Rect(100, 100, 50, 40)), box).isEmpty(),
                "above the box: not on the view");
    }

    /** A part in the overlap of two views is placed once, in the view where it sits nearest the middle (2026-12-08). */
    @Test
    void aMemberInTwoViewsIsPlacedWhereItIsMostCentral() {
        Rect box = new Rect(0, 100, 400, 300);
        Map<AreaSurvey.View, Rect> on = new LinkedHashMap<>();
        on.put(new AreaSurvey.View(0, 0), new Rect(340, 120, 40, 40));
        on.put(new AreaSurvey.View(1, 0), new Rect(40, 120, 40, 40));
        on.put(new AreaSurvey.View(2, 0), new Rect(0, 0, 10, 10));
        AreaTools.Seen seen = AreaTools.central(on, box).orElseThrow();
        assertEquals(new AreaSurvey.View(1, 0), seen.view());
        assertEquals(new Rect(40, 120, 40, 40), seen.at());
        assertTrue(AreaTools.central(Map.of(), box).isEmpty(), "found on no view: not placed");
    }

    /** A survey writes one file per view it took, and none for a view it did not, nor one an earlier survey left. */
    @Test
    void aSurveyWritesOneFilePerViewAndNoBlankViews(@TempDir Path resources) throws IOException {
        Scrolling area = Scrolling.of(Area.ofFrame(0, 0.1, 1, 0.8), Scroll.wheel(-3)).axes(Axes.BOTH)
                .views("screens/HOME@island").columns(2).rows(2);
        Path folder = resources.resolve("screens/HOME@island");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("5-5.png"), "left by an earlier survey");
        Map<AreaSurvey.View, BufferedImage> views = new LinkedHashMap<>();
        // A short last row: (1, 1) is not there.
        for (AreaSurvey.View view : List.of(new AreaSurvey.View(0, 0), new AreaSurvey.View(1, 0),
                new AreaSurvey.View(0, 1))) {
            views.put(view, new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB));
        }
        assertTrue(ScreenShots.writeViews(resources, area, views));
        assertTrue(Files.isRegularFile(resources.resolve(area.viewFile(0, 0))));
        assertTrue(Files.isRegularFile(resources.resolve(area.viewFile(1, 0))));
        assertTrue(Files.isRegularFile(resources.resolve(area.viewFile(0, 1))));
        assertFalse(Files.exists(resources.resolve(area.viewFile(1, 1))), "a view not taken has no blank picture");
        assertFalse(Files.exists(folder.resolve("5-5.png")), "an earlier survey's view goes");
        Path bot = Files.createDirectories(resources.resolve("bot"));
        Path outside = Files.createDirectories(resources.resolve("outside"));
        Files.writeString(outside.resolve("0-1.png"), "not the bot's");
        assertFalse(ScreenShots.writeViews(bot, area.views("../outside"), views), "a folder outside is refused");
        assertTrue(Files.exists(outside.resolve("0-1.png")), "and left alone");
    }

    @Test
    void anAreaIsScrolledAsItsAxesSay() {
        assertEquals(-5, AreaTools.scrollFor(Axes.VERTICAL, -5, FRAME).notches());
        assertEquals(Order.WEST, AreaTools.scrollFor(Axes.HORIZONTAL, null, FRAME).drag());
        assertEquals(333, AreaTools.scrollFor(Axes.BOTH, null, FRAME).px());
    }
}
