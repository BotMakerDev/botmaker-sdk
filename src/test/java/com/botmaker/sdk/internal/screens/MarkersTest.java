// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.marks;
import static com.botmaker.sdk.internal.screens.MapFixtures.picture;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What tells a screen: its pictures first, its words read only for a screen the pictures leave in. */
class MarkersTest {

    /** 100,20 (300x40) beside menu_frame, which the game finds at 0,0 (10x10). */
    private static final Area TITLE = MapFixtures.area("menu_frame", 10, 2, 30, 4);
    private static final Caption SETTINGS = Caption.of(Words.of("Settings"), TITLE);
    private static final Caption PROFILE = Caption.of(Words.of("Profile"), TITLE);

    /** A game showing {@code shown} pictures and, in every zone, the line {@code title}; each read counted. */
    private static class Game implements Reach {
        final Set<String> shown;
        final String title;
        final List<String> reads = new ArrayList<>();

        Game(Set<String> shown, String title) {
            this.shown = shown;
            this.title = title;
        }

        @Override
        public Optional<BufferedImage> look() {
            return Optional.of(new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB));
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage frame) {
            return shown.contains(picture.id()) ? Optional.of(new Rect(0, 0, 10, 10)) : Optional.empty();
        }

        @Override
        public List<TextResult> read(BufferedImage image) {
            reads.add(image.getWidth() + "x" + image.getHeight());
            return List.of(new TextResult(title, new Rect(4, 4, 80, 20), 90f, TextResult.Level.LINE));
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

    /** A screen its pictures rule out is never read: OCR costs many times a picture's look. */
    @Test
    void picturesThatDecideCallNoOcr() {
        Game game = new Game(Set.of("home_title"), "Settings");
        Markers settings = new Markers(marks("menu_frame"), List.of(), List.of(SETTINGS));
        Markers home = new Markers(marks("home_title"), List.of());
        assertEquals(List.of(false, true), Markers.onEach(game, List.of(settings, home), game.look().orElseThrow()));
        assertEquals(List.of(), game.reads, "the menu's frame is not there, so its title is never read");
    }

    /**
     * Two screens of one frame are told apart by the title each reads, read once for both and only in its zone; a
     * screen of words alone is told by them.
     */
    @Test
    void aTextMarkerTellsTwoScreensOfOnePicture() {
        Game game = new Game(Set.of("menu_frame"), " SETTINGS: ");
        Markers settings = new Markers(marks("menu_frame"), List.of(), List.of(SETTINGS));
        Markers profile = new Markers(marks("menu_frame"), List.of(), List.of(PROFILE));
        BufferedImage frame = game.look().orElseThrow();
        assertEquals(List.of(true, false), Markers.onEach(game, List.of(settings, profile), frame));
        assertEquals(List.of("300x40", "300x40"), game.reads, "each caption read once, in its zone");
        game.reads.clear();
        assertEquals(List.of(true, true), Markers.onEach(game,
                List.of(new Markers(List.of(), List.of(), List.of(SETTINGS)), settings), frame));
        assertEquals(List.of("300x40"), game.reads, "words two screens name are read once");
    }

    /** A marking button that comes and goes tells nothing while it is away, so it is never required. */
    @Test
    void aMarkingInputThatComesAndGoesIsNotRequired() {
        MapScreen home = screen(marks("home_title"), Setup.named("Home"), click("hero").marking(),
                click("claim").marking().occasional(), click("guild").marking().when(() -> true),
                click("offer").absent().occasional());
        Markers markers = Markers.of(home);

        Game game = new Game(Set.of("home_title", "hero"), "");
        assertTrue(markers.on(game, game.look().orElseThrow()), "told with its Claim and Guild away");
        assertFalse(markers.on(new Game(Set.of("home_title", "hero", "offer"), ""), game.look().orElseThrow()),
                "an absent marker that comes and goes still rules its screen out while it shows");
    }

    /**
     * A standalone look's markers tell its screen too: the same page drawn otherwise on another device, its title moved
     * (2026-12-05). The screen's absent markers still rule it out, and its own set still tells it. A decoration look,
     * not standalone, tells nothing alone: it may show on other screens too.
     */
    @Test
    void aStandaloneLookTellsItsScreen() {
        MapScreen signIn = screen(marks("sign_in_title"), Setup.named("Sign in").variants(List.of(
                        ScreenVariant.named("Left title").markers(marks("sign_in_title_left")).standalone(),
                        ScreenVariant.named("Halloween").markers(marks("pumpkin")))),
                click("not_found").absent());
        Markers markers = Markers.of(signIn);
        BufferedImage frame = new Game(Set.of(), "").look().orElseThrow();

        assertTrue(markers.on(new Game(Set.of("sign_in_title"), ""), frame), "its own set");
        assertTrue(markers.on(new Game(Set.of("sign_in_title_left"), ""), frame), "its look's");
        assertFalse(markers.on(new Game(Set.of("sign_in_title_left", "not_found"), ""), frame),
                "the screen's absent marker rules the look out too");
        assertFalse(markers.on(new Game(Set.of("other"), ""), frame));
        assertEquals(List.of(true, false), Markers.onEach(new Game(Set.of("sign_in_title_left"), ""),
                List.of(markers, new Markers(marks("home_title"), List.of())), frame), "one set beside another");
        assertTrue(markers.pictures().stream().anyMatch(p -> p.id().equals("sign_in_title_left")));
        assertFalse(markers.on(new Game(Set.of("pumpkin"), ""), frame), "a decoration tells nothing alone");
        assertEquals("sign_in_title or sign_in_title_left, not not_found", markers.said());

        Markers lookOnly = Markers.of(screen(Setup.named("Sign in").variants(List.of(
                ScreenVariant.named("Left title").markers(marks("sign_in_title_left")).standalone()))));
        assertEquals(Set.of("sign_in_title_left"), lookOnly.keys(), "named by its look, never by nothing");
        assertFalse(lookOnly.withPictures(List.of(), List.of(picture("gone"))).on(new Game(Set.of("sign_in_title_left",
                "gone"), ""), frame), "an absent marker added reaches the look");
    }

    /** A field only a look shows, reshaped or removed, leaves the look naming the new one or none (2026-12-05). */
    @Test
    void aLooksOwnFieldFollowsItsReshapeAndRemoval() {
        Button field = click("email_field_left");
        MapScreen signIn = screen(marks("sign_in_title"), Setup.named("Sign in").variants(List.of(
                ScreenVariant.named("Left title").markers(marks("sign_in_title_left")).inputs(List.of(field)))))
                .withInput("emailFieldLeft", field);
        Button reshaped = field.repeated();

        MapScreen now = signIn.withInput("emailFieldLeft", reshaped);
        assertEquals(List.of(reshaped), now.variants().getFirst().inputs());
        assertEquals(List.of(), now.withoutInput("emailFieldLeft").variants().getFirst().inputs());

        // An editor's read names the field by reference: reshaped, the reference still names it; removed, it goes.
        Button named = ref("SIGN_IN", "emailFieldLeft");
        MapScreen read = screen(marks("sign_in_title"), Setup.named("Sign in").variants(List.of(
                ScreenVariant.named("Left title").markers(marks("sign_in_title_left")).inputs(List.of(named)))))
                .withInput("emailFieldLeft", field);
        assertEquals(List.of(named), read.withInput("emailFieldLeft", reshaped).variants().getFirst().inputs());
        assertEquals(List.of(), read.withoutInput("emailFieldLeft").variants().getFirst().inputs());
    }

    /** A read of words that failed is unknown: a marker by words is not told, and an absent one does not pass. */
    @Test
    void wordsAFailedReadMissedDecideNothing() {
        Game game = new Game(Set.of("menu_frame"), "Settings") {
            @Override
            public List<TextResult> read(BufferedImage image) {
                throw new Reach.TextUnread(new IllegalStateException("tesseract failed"));
            }
        };
        BufferedImage frame = game.look().orElseThrow();
        Markers settings = new Markers(marks("menu_frame"), List.of(), List.of(SETTINGS));
        Markers notProfile = Markers.of(screen(marks("menu_frame"), Setup.named("Settings"))
                .withMark("not_profile", Mark.of(PROFILE).absent()));

        assertEquals(Answer.UNKNOWN, game.shows(SETTINGS, frame));
        assertEquals(Optional.empty(), game.textOrNone(SETTINGS, frame), "a press finds nothing to act on");
        assertEquals(List.of(false, false), Markers.onEach(game, List.of(settings, notProfile), frame));
        assertEquals(List.of(true), Markers.onEach(new Game(Set.of("menu_frame"), "Settings"), List.of(notProfile),
                frame), "the same absent words, read, rule nothing out");
    }

    /** A tab needs no marker: its button picked tells it, through the reference its way in names it by. */
    @Test
    void aTabIsToldByItsSelectedButton() {
        Button gearTab = click("gear_tab").looks(List.of(Look.of(picture("gear_tab_on"), State.SELECTED)));
        Button skillsTab = click("skills_tab").looks(List.of(Look.of(picture("skills_tab_on"), State.SELECTED),
                Look.of(picture("skills_tab_new"), MapFixtures.BADGE)));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HERO", screen(marks("hero_title"), Setup.named("Hero"), gearTab, skillsTab,
                click("info")));
        screens.put("GEAR", screen(Setup.named("Gear").from(ref("HERO", "gear_tab")).tab()));
        screens.put("SKILLS", screen(Setup.named("Skills").from(ref("HERO", "skills_tab")).tab()));
        screens.put("INFO", screen(Setup.named("Info").from(ref("HERO", "info")).tab()));
        ScreenGraph graph = ScreenGraph.of(screens);

