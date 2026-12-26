// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.screens.GroupFixtures;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.plugin.assist.MapAudit.Audit;
import com.botmaker.sdk.plugin.assist.MapAudit.Spot;
import com.botmaker.sdk.plugin.assist.MapAudit.Where;
import com.botmaker.sdk.plugin.MapSeeds;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A screen's shot checked: each picture it names at its place, away from it, or not on the shot. */
class MapAuditTest {

    private static final int WIDTH = 640;
    private static final int HEIGHT = 360;
    private static final int SIZE = 40;

    /** Where Home's Java names its shot. */
    private static final String SHOT = "screens/HOME.png";

    @TempDir
    Path resources;

    /**
     * Home's shot: its marker and {@code here} where they were cut, {@code moved} 100 px right and 50 down of its place,
     * {@code gone} and the {@code event} that comes and goes not on it.
     */
    private Map<String, FrameCut> home() throws IOException {
        Map<String, Rect> places = Map.of("home", new Rect(20, 20, SIZE, SIZE), "here", new Rect(200, 100, SIZE, SIZE),
                "moved", new Rect(400, 200, SIZE, SIZE), "gone", new Rect(100, 250, SIZE, SIZE),
                "event", new Rect(300, 20, SIZE, SIZE));
        BufferedImage shot = noise(WIDTH, HEIGHT, 1);
        Graphics2D g = shot.createGraphics();
        long seed = 10;
        for (String name : List.of("home", "here", "moved", "gone", "event")) {
            BufferedImage picture = noise(SIZE, SIZE, seed++);
            Path file = TemplateLibrary.fileForName(resources, name);
            Files.createDirectories(file.getParent());
            ImageIO.write(picture, "png", file.toFile());
            Rect at = places.get(name);
            if (name.equals("moved")) g.drawImage(picture, at.x() + 100, at.y() + 50, null);
            else if (!name.equals("gone") && !name.equals("event")) g.drawImage(picture, at.x(), at.y(), null);
        }
        g.dispose();
        Path shotFile = resources.resolve(SHOT);
        Files.createDirectories(shotFile.getParent());
        ImageIO.write(shot, "png", shotFile.toFile());
        return Map.of("home", FrameCut.of(WIDTH, HEIGHT, places.get("home")),
                "here", FrameCut.of(WIDTH, HEIGHT, places.get("here")),
                "moved", FrameCut.of(WIDTH, HEIGHT, places.get("moved")),
                "gone", FrameCut.of(WIDTH, HEIGHT, places.get("gone")),
                "event", FrameCut.of(WIDTH, HEIGHT, places.get("event")));
    }

    private static MapScreen screen() {
        return MapFixtures.screen(marks("home"), Setup.named("Home").shot(SHOT), Button.of(picture("here")),
                Button.of(picture("moved")), Button.of(picture("gone")), Button.of(picture("event")).occasional());
    }

    @Test
    void eachPictureIsAtItsPlaceAwayFromItOrNotOnTheShot() throws IOException {
        Map<String, FrameCut> cuts = home();
        Audit audit = MapAudit.of(resources, 0.9, cuts, "HOME", screen()).orElseThrow();
        assertTrue(audit.showsMarker());
        assertEquals(Where.AT_PLACE, audit.of("home").orElseThrow().where());
        assertEquals(Where.AT_PLACE, audit.of("here").orElseThrow().where());
        Spot moved = audit.of("moved").orElseThrow();
        assertEquals(Where.ELSEWHERE, moved.where());
        assertEquals(100, moved.dx());
        assertEquals(50, moved.dy());
        Spot gone = audit.of("gone").orElseThrow();
        assertEquals(Where.MISSING, gone.where());
        assertTrue(gone.sure(), "an input always there that is missing is a fault");
        Spot event = audit.of("event").orElseThrow();
        assertEquals(Where.MISSING, event.where());
        assertFalse(event.sure(), "one that comes and goes, missing, is only a note");
        // Made once for the same files and places.
        assertSame(audit, MapAudit.of(resources, 0.9, cuts, "HOME", screen()).orElseThrow());
    }

