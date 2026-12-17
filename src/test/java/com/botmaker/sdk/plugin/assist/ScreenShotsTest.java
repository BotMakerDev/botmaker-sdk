// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.pictures.MapShape;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A screen's shot is the file its Java names (2026-10-22), never one found by its constant; read, never evaluated. */
class ScreenShotsTest {

    @Test
    void aShotIsTheFileItsJavaNamesKeptAtTheCapturesSize(@TempDir Path resources) {
        MapShape map = map(Map.of("HOME", "Setup.named(\"Home\").shot(\"screens/front.png\")"));
        assertTrue(ScreenShots.write(resources.resolve("screens/front.png"),
                new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB)));

        assertEquals(Optional.of(resources.resolve("screens/front.png")), ScreenShots.file(resources, map, "HOME"));
        assertEquals(new Size(1920, 1080), ScreenShots.size(ScreenShots.file(resources, map, "HOME").orElseThrow()),
                "the frame as captured");
        assertTrue(ScreenShots.has(resources, map, "HOME"));

        ScreenShots.remove(resources, map.screens().get("HOME"));
        assertFalse(Files.exists(resources.resolve("screens/front.png")));
        assertFalse(ScreenShots.has(resources, map, "HOME"));
        assertEquals(new Size(), ScreenShots.size(null), "no shot, no size");
    }

    @Test
    void aShotOfAnotherSizeThanTheBotsIsSaidByItsFile(@TempDir Path resources) {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\").shot(\"screens/HOME.png\")");
        screens.put("PHOTO", "Setup.named(\"Photo\").shot(\"screens/PHOTO.png\").variants(List.of("
                + "ScreenVariant.named(\"Night\").shot(\"screens/PHOTO@night.png\")))");
        screens.put("SHOP", "Setup.named(\"Shop\")");
        MapShape map = map(screens);
        ScreenShots.write(resources.resolve("screens/HOME.png"), new BufferedImage(108, 192, BufferedImage.TYPE_INT_RGB));
        ScreenShots.write(resources.resolve("screens/PHOTO.png"), new BufferedImage(120, 192, BufferedImage.TYPE_INT_RGB));
        ScreenShots.write(resources.resolve("screens/PHOTO@night.png"),
                new BufferedImage(108, 240, BufferedImage.TYPE_INT_RGB));

        List<String> off = ScreenShots.offSize(resources, map, null, new Size(108, 192));
        assertEquals(2, off.size(), off.toString());
        assertTrue(off.getFirst().startsWith("Photo's shot screens/PHOTO.png is 120×192, not the bot's 108×192"),
                off.getFirst());
        assertTrue(off.get(1).contains("screens/PHOTO@night.png is 108×240"), "a look's shot too");
        assertEquals(List.of(), ScreenShots.offSize(resources, map, "HOME", new Size(108, 192)), "one screen only");
        assertEquals(List.of(), ScreenShots.offSize(resources, map, null, new Size()), "a bot of no size: none");
    }

    @Test
    void aWebsitesShotIsItsWholePageAndReplacesOneOfItsViewportAlone(@TempDir Path resources) {
        MapShape map = map(Map.of("HOME", "Setup.named(\"Home\").route(\"/\").shot(\"screens/HOME.png\")"));
        ScreenShots.write(resources.resolve("screens/HOME.png"), new BufferedImage(144, 3000, BufferedImage.TYPE_INT_RGB));
        assertEquals(List.of(), ScreenShots.offSize(resources, map, null, new Size(144, 90)),
                "a website's page as tall as it is, at the bot's width");
        ScreenShots.write(resources.resolve("screens/HOME.png"), new BufferedImage(200, 3000, BufferedImage.TYPE_INT_RGB));
        assertEquals(1, ScreenShots.offSize(resources, map, null, new Size(144, 90)).size(), "another width is off");
    }

    @Test
    void aFileNamedAfterTheConstantIsNoShotWhileTheJavaNamesNone(@TempDir Path resources) {
        MapShape map = map(Map.of("HOME", "Setup.named(\"Home\")"));
        ScreenShots.write(resources.resolve("screens/HOME.png"), new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB));

        assertEquals(Optional.empty(), ScreenShots.file(resources, map, "HOME"));
        assertFalse(ScreenShots.has(resources, map, "HOME"));
    }

    @Test
    void aFirstShotTakesAPathNoOtherScreenNames() {
        Map<String, String> screens = new LinkedHashMap<>();
        // Shop was Home once: renamed, it kept Home's file.
        screens.put("SHOP", "Setup.named(\"Shop\").shot(\"screens/HOME.png\")");
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("EVENT", "Setup.named(\"Event\").variants(List.of("
                + "ScreenVariant.named(\"Halloween 2026\").shot(\"screens/EVENT@halloween-2026.png\")))");
        MapShape map = map(screens);

        assertEquals("screens/HOME_2.png", ScreenShots.fresh(map, "HOME", null));
        assertEquals("screens/EVENT.png", ScreenShots.fresh(map, "EVENT", null));
        assertEquals("screens/EVENT@halloween-2026_2.png", ScreenShots.fresh(map, "EVENT", "Halloween 2026"));
        assertEquals("screens/EVENT@winter.png", ScreenShots.fresh(map, "EVENT", "Winter"));
    }

    @Test
    void aLookShowsItsOwnShotElseTheScreens(@TempDir Path resources) {
        MapShape map = map(Map.of("EVENT", "Setup.named(\"Event\").shot(\"screens/EVENT.png\").variants(List.of("
                + "ScreenVariant.named(\"Halloween\").shot(\"screens/EVENT@halloween.png\"), "
                + "ScreenVariant.named(\"Winter\")))"));
        ScreenShots.write(resources.resolve("screens/EVENT.png"), new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB));
        ScreenShots.write(resources.resolve("screens/EVENT@halloween.png"),
                new BufferedImage(100, 50, BufferedImage.TYPE_INT_RGB));
        Path look = resources.resolve("screens/EVENT@halloween.png");

        assertEquals(Optional.of(look), ScreenShots.shown(resources, map, "EVENT", "Halloween"));
        assertEquals(ScreenShots.file(resources, map, "EVENT"), ScreenShots.shown(resources, map, "EVENT", "Winter"),
                "a look with no shot of its own shows the screen's");
        assertEquals(ScreenShots.file(resources, map, "EVENT"), ScreenShots.file(resources, map, "EVENT", " "));

        ScreenShots.remove(resources, map.screens().get("EVENT"));
        assertFalse(Files.exists(look), "a screen gone takes its looks' shots along");
    }

    @Test
    void aShotTakenBeforeTheJavaNamedItIsFoundByItsConstantOnce(@TempDir Path resources) {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        // Shop was Arena once: renamed, it names Arena's file, which is no longer Arena's.
        screens.put("SHOP", "Setup.named(\"Shop\").shot(\"screens/ARENA.png\")");
        screens.put("ARENA", "Setup.named(\"Arena\")");
        screens.put("BAG", "Setup.named(\"Bag\")");
        screens.put("EVENT", "Setup.named(\"Event\").shot(\"screens/EVENT.png\").variants(List.of("
                + "ScreenVariant.named(\"Halloween\"), ScreenVariant.named(\"Winter\")))");
        for (String file : List.of("HOME", "ARENA", "EVENT", "EVENT@halloween")) {
            ScreenShots.write(resources.resolve("screens/" + file + ".png"),
                    new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB));
        }

        assertEquals(List.of(new ScreenShots.Unnamed("HOME", null, "screens/HOME.png"),
                        new ScreenShots.Unnamed("EVENT", "Halloween", "screens/EVENT@halloween.png")),
                ScreenShots.unnamed(resources, map(screens)),
                "Arena's file is Shop's, Bag has no file, Winter has no file, Event names its own already");
        assertEquals(List.of(), ScreenShots.unnamed(null, map(screens)));
    }

    @Test
    void aScrollingAreasPagesAreNoFirstShotsPath() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("BAG", "Setup.named(\"Bag\")");
        screens.put("BAG.items", "Scrolling.of(Area.ofFrame(0.0, 0.1, 1.0, 0.9), Scroll.wheel(-3))"
                + ".content(\"screens/HOME.png\")");
        MapShape map = map(screens);

        assertEquals("screens/HOME_2.png", ScreenShots.fresh(map, "HOME", null), "an area's content holds that path");
    }

    private static MapShape map(Map<String, String> screens) {
        return MapSeeds.shape(screens, Map.of());
    }
}