        assertEquals("gear_tab_on", graph.markers("GEAR").ids());
        assertEquals("skills_tab_on", graph.markers("SKILLS").ids(), "only its Selected look");
        assertFalse(graph.markers("INFO").any(), "a button with no Selected look tells nothing");
        assertEquals("gear_tab_on", Markers.of(MapScreen.of(Setup.named("Gear").from(gearTab).tab())).ids(),
                "a run's own button, no reference");

        Game game = new Game(Set.of("hero_title", "gear_tab_on", "skills_tab"), "");
        BufferedImage frame = game.look().orElseThrow();
        assertEquals(List.of(true, false), Markers.onEach(game,
                List.of(graph.markers("GEAR"), graph.markers("SKILLS")), frame));
        assertEquals(Optional.of("HERO"), graph.tabParent("GEAR"));
        assertTrue(graph.tabOf("GEAR", "HERO"));
    }

    /**
     * A picture a screen never shows, dimmed under the run's confidence by a shade over the whole screen, still may
     * show: the house view is not told while Home's nav is there, dimmed (2026-12-07).
     */
    @Test
    void aDimmedAbsentPictureStillTellsTheScreenIsNotShown() {
        Game game = new Game(Set.of("house"), "") {
            @Override
            public List<Boolean> mayShowEach(List<ImageTemplate> pictures, BufferedImage frame) {
                return pictures.stream().map(p -> p.id().equals("nav") || shown.contains(p.id())).toList();
            }
        };
        Markers houseView = new Markers(marks("house"), marks("nav"));
        Markers bare = new Markers(marks("house"), marks("chat"));

        assertEquals(List.of(false, true), Markers.onEach(game, List.of(houseView, bare), game.look().orElseThrow()));
    }

    /**
     * An absent picture is searched only for a screen whose markers showed: the frame-wide search for every screen's
     * absent pictures was a fifth of a sign-in run (2026-12-15). The verdicts stay the same.
     */
    @Test
    void absentPicturesAreSearchedOnlyForAScreenWhoseMarkersShowed() {
        List<String> searched = new ArrayList<>();
        Game game = new Game(Set.of("house"), "") {
            @Override
            public List<Boolean> mayShowEach(List<ImageTemplate> pictures, BufferedImage frame) {
                pictures.forEach(p -> searched.add(p.id()));
                return pictures.stream().map(p -> shown.contains(p.id())).toList();
            }
        };
        Markers house = new Markers(marks("house"), marks("chat"));
        Markers shop = new Markers(marks("shop_title"), marks("offer"));

        assertEquals(List.of(true, false), Markers.onEach(game, List.of(house, shop), game.look().orElseThrow()));
        assertEquals(List.of("chat"), searched, "the shop's title missed: its absent offer is never searched");
    }

    /** A nav bar many screens show tells none of them: its pictures are no screen's markers (spec 2026-12-07). */
    @Test
    void aGroupsPicturesNeverMarkAScreen() {
        ScreenGraph graph = ScreenMaps.read(GroupFixtures.Bar.class);

        Set<String> bar = Set.of("nav_home", "nav_character", "nav_shop");
        assertTrue(graph.markers("HOME").pictures().stream().map(ImageTemplate::id).noneMatch(bar::contains),
                graph.markers("HOME").said());
        assertEquals("world_title", graph.markers("WORLD").said(), "World selects no tab: its own title only");
    }

    /** The selected tab's selected look tells its screen; the other tabs' selected looks are away there. */
    @Test
    void theSelectedTabMarksItsScreenAndTheOthersAreAbsent() {
        ScreenGraph graph = ScreenMaps.read(GroupFixtures.Bar.class);

        assertEquals("nav_home_selected, not nav_character_selected", graph.markers("HOME").said());
        assertEquals("nav_character_selected, not nav_home_selected", graph.markers("CHARACTER").said());
        assertEquals("nav_character_selected, not nav_home_selected",
                Markers.of(graph.screen("CHARACTER").orElseThrow()).said(), "the same read without the graph");
    }
}