    /** A web page's element is found by the tree on a run; on the map its own shot is looked for on the screen's. */
    @Test
    void anElementsShotIsFoundOnTheScreensShot() throws IOException {
        BufferedImage link = noise(SIZE, SIZE, 50);
        writeShot(SHOT, Map.of(link, new Rect(120, 80, SIZE, SIZE)));
        for (Map.Entry<String, BufferedImage> shot : Map.of("elements/pricing.png", link,
                "elements/gone.png", noise(SIZE, SIZE, 51)).entrySet()) {
            Path file = resources.resolve(shot.getKey());
            Files.createDirectories(file.getParent());
            ImageIO.write(shot.getValue(), "png", file.toFile());
        }
        MapScreen screen = MapFixtures.screen(Setup.named("Home").shot(SHOT),
                Button.of(Element.byId("pricing").shot("elements/pricing.png")),
                Button.of(Element.byId("gone").shot("elements/gone.png")));

        Audit audit = MapAudit.of(resources, 0.9, Map.of(), "HOME", screen).orElseThrow();

        // By its button's picture id, as a card asks.
        Spot pricing = audit.of("pricing").orElseThrow();
        assertEquals(Where.AT_PLACE, pricing.where());
        assertEquals(new Rect(120, 80, SIZE, SIZE), pricing.at());
        assertEquals(Where.MISSING, audit.of("gone").orElseThrow().where());
    }

    /** A row below the fold, placed in a surveyed list, is checked on the list's whole content (2026-11-28). */
    @Test
    void aPartPlacedInAnAreaIsFoundOnItsContentNotTheShot() throws IOException {
        BufferedImage about = noise(SIZE, SIZE, 53);
        writeShot(SHOT, Map.of(noise(SIZE, SIZE, 54), new Rect(10, 10, SIZE, SIZE)));
        Path content = resources.resolve("screens/HOME@list.png");
        BufferedImage whole = noise(300, 900, 55);
        whole.getGraphics().drawImage(about, 60, 700, null);
        ImageIO.write(whole, "png", content.toFile());
        Path file = resources.resolve("elements/about.png");
        Files.createDirectories(file.getParent());
        ImageIO.write(about, "png", file.toFile());
        Scrolling list = Scrolling.of(Area.ofFrame(0, 0.2, 1, 0.8), Scroll.wheel(-3))
                .content("screens/HOME@list.png").tall(3);
        Element row = Element.byId("about").shot("elements/about.png");
        MapScreen placed = MapFixtures.screen(Setup.named("Home").shot(SHOT),
                list.places(List.of(Inside.of(row, 0.3, 2.4))), Button.of(row));
        assertEquals(Where.AT_PLACE, MapAudit.of(resources, 0.9, Map.of(), "HOME", placed).orElseThrow()
                .of("about").orElseThrow().where());
        MapScreen unplaced = MapFixtures.screen(Setup.named("Home").shot(SHOT), list, Button.of(row));
        assertEquals(Where.MISSING, MapAudit.of(resources, 0.9, Map.of(), "HOME", unplaced).orElseThrow()
                .of("about").orElseThrow().where(), "on the shot only, it is missing");
    }

    /** nunu.ai: "home" in the bar and again in the footer; the footer's, the page's second, is boxed on the footer. */
    @Test
    void anElementShownTwiceAlikeIsBoxedAtItsOwnIndex() throws IOException {
        BufferedImage link = noise(SIZE, SIZE, 52);
        writeShot(SHOT, Map.of(link, new Rect(120, 10, SIZE, SIZE)));
        BufferedImage shot = ImageIO.read(resources.resolve(SHOT).toFile());
        shot.getGraphics().drawImage(link, 40, 200, null);
        ImageIO.write(shot, "png", resources.resolve(SHOT).toFile());
        Path file = resources.resolve("elements/home.png");
        Files.createDirectories(file.getParent());
        ImageIO.write(link, "png", file.toFile());
        Path again = resources.resolve("elements/home_3.png");
        ImageIO.write(link, "png", again.toFile());
        MapScreen screen = MapFixtures.screen(Setup.named("Home").shot(SHOT),
                Button.of(Element.byId("home").shot("elements/home.png")),
                Button.of(Element.byId("home").index(1).shot("elements/home_3.png")));

        Audit audit = MapAudit.of(resources, 0.9, Map.of(), "HOME", screen).orElseThrow();

        assertEquals(new Rect(120, 10, SIZE, SIZE), audit.of("home").orElseThrow().at(), "the bar's, the first");
        assertEquals(new Rect(40, 200, SIZE, SIZE), audit.of("home_3").orElseThrow().at(), "the footer's, below it");
    }

