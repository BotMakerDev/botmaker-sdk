// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.screens.PageUnknown;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which pages of a bot's runs are one screen, and which have a card no more. */
class UnknownScreenTest {

    private static final ScreenGraph MAP = NeighboursTest.map();
    private static final List<Rect> MENU = List.of(new Rect(10, 10, 80, 20), new Rect(10, 50, 60, 20),
            new Rect(10, 90, 90, 20), new Rect(10, 130, 70, 20));
    private static final List<Rect> FORM = List.of(new Rect(200, 10, 80, 20), new Rect(200, 60, 60, 20),
            new Rect(200, 110, 90, 20), new Rect(200, 160, 70, 20));

    private static BufferedImage plain(Color color) {
        BufferedImage image = new BufferedImage(72, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 72, 40);
        g.dispose();
        return image;
    }

    private static PageUnknown.Saved met(String run, long at, String from, String by, Color color, List<Rect> words) {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try {
            ImageIO.write(plain(color), "png", png);
        } catch (IOException impossible) {
            throw new AssertionError(impossible);
        }
        return new PageUnknown.Saved(run, "page-unknown-01.json", new PageUnknown(at, List.of(), from, by,
                new PageUnknown.Shot(Base64.getEncoder().encodeToString(png.toByteArray()), 720, 400, words)));
    }

    private static List<UnknownScreen> at(PageUnknown.Saved... met) {
        return UnknownScreen.at(Arrays.asList(met), List.of(), List.of(), MAP);
    }

    @Test
    void oneScreenMetByTwoRunsIsOneCard() {
        List<UnknownScreen> all = at(met("r2", 20, null, null, Color.RED, List.of()),
                met("r1", 10, "SHOP", "offer", Color.RED, List.of()));
        assertEquals(1, all.size());
        UnknownScreen one = all.getFirst();
        assertEquals("?r1/page-unknown-01.json", one.id(), "the first page's, so a run that meets it again keeps it");
        assertEquals(2, one.times());
        assertEquals(10, one.firstAt());
        assertEquals(20, one.page().atMillis());
        assertEquals("SHOP", one.from(), "the last page that says");
        assertEquals("offer", one.by());
        assertEquals("r2", one.run());
    }

    @Test
    void whereTheWordsStandDecidesBeforeThePicture() {
        assertEquals(1, at(met("r2", 20, null, null, Color.RED, MENU), met("r1", 10, null, null, Color.BLUE, MENU))
                .size(), "a background that moves");
        assertEquals(2, at(met("r2", 20, null, null, Color.WHITE, MENU), met("r1", 10, null, null, Color.WHITE, FORM))
                .size(), "two white pages of an app");
        assertEquals(2, at(met("r2", 20, null, null, Color.RED, List.of()),
                met("r1", 10, null, null, Color.BLUE, List.of())).size());
    }

    @Test
    void pagesWithoutAPictureAreToldByTheirTree() {
        PageUnknown.Node node = new PageUnknown.Node("next", "Button", "Next", "", false, new Rect(1, 2, 3, 4),
                List.of());
        PageUnknown.Node other = new PageUnknown.Node("back", "Button", "Back", "", false, new Rect(1, 2, 3, 4),
                List.of());
        assertEquals(2, at(new PageUnknown.Saved("r1", "a", new PageUnknown(1, List.of(node))),
                new PageUnknown.Saved("r1", "b", new PageUnknown(2, List.of(node))),
                new PageUnknown.Saved("r1", "c", new PageUnknown(3, List.of(other)))).size());
    }

    @Test
    void anIgnoredScreenStaysOffUntilItLooksDifferent() {
        PageUnknown ignored = met("r1", 10, null, null, Color.WHITE, MENU).page();
        List<UnknownScreen> left = UnknownScreen.at(List.of(met("r2", 20, null, null, Color.WHITE, MENU),
                met("r3", 30, null, null, Color.WHITE, FORM)), List.of(ignored), List.of(), MAP);
        assertEquals(List.of("r3"), left.stream().map(UnknownScreen::run).toList());
    }

    @Test
    void aScreenMappedSinceHasNoCard() {
        List<PageUnknown.Saved> met = List.of(met("r1", 10, "SHOP", "offer", Color.RED, List.of()));
        assertTrue(mapped(met, new UnknownScreen.Mapped("BAG", plain(Color.RED), 11)).isEmpty(), "it looks like it");
        assertTrue(mapped(met, new UnknownScreen.Mapped("OFFER", plain(Color.BLUE), 11)).isEmpty(),
                "its button opens it");
        assertEquals(1, mapped(met, new UnknownScreen.Mapped("BAG", plain(Color.BLUE), 11)).size());
        assertEquals(1, mapped(met, new UnknownScreen.Mapped("OFFER", plain(Color.RED), 9)).size(),
                "met after its shot was taken: the map did not know it");
    }

    private static List<UnknownScreen> mapped(List<PageUnknown.Saved> met, UnknownScreen.Mapped screen) {
        return UnknownScreen.at(met, List.of(), List.of(screen), MAP);
    }

    @Test
    void theTimesItWasMetAreSaid() {
        assertEquals("Met once, on 01-01 00:01.", ScreenPanel.met(1, 60_000, 60_000, ZoneOffset.UTC));
        assertEquals("Met 3 times, from 01-01 00:01 to 01-01 01:00.", ScreenPanel.met(3, 60_000, 3_600_000,
                ZoneOffset.UTC));
    }
}