    /** Hades II: the Options skull crowns Save slots too, whose shot came after the skull was cut. */
    @Test
    void aMarkerAnotherScreensShotShowsIsSaid() throws IOException {
        BufferedImage skull = noise(SIZE, SIZE, 20);
        BufferedImage choose = noise(SIZE, SIZE, 21);
        for (Map.Entry<String, BufferedImage> picture : Map.of("skull", skull, "choose", choose).entrySet()) {
            Path file = TemplateLibrary.fileForName(resources, picture.getKey());
            Files.createDirectories(file.getParent());
            ImageIO.write(picture.getValue(), "png", file.toFile());
        }
        writeShot("screens/OPTIONS.png", Map.of(skull, new Rect(300, 10, SIZE, SIZE)));
        writeShot("screens/SAVE_SLOTS.png", Map.of(skull, new Rect(300, 10, SIZE, SIZE),
                choose, new Rect(200, 100, SIZE, SIZE)));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("OPTIONS", MapFixtures.screen(marks("skull"), Setup.named("Options")
                .shot("screens/OPTIONS.png")));
        screens.put("SAVE_SLOTS", MapFixtures.screen(marks("choose"), Setup.named("Save slots")
                .shot("screens/SAVE_SLOTS.png")));

        List<String> said = MapAudit.clashes(resources, 0.9, Map.of(), ScreenGraph.of(screens), null);

        assertEquals(1, said.size(), said.toString());
        assertTrue(said.getFirst().startsWith("Options: "), said.toString());
        assertTrue(said.getFirst().contains("Save slots's shot too"), said.toString());
    }

    /**
     * A page whose shot still shows its opener's markers may be a window over it; an overlay and a plain page are not.
     */
    @Test
    void aPageShotOverItsOpenerIsFound() throws IOException {
        BufferedImage home = noise(SIZE, SIZE, 40);
        BufferedImage bag = noise(SIZE, SIZE, 41);
        for (Map.Entry<String, BufferedImage> picture : Map.of("home", home, "bag", bag).entrySet()) {
            Path file = TemplateLibrary.fileForName(resources, picture.getKey());
            Files.createDirectories(file.getParent());
            ImageIO.write(picture.getValue(), "png", file.toFile());
        }
        Rect at = new Rect(300, 10, SIZE, SIZE);
        Rect mid = new Rect(200, 100, SIZE, SIZE);
        writeShot("screens/HOME.png", Map.of(home, at));
        writeShot("screens/BAG.png", Map.of(home, at, bag, mid));
        writeShot("screens/SHOP.png", Map.of(bag, mid));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", MapFixtures.screen(marks("home"), Setup.named("Home").shot("screens/HOME.png"),
                MapFixtures.click("go")));
        Setup opened = Setup.named("Bag").from(BotConstants.input("HOME", "go")).shot("screens/BAG.png");
        screens.put("BAG", MapFixtures.screen(marks("bag"), opened));
        screens.put("INFO", MapFixtures.screen(marks("bag"), opened.overlay()));
        screens.put("SHOP", MapFixtures.screen(marks("bag"), Setup.named("Shop").from(BotConstants.input("HOME", "go"))
                .shot("screens/SHOP.png")));

        assertEquals(Map.of("BAG", "HOME"), MapAudit.overOpeners(resources, 0.9, Map.of(), ScreenGraph.of(screens),
                null));
        assertEquals(Map.of(), MapAudit.overOpeners(resources, 0.9, Map.of(), ScreenGraph.of(screens), "SHOP"));
    }

    /**
     * New markers that show on a shot the old ones showed on too add no clash: that shot holds the screen itself (a
     * dialogue's shot kept under it, Sword x Staff, 2026-12-07), and refusing them would keep the old ones it clashes
     * with as much.
     */
    @Test
    void aClashTheMarkersBeforeHadTooIsNoNewClash() throws IOException {
        BufferedImage panel = noise(SIZE, SIZE, 30);
        BufferedImage tag = noise(SIZE, SIZE, 31);
        BufferedImage fight = noise(SIZE, SIZE, 32);
        for (Map.Entry<String, BufferedImage> picture : Map.of("panel", panel, "tag", tag, "fight", fight).entrySet()) {
            Path file = TemplateLibrary.fileForName(resources, picture.getKey());
            Files.createDirectories(file.getParent());
            ImageIO.write(picture.getValue(), "png", file.toFile());
        }
        writeShot("screens/BATTLE.png", Map.of(panel, new Rect(300, 10, SIZE, SIZE), tag, new Rect(200, 10, SIZE, SIZE),
                fight, new Rect(200, 100, SIZE, SIZE)));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("DIALOGUE", MapFixtures.screen(marks("tag"), Setup.named("Dialogue").popup()));
        screens.put("BATTLE", MapFixtures.screen(marks("fight"), Setup.named("Battle").shot("screens/BATTLE.png")));
        ScreenGraph graph = ScreenGraph.of(screens);
        Markers tagged = graph.markers("DIALOGUE");
        Markers paneled = Markers.of(MapFixtures.screen(marks("panel"), Setup.named("Dialogue").popup()));

        assertTrue(MapAudit.clash(resources, 0.9, Map.of(), graph, "DIALOGUE", tagged).isPresent(), "the shot shows both");
        assertEquals(Optional.empty(), MapAudit.newClash(resources, 0.9, Map.of(), graph, "DIALOGUE", tagged, paneled));
        assertEquals("BATTLE", MapAudit.newClash(resources, 0.9, Map.of(), graph, "DIALOGUE", tagged,
                Markers.of(MapFixtures.screen(marks("nowhere"), Setup.named("Dialogue").popup()))).orElseThrow().screen(),
                "old markers that clashed nowhere leave the new clash said");
    }

    /**
     * A marker is looked for on another shot where a run looks, near its place: the same picture far from it tells a
     * run nothing. Looking over each whole shot was 120 of read_map's 123 s on Sword x Staff (2026-11-02).
     */
    @Test
    void aMarkerFarFromItsPlaceOnAnotherShotIsNoClash() throws IOException {
        BufferedImage badge = noise(SIZE, SIZE, 50);
        BufferedImage title = noise(SIZE, SIZE, 51);
        for (Map.Entry<String, BufferedImage> picture : Map.of("badge", badge, "title", title).entrySet()) {
            Path file = TemplateLibrary.fileForName(resources, picture.getKey());
            Files.createDirectories(file.getParent());
            ImageIO.write(picture.getValue(), "png", file.toFile());
        }
        Rect place = new Rect(300, 10, SIZE, SIZE);
        writeShot("screens/MENU.png", Map.of(badge, place));
        writeShot("screens/FAR.png", Map.of(badge, new Rect(40, 280, SIZE, SIZE),
                title, new Rect(200, 100, SIZE, SIZE)));
        writeShot("screens/NEAR.png", Map.of(badge, new Rect(310, 20, SIZE, SIZE),
                title, new Rect(200, 100, SIZE, SIZE)));
        Map<String, FrameCut> cuts = Map.of("badge", FrameCut.of(WIDTH, HEIGHT, place));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("MENU", MapFixtures.screen(marks("badge"), Setup.named("Menu")
                .shot("screens/MENU.png")));
        screens.put("FAR", MapFixtures.screen(marks("title"), Setup.named("Far").shot("screens/FAR.png")));

        assertEquals(List.of(), MapAudit.clashes(resources, 0.9, cuts, ScreenGraph.of(screens), null));

        screens.put("FAR", MapFixtures.screen(marks("title"), Setup.named("Near")
                .shot("screens/NEAR.png")));
        List<String> said = MapAudit.clashes(resources, 0.9, cuts, ScreenGraph.of(screens), null);
        assertEquals(1, said.size(), said.toString());
        assertTrue(said.getFirst().startsWith("Menu: "), said.toString());
    }

    /**
     * A picture with no place is looked for over the whole frame once: the near look already did it, and looking again
     * where it was missing doubled read_map's 400 s on Sword x Staff (2026-11-02).
     */
    @Test
    void aPictureWithNoPlaceIsLookedForOnce() throws IOException {
        Path file = TemplateLibrary.fileForName(resources, "lost");
        Files.createDirectories(file.getParent());
        ImageIO.write(noise(SIZE, SIZE, 30), "png", file.toFile());
        long before = MapAudit.SEARCHED.sum();
        List<MapAudit.Fit> fits = MapAudit.fits(resources, 0.9, Map.of(), List.of("lost"), noise(WIDTH, HEIGHT, 3));
        assertEquals(Where.MISSING, fits.getFirst().where());
        assertEquals(1, MapAudit.SEARCHED.sum() - before);
    }

    /** Each screen's markers on each other shot are matched once for the same files: a second read_map matches none. */
    @Test
    void clashesAreMatchedOnceForTheSameFiles() throws IOException {
        BufferedImage skull = noise(SIZE, SIZE, 40);
        BufferedImage choose = noise(SIZE, SIZE, 41);
        for (Map.Entry<String, BufferedImage> picture : Map.of("skull2", skull, "choose2", choose).entrySet()) {
            Path file = TemplateLibrary.fileForName(resources, picture.getKey());
            Files.createDirectories(file.getParent());
            ImageIO.write(picture.getValue(), "png", file.toFile());
        }
        writeShot("screens/A.png", Map.of(skull, new Rect(300, 10, SIZE, SIZE)));
        writeShot("screens/B.png", Map.of(choose, new Rect(200, 100, SIZE, SIZE)));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("A", MapFixtures.screen(marks("skull2"), Setup.named("A").shot("screens/A.png")));
        screens.put("B", MapFixtures.screen(marks("choose2"), Setup.named("B").shot("screens/B.png")));
        Path third = TemplateLibrary.fileForName(resources, "third2");
        ImageIO.write(noise(SIZE, SIZE, 42), "png", third.toFile());
        writeShot("screens/C.png", Map.of());
        screens.put("C", MapFixtures.screen(marks("third2"), Setup.named("C").shot("screens/C.png")));
        ScreenGraph graph = ScreenGraph.of(screens);

        long batches = MapAudit.BATCHES.sum();
        List<String> first = MapAudit.clashes(resources, 0.9, Map.of(), graph, null);
        assertEquals(3, MapAudit.BATCHES.sum() - batches, "one batch a shot, every screen's markers in it");
        long before = MapAudit.SEARCHED.sum();
        assertEquals(first, MapAudit.clashes(resources, 0.9, Map.of(), graph, null));
        assertEquals(0, MapAudit.SEARCHED.sum() - before);
    }

    private void writeShot(String path, Map<BufferedImage, Rect> pictures) throws IOException {
        BufferedImage shot = noise(WIDTH, HEIGHT, 2);
        Graphics2D g = shot.createGraphics();
        pictures.forEach((picture, at) -> g.drawImage(picture, at.x(), at.y(), null));
        g.dispose();
        Path file = resources.resolve(path);
        Files.createDirectories(file.getParent());
        ImageIO.write(shot, "png", file.toFile());
    }

    @Test
    void theMatchesKeptOnDiskAreNotMatchedAgainAfterAStart() throws IOException {
        Map<String, FrameCut> cuts = home();
        ScreenGraph graph = ScreenGraph.of(Map.of("HOME", screen()));
        Path store = resources.resolve("kept/audit.bin");
        Audit audit = MapAudit.of(resources, 0.9, cuts, "HOME", screen()).orElseThrow();
        List<String> said = MapAudit.clashes(resources, 0.9, cuts, graph, null);
        MapAudit.keep(resources, store);

        // Studio started again: nothing in memory, the file read back.
        MapAudit.forget();
        MapAudit.remember(resources, store);
        long before = MapAudit.SEARCHED.sum();
        assertEquals(audit, MapAudit.of(resources, 0.9, cuts, "HOME", screen()).orElseThrow());
        assertEquals(said, MapAudit.clashes(resources, 0.9, cuts, graph, null));
        assertEquals(0, MapAudit.SEARCHED.sum() - before);
    }

    @Test
    void aBrokenKeptFileIsPassedOver() throws IOException {
        Map<String, FrameCut> cuts = home();
        Path store = resources.resolve("kept/audit.bin");
        Files.createDirectories(store.getParent());
        Files.write(store, new byte[]{0, 0, 0, 18, 'b', 'o', 't'});
        MapAudit.forget();
        MapAudit.remember(resources, store);
        long before = MapAudit.SEARCHED.sum();
        assertEquals(Where.AT_PLACE, MapAudit.of(resources, 0.9, cuts, "HOME", screen()).orElseThrow()
                .of("home").orElseThrow().where());
        assertTrue(MapAudit.SEARCHED.sum() - before > 0, "matched again");
    }

    @Test
    void aFileAnotherBuildMatchedIsPassedOver() throws IOException {
        Path store = resources.resolve("kept/audit.bin");
        AuditFile.write(store, "sdk@1", Map.of(), Map.of("k", new MapAudit.Fit("home", Where.AT_PLACE,
                new Rect(1, 2, 3, 4))));
        assertEquals(1, AuditFile.read(store, "sdk@1").orElseThrow().fitted().size());
        assertTrue(AuditFile.read(store, "sdk@2").isEmpty());
    }

    /** In a list, anywhere in it is its place, and one scrolled out of the shot is only a note. */
    @Test
    void anInputInItsListIsAtItsPlaceAnywhereInItAndScrolledOutIsANote() throws IOException {
        Map<String, FrameCut> cuts = home();
        // The list runs along its members' places, grown by the largest: 400..600 by 200..290, grown by 40.
        ImageTemplate moved = picture("moved").at(new Rect(400, 200, SIZE, SIZE));
        ImageTemplate out = picture("gone").at(new Rect(560, 250, SIZE, SIZE));
        Rect column = new Rect(360, 160, 280, 170);
        MapScreen listed = MapFixtures.screen(marks("home"), Setup.named("Home").shot(SHOT), Button.of(moved),
                Button.of(out), Strip.of(Scroll.wheel(-3), List.of(moved, out)));
        Audit audit = MapAudit.of(resources, 0.9, cuts, "HOME", listed).orElseThrow();
        assertEquals(Where.AT_PLACE, audit.of("moved").orElseThrow().where(), "another slot of its list");
        Spot gone = audit.of("gone").orElseThrow();
        assertEquals(Where.MISSING, gone.where());
        assertFalse(gone.sure(), "scrolled out of the shot's list is a note, not a fault");
        assertEquals(column, gone.area());
        // Out of a list that does not hold it, it sits elsewhere again.
        ImageTemplate atHome = picture("moved").at(new Rect(20, 20, SIZE, SIZE));
        MapScreen narrow = MapFixtures.screen(marks("home"), Setup.named("Home").shot(SHOT), Button.of(atHome),
                Strip.of(Scroll.wheel(-3), List.of(atHome)));
        assertEquals(Where.ELSEWHERE,
                MapAudit.of(resources, 0.9, cuts, "HOME", narrow).orElseThrow().of("moved").orElseThrow().where());
    }

    @Test
    void aShotWithoutItsMarkerSaysSo() throws IOException {
        Map<String, FrameCut> cuts = home();
        // A splash in place of the screen: nothing it names is on it.
        ImageIO.write(noise(WIDTH, HEIGHT, 2), "png", resources.resolve(SHOT).toFile());
        Audit audit = MapAudit.of(resources, 0.9, cuts, "HOME", screen()).orElseThrow();
        assertFalse(audit.showsMarker());
    }

    /** An app's screen told by pictures alone is said; one told by an element too, or by an element only, is not. */
    @Test
    void queryFinderIsAudited() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\")");
        screens.put("HOME.home", "Button.of(Pictures.HOME)");
        screens.put("BATTERY", "Setup.named(\"Battery\")");
        screens.put("BATTERY.title", "Mark.of(Element.byId(\"battery_title\"))");
        screens.put("BATTERY.level", "Readout.element(Element.byId(\"level\"))");
        screens.put("BATTERY.on", "Button.of(Element.byId(\"on\"))");
        screens.put("BATTERY.ok", "Button.of(Pictures.OK)");
        MapShape map = MapSeeds.shape(screens, Map.of());

        assertEquals(List.of("Battery is mapped by the UI tree (on (button), level (readout), title (mark)): replace "
                + "each with a picture, words or a spot."), MapAudit.treeFinders(map, null), "inputs first");
        assertEquals(List.of(), MapAudit.treeFinders(map, "HOME"), "only the screen asked");
    }

    @Test
    void anAppsScreenMarkedByPicturesOnlyIsSaid() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("WIFI", "Setup.named(\"Wi-Fi\")");
        screens.put("WIFI.title", "Mark.of(Pictures.WIFI_TITLE)");
        screens.put("BLUETOOTH", "Setup.named(\"Bluetooth\")");
        screens.put("BLUETOOTH.title", "Mark.of(Pictures.BT_TITLE)");
        screens.put("BLUETOOTH.btHeader", "Mark.of(Element.byId(\"bt_header\"))");
        screens.put("DISPLAY", "Setup.named(\"Display\")");
        screens.put("DISPLAY.display", "Mark.of(Element.byId(\"display\"))");
        MapRules rules = MapRules.of(MapSeeds.shape(screens, Map.of()), false);

        assertEquals(List.of("Wi-Fi is marked by pictures only: a density change loses it; mark it by an element."),
                MapAudit.picturesOnly(rules, null));
        assertEquals(List.of(), MapAudit.picturesOnly(rules, "DISPLAY"), "only the screen asked");
    }

    @Test
    void aScreenWithNoShotHasNoAudit() {
        assertTrue(MapAudit.of(resources, 0.9, Map.of(), "HOME", screen()).isEmpty());
    }

    private static ImageTemplate picture(String id) {
        return new ImageTemplate("images/" + id + ".png");
    }

    /** A screen's markers: the pictures {@code ids}. */
    private static List<ImageTemplate> marks(String... ids) {
        return Arrays.stream(ids).map(MapAuditTest::picture).toList();
    }

    private static BufferedImage noise(int width, int height, long seed) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_3BYTE_BGR);
        Random rnd = new Random(seed);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) image.setRGB(x, y, rnd.nextInt(0xFFFFFF));
        }
        return image;
    }

    // ---- the plan's audit (2026-11-08): goals and plans as Studio reads them, by reference ----------------------

    /** One screen, HOME, holding {@code actions} by field, each on an input of the same name. */
    private static ScreenGraph home(Map<String, Do> actions) {
        Map<String, Input> inputs = new LinkedHashMap<>();
        actions.keySet().forEach(field -> inputs.put(field, MapFixtures.click(field)));
        return ScreenGraph.of(Map.of("HOME", new MapScreen(Setup.named("HOME").start(), inputs, Map.of(), Map.of(),
                actions)));
    }

    private static Do press(String field) {
        return Do.press(MapFixtures.ref("HOME", field));
    }

    /** {@code () -> Screens.HOME.<field>}, as the grammar reads an {@code .over}: the field's reference. */
    @SuppressWarnings("unchecked")
    private static Supplier<Do> over(String field) {
        Supplier<?> named = () -> MapFixtures.ref("HOME", field);
        return (Supplier<Do>) named;
    }

    private static Map<String, Goal> goals(String... names) {
        Map<String, Goal> goals = new LinkedHashMap<>();
        // Each its own check: one lambda with nothing captured is one value, and goals are told apart by their check.
        for (String name : names) goals.put(name, Goal.of(() -> name.isEmpty()));
        return goals;
    }

    private static Plan plan(String... goals) {
        return Plan.of(Plan.tier(Arrays.stream(goals).map(BotConstants::goal).toArray(Goal[]::new)));
    }

    @Test
    void goalNothingServes() {
        Map<String, Do> actions = new LinkedHashMap<>();
        actions.put("chest", press("chest").serves(BotConstants.goal("GOLD")));
        actions.put("gems", Do.press(MapFixtures.click("gems").never("spends gems")));

        List<String> warnings = MapAudit.planWarnings(Map.of("MAIN", plan("GOLD", "GEMS")),
                goals("GOLD", "GEMS", "LONELY"), home(actions));

        assertTrue(warnings.contains("Goals.GEMS: no action serves it, so a run cannot meet it: give the action "
                + "that does it .serves(Goals.GEMS)."), warnings.toString());
        assertTrue(warnings.stream().noneMatch(w -> w.startsWith("Goals.GOLD")), "GOLD is served and planned");
        assertTrue(warnings.contains("Goals.LONELY: no plan names it and no action needs it, so no run looks at it."),
                warnings.toString());
        assertTrue(warnings.stream().noneMatch(w -> w.startsWith("Goals.GEMS: no plan")), warnings.toString());
        // A plan presses what is never for exploring (2026-12-09): no warning.
        assertTrue(warnings.stream().noneMatch(w -> w.startsWith("HOME.gems")), warnings.toString());
    }

    @Test
    void overCycle() {
        Map<String, Do> actions = new LinkedHashMap<>();
        actions.put("selling", press("selling").serves(BotConstants.goal("GOLD")).over(over("opening")));
        actions.put("opening", press("opening").serves(BotConstants.goal("GOLD")).over(over("selling")));

        List<String> warnings = MapAudit.planWarnings(Map.of("MAIN", plan("GOLD")), goals("GOLD"), home(actions));

        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().startsWith("These actions each say to be tried before the next, in a circle: "),
                warnings.getFirst());
    }

    /** A row's shot wider than its list's content is matched by its middle: Settings' rows were 1080 px, its list 1038. */
    @Test
    void aShotWiderThanTheContentIsCutToIt(@TempDir Path dir) throws IOException {
        Path row = dir.resolve("row.png");
        ImageIO.write(new BufferedImage(1080, 231, BufferedImage.TYPE_INT_RGB), "png", row.toFile());
        BufferedImage content = new BufferedImage(1038, 4884, BufferedImage.TYPE_INT_RGB);

        BufferedImage cut = ImageIO.read(MapAudit.within(row, content).toFile());
        assertEquals(1038, cut.getWidth());
        assertEquals(231, cut.getHeight());
        assertEquals(row, MapAudit.within(row, new BufferedImage(1200, 900, BufferedImage.TYPE_INT_RGB)),
                "a shot that fits is matched as saved");
    }

    @Test
    void subGoalTooDeep() {
        Map<String, Do> actions = new LinkedHashMap<>();
        for (int i = 0; i < 5; i++) {
            actions.put("a" + i, press("a" + i).serves(BotConstants.goal("G" + i)).needs(BotConstants.goal("G" + (i + 1))));
        }
        actions.put("a5", press("a5").serves(BotConstants.goal("G5")));
        Map<String, Goal> goals = goals("G0", "G1", "G2", "G3", "G4", "G5");

        List<String> warnings = MapAudit.planWarnings(Map.of("MAIN", plan("G0")), goals, home(actions));

        assertEquals(List.of("Goals.G0 → Goals.G1 → Goals.G2 → Goals.G3 → Goals.G4 → Goals.G5: sub-goals nest deeper "
                + "than 4, so a run stops there."), warnings);
        assertEquals(List.of("Goals.G0: no plan names it and no action needs it, so no run looks at it."),
                MapAudit.planWarnings(Map.of("MAIN", plan("G1")), goals, home(actions)),
                "from G1 the chain is 4 deep, as deep as a run follows");
    }

    /** {@code GroupFixtures.Doubled} as the bot's Java. */
    private static MapShape doubled() {
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\").has(List.of(Groups.NAV_BAR))");
        screens.put("HOME.goHome", "Button.of(Pictures.NAV_HOME)");
        screens.put("SHOP", "Setup.named(\"Shop\").has(List.of(Groups.NAV_BAR))");
        screens.put("SHOP.lit", "Mark.of(Pictures.NAV_HOME_SELECTED)");
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("NAV_BAR", "GroupSetup.named(\"Nav bar\")");
        groups.put("NAV_BAR.home", "Button.of(Pictures.NAV_HOME)"
                + ".looks(List.of(Look.of(Pictures.NAV_HOME_SELECTED, State.SELECTED)))");
        groups.put("NAV_BAR.close", "Button.of(Pictures.FRAME_CLOSE)");
        groups.put("FRAME", "GroupSetup.named(\"Frame\")");
        groups.put("FRAME.close", "Button.of(Pictures.FRAME_CLOSE)");
        return MapSeeds.shape(screens, groups);
    }

    /** A screen's own field of a picture its group already holds: one of the two goes (spec 2026-12-07). */
    @Test
    void aScreenFieldOfItsGroupsPictureIsNamed() {
        MapShape map = doubled();

        assertTrue(MapAudit.groupClashes(map).contains(
                "Home: goHome is NAV_BAR.home's picture nav_home; one of the two goes."),
                MapAudit.groupClashes(map).toString());
        assertTrue(MapAudit.groupClashes(map).contains(
                "Shop: lit is NAV_BAR.home's picture nav_home_selected; one of the two goes."),
                "a look of a group's button too: " + MapAudit.groupClashes(map));
        assertEquals(List.of("Home: goHome is NAV_BAR.home's picture nav_home; one of the two goes."),
                MapAudit.groupClashes(map, "HOME").stream().filter(line -> line.startsWith("Home")).toList(),
                "one screen's report names its own");
        Map<String, String> screens = new LinkedHashMap<>();
        screens.put("HOME", "Setup.named(\"Home\").has(List.of(Groups.NAV_BAR))");
        screens.put("HOME.world", "Button.of(Pictures.WORLD)");
        Map<String, String> groups = new LinkedHashMap<>();
        groups.put("NAV_BAR", "GroupSetup.named(\"Nav bar\")");
        groups.put("NAV_BAR.home", "Button.of(Pictures.NAV_HOME)"
                + ".looks(List.of(Look.of(Pictures.NAV_HOME_SELECTED, State.SELECTED))).marking()");
        groups.put("NAV_BAR.shop", "Button.of(Pictures.NAV_SHOP).marking()");
        assertEquals(List.of(), MapAudit.groupClashes(MapSeeds.shape(screens, groups)));
    }

    @Test
    void onePictureInTwoGroupsIsNamed() {
        MapShape graph = doubled();

        assertTrue(MapAudit.groupClashes(graph).contains(
                "NAV_BAR.close and FRAME.close are one picture, frame_close; one of the two goes."),
                MapAudit.groupClashes(graph).toString());
        assertTrue(MapAudit.groupClashes(graph, "HOME").contains(
                "NAV_BAR.close and FRAME.close are one picture, frame_close; one of the two goes."),
                "named in the report of a screen with either group");
    }

    @Test
    void aSelectionIsItsTabsLookAndItsGroupsOtherTabs() {
        ScreenGraph graph = ScreenMaps.read(GroupFixtures.Bar.class);

        Markers.Selection selection = Markers.Selection.of(graph.screen("HOME").orElseThrow());
        assertEquals(List.of("nav_home_selected"), selection.shown().stream().map(ImageTemplate::id).toList());
        assertEquals(List.of("nav_character_selected"), selection.absent().stream().map(ImageTemplate::id).toList());
    }
}
