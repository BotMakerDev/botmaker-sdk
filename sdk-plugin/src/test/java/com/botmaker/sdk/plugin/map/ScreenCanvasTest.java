// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.screens.PageUnknown;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Link;
import com.botmaker.sdk.plugin.map.ScreenCards.State;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The poll's check of the files drawn answers for the cards and looks as they were when it was asked. */
class ScreenCanvasTest extends ApplicationTest {

    static {
        // Read when the toolkit starts, so before ApplicationTest starts it: no display needed.
        System.setProperty("testfx.robot", "glass");
        System.setProperty("testfx.headless", "true");
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.text", "t2k");
        System.setProperty("java.awt.headless", "true");
    }

    @TempDir
    Path resources;
    private ScreenCanvas canvas;

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new StackPane(), 200, 100));
        stage.show();
    }

    /** The window is every test class's: the size {@link #window} gave it does not stay. */
    @AfterEach
    void windowFitsItsSceneAgain() {
        interact(() -> ((Stage) listTargetWindows().getFirst()).sizeToScene());
    }

    private void shot(String name, long at) throws IOException {
        Path file = resources.resolve(name);
        ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        Files.setLastModifiedTime(file, FileTime.fromMillis(at));
    }

    private static Card home(Map<String, String> shots) {
        return new Card("HOME", "Home", null, State.OWES, "", "", false, true, null, ScreenGraph.Presence.ALWAYS, 0, 0,
                "", null, shots);
    }

    private void drawn() throws IOException {
        shot("plain.png", 1_000_000);
        shot("snow.png", 2_000_000);
        interact(() -> {
            canvas = new ScreenCanvas(resources, id -> 1);
            canvas.show(List.of(home(Map.of("", "plain.png", "Snow", "snow.png"))), List.of(), "HOME");
        });
    }

    @Test
    void aCheckAnswersForTheLookPickedWhenItWasAsked() throws IOException {
        drawn();
        BooleanSupplier check = canvas.filesCheck();
        LongSupplier shot = canvas.shotCheck("HOME");
        interact(() -> canvas.look("HOME", "Snow"));
        assertFalse(check.getAsBoolean(), "the plain shot is as it was drawn");
        assertEquals(1_000_000, shot.getAsLong());
        assertEquals(2_000_000, canvas.shotTime("HOME"), "asked again, it is the look's");
    }

    @Test
    void aCheckAnswersForTheCardsShownWhenItWasAsked() throws IOException {
        drawn();
        BooleanSupplier check = canvas.filesCheck();
        interact(() -> canvas.show(List.of(), List.of(), null));
        assertFalse(check.getAsBoolean());
    }

    @Test
    void aShotTakenAgainIsSeen() throws IOException {
        drawn();
        BooleanSupplier check = canvas.filesCheck();
        shot("plain.png", 3_000_000);
        assertTrue(check.getAsBoolean());
    }

    private static Card card(String constant) {
        return new Card(constant, constant.charAt(0) + constant.substring(1).toLowerCase(), null, State.OWES, "", "",
                false, constant.equals("HOME"), null, ScreenGraph.Presence.ALWAYS, 0, 0, "", null, Map.of());
    }

    private static Link link(String from, String to, String field) {
        return new Link(from, to, field, null, false, false, "", "");
    }

    /** HOME opens BAG and MAIL; SHOP, OFFER, SALE and DEAL open each other: a box each. */
    private static List<Link> twoBoxes() {
        List<Link> links = new ArrayList<>(List.of(link("HOME", "BAG", "bag"), link("BAG", "HOME", "home"),
                link("HOME", "MAIL", "mail"), link("MAIL", "HOME", "home"), link("MAIL", "BAG", "bag"),
                link("HOME", "SHOP", "shop"), link("HOME", "OFFER", "offer")));
        List<String> shops = List.of("SHOP", "OFFER", "SALE", "DEAL");
        for (String from : shops) for (String to : shops) if (!from.equals(to)) links.add(link(from, to, to));
        return links;
    }

    private void shown(List<Link> links, String... screens) {
        interact(() -> {
            if (canvas == null) {
                canvas = new ScreenCanvas(null, id -> 1);
                window(1200, 760);
            }
            List<Card> cards = new ArrayList<>();
            for (String screen : screens) cards.add(card(screen));
            canvas.show(cards, links, "HOME");
            canvas.graph().applyCss();
            canvas.graph().layout();
        });
    }

    private void window(double width, double height) {
        Stage stage = (Stage) listTargetWindows().getFirst();
        stage.setScene(new Scene(canvas.graph(), width, height));
        stage.setWidth(width);
        stage.setHeight(height);
        canvas.graph().applyCss();
        canvas.graph().layout();
    }

    private List<String> texts(String style) {
        return canvas.graph().lookupAll(style).stream().map(node -> ((Labeled) node).getText()).sorted().toList();
    }

    private static final String[] SEVEN = {"HOME", "BAG", "MAIL", "SHOP", "OFFER", "SALE", "DEAL"};

    @Test
    void theBoxesAreNamedAndOneArrowSaysHowManyScreensItOpens() {
        shown(twoBoxes(), SEVEN);
        assertEquals(List.of("Home · 3", "Shop · 4"), texts(".graph-frame-title"));
        assertEquals(List.of("2"), texts(".screen-map-count"));
        assertEquals(twoBoxes().size() - 6, canvas.linksNotDrawn(), "one way into each screen but the first is drawn");
    }

    @Test
    void fiveButtonsToOneScreenAreOneLineWithNoNumber() {
        List<Link> links = new ArrayList<>();
        for (int i = 0; i < 5; i++) links.add(link("HOME", "SHOP", "shop" + i));
        shown(links, "HOME", "SHOP");
        assertEquals(List.of(), texts(".graph-frame-title"), "one group has no box");
        assertEquals(List.of(), texts(".screen-map-count"));
        assertEquals(4, canvas.linksNotDrawn());
    }

    @Test
    void aRunsNewScreenJoinsItsOpenersBoxAndNoOtherMovesToAnother() {
        shown(twoBoxes(), SEVEN);
        List<Link> links = new ArrayList<>(twoBoxes());
        links.add(link("SALE", "CART", "cart"));
        // MAIL opens every shop now: worked out afresh the boxes would differ, while a run goes they do not.
        for (String shop : List.of("SHOP", "OFFER", "SALE", "DEAL")) links.add(link("MAIL", shop, shop));
        shown(links, "HOME", "BAG", "MAIL", "SHOP", "OFFER", "SALE", "DEAL", "CART", "NEWS");
        assertTrue(texts(".graph-frame-title").containsAll(List.of("Home · 3", "Shop · 5")),
                texts(".graph-frame-title").toString());
    }

    @Test
    void tidyWorksTheBoxesOutAgain() {
        shown(twoBoxes(), SEVEN);
        List<Link> links = new ArrayList<>(twoBoxes());
        links.removeIf(l -> l.from().equals("BAG") || l.to().equals("BAG"));
        for (String shop : List.of("SHOP", "OFFER", "SALE", "DEAL")) {
            links.add(link("BAG", shop, shop));
            links.add(link(shop, "BAG", "bag"));
        }
        shown(links, SEVEN);
        assertEquals(List.of("Home · 3", "Shop · 4"), texts(".graph-frame-title"), "kept while the map grows");
        interact(() -> {
            canvas.regroup();
            canvas.graph().applyCss();
            canvas.graph().layout();
        });
        assertEquals(2, texts(".graph-frame-title").size());
        assertTrue(texts(".graph-frame-title").contains("Home · 2"), texts(".graph-frame-title").toString());
    }

    @Test
    void aCardMovedByHandStaysThereWhileTheMapGrows() {
        shown(twoBoxes(), SEVEN);
        for (String[] screens : List.of(SEVEN, new String[]{"HOME", "BAG", "MAIL", "SHOP", "OFFER", "SALE", "DEAL",
                "CART"})) {
            interact(() -> {
                List<Card> cards = new ArrayList<>();
                for (String screen : screens) cards.add(card(screen));
                cards.set(0, cards.get(0).withAt(new Point(100, 100)));
                cards.set(1, cards.get(1).withAt(new Point(700, 400)));
                canvas.show(cards, twoBoxes(), "HOME");
                canvas.graph().applyCss();
                canvas.graph().layout();
            });
            Point2D home = placed("Home");
            Point2D bag = placed("Bag");
            double zoom = canvas.graph().zoomProperty().get();
            assertEquals(600 * zoom, bag.getX() - home.getX(), 0.5);
            assertEquals(300 * zoom, bag.getY() - home.getY(), 0.5);
        }
    }

    private static RunStates run(Map<String, RunState> of, Set<String> added, RunStates.Taken taken, String from) {
        Stop stop = new Stop("7", StopKind.UNKNOWN_SCREEN, null, "", "", List.of(), List.of(), Map.of(), List.of(),
                "", 5);
        return new RunStates(of, added, Optional.empty(), Optional.ofNullable(taken),
                Optional.ofNullable(from).map(screen -> new RunStates.Unmapped(stop, screen, true)), true);
    }

    private void states(RunStates states) {
        interact(() -> {
            canvas.states(states);
            canvas.graph().applyCss();
            canvas.graph().layout();
        });
    }

    private List<String> visible(String style) {
        return canvas.graph().lookupAll(style).stream().filter(Node::isVisible).map(node -> ((Labeled) node).getText())
                .sorted().toList();
    }

    @Test
    void aRunsStatesAreSignsOnTheCardsAndNoRunLeavesNone() {
        shown(twoBoxes(), SEVEN);
        assertEquals(List.of(), visible(".screen-card-state"));
        RunStates states = run(Map.of("HOME", RunState.DONE, "BAG", RunState.NEEDS_YOU, "MAIL", RunState.IN_PROGRESS),
                Set.of("MAIL"), null, null);
        states(states);
        assertEquals(List.of("!", "…", "✓"), visible(".screen-card-state").stream().sorted().toList());
        assertEquals(List.of("new"), visible(".screen-card-added"));
        shown(twoBoxes().subList(0, 5), "HOME", "BAG", "MAIL");
        assertEquals(3, visible(".screen-card-state").size(), "drawn again, the cards keep them");
        states(RunStates.NONE);
        assertEquals(List.of(), visible(".screen-card-state"));
        assertEquals(List.of(), visible(".screen-card-added"));
    }

    @Test
    void aScreenTheMapLacksIsADashedCardOnlyWhileTheRunHasIt() {
        shown(twoBoxes(), SEVEN);
        int links = canvas.linksNotDrawn();
        states(run(Map.of(), Set.of(), null, "SALE"));
        assertEquals(1, canvas.graph().lookupAll(".screen-card-unmapped").size());
        assertTrue(texts(".graph-frame-title").contains("Shop · 5"), texts(".graph-frame-title").toString());
        shown(twoBoxes(), SEVEN);
        assertEquals(1, canvas.graph().lookupAll(".screen-card-unmapped").size(), "the map read again keeps it");
        states(run(Map.of(), Set.of(), null, "GONE"));
        assertEquals(1, canvas.graph().lookupAll(".screen-card-unmapped").size(), "from a screen the map lacks too");
        states(run(Map.of(), Set.of(), null, "BAG"));
        assertEquals(List.of("Home · 4", "Shop · 4"), texts(".graph-frame-title"), "the next one joins its own opener");
        states(RunStates.NONE);
        assertEquals(0, canvas.graph().lookupAll(".screen-card-unmapped").size());
        assertEquals(links, canvas.linksNotDrawn());
        assertEquals(List.of("Home · 3", "Shop · 4"), texts(".graph-frame-title"));
    }

    private static UnknownScreen unknown(String id, String from) {
        return new UnknownScreen(id, new PageUnknown(5, List.of()), from, null, 1, 5, "20261227-100000",
                "page-unknown-01.json");
    }

    @Test
    void aScreenARunMetIsADashedCardBesideItsOpener() {
        shown(twoBoxes(), SEVEN);
        int links = canvas.linksNotDrawn();
        interact(() -> canvas.unknown(List.of(unknown("?a", "SALE"), unknown("?b", null))));
        assertEquals(2, canvas.graph().lookupAll(".screen-card-unmapped").size());
        assertTrue(texts(".graph-frame-title").contains("Shop · 5"), texts(".graph-frame-title").toString());
        // The explore run's own card stands beside them, and leaves without them.
        states(run(Map.of(), Set.of(), null, "BAG"));
        assertEquals(3, canvas.graph().lookupAll(".screen-card-unmapped").size());
        states(RunStates.NONE);
        assertEquals(2, canvas.graph().lookupAll(".screen-card-unmapped").size());
        interact(() -> canvas.unknown(List.of()));
        assertEquals(0, canvas.graph().lookupAll(".screen-card-unmapped").size());
        assertEquals(links, canvas.linksNotDrawn());
        assertEquals(List.of("Home · 3", "Shop · 4"), texts(".graph-frame-title"));
    }

    /** The dashes are what tells the card from a screen of the map: its picture leaves them bare. */
    @Test
    void aQuestionMarkCardsPictureLeavesItsDashedEdgeBare() throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(72, 40, BufferedImage.TYPE_INT_RGB), "png", png);
        PageUnknown page = new PageUnknown(5, List.of(), "SALE", null, new PageUnknown.Shot(
                Base64.getEncoder().encodeToString(png.toByteArray()), 720, 400, List.of()));
        shown(twoBoxes(), SEVEN);
        interact(() -> canvas.unknown(List.of(new UnknownScreen("?a", page, "SALE", null, 1, 5, "20261227-100000",
                "page-unknown-01.json"))));
        Node card = canvas.graph().lookup(".screen-card-unmapped .screen-card");
        Bounds face = card.localToScene(card.getLayoutBounds());
        Node shot = card.lookup(".screen-card-shot");
        Bounds picture = shot.localToScene(shot.getClip().getBoundsInParent());
        assertTrue(picture.getMinX() > face.getMinX() + 2 && picture.getMaxX() < face.getMaxX() - 2
                && picture.getMinY() > face.getMinY() + 2 && picture.getMaxY() < face.getMaxY() - 2,
                picture + " in " + face);
    }

    private Point2D placed(String name) {
        return canvas.graph().lookupAll(".screen-card-name").stream().filter(node -> ((Labeled) node).getText()
                .equals(name)).findFirst().orElseThrow().getParent().localToScene(0, 0);
    }

    @Test
    void aFoldTakesItsScreensOutOfTheirBox() {
        shown(twoBoxes(), SEVEN);
        interact(() -> {
            canvas.fold("HOME");
            canvas.graph().applyCss();
            canvas.graph().layout();
        });
        assertEquals(List.of(), texts(".graph-frame-title"), "the first screen alone is left");
        interact(() -> canvas.fold("HOME"));
        assertEquals(List.of("Home · 3", "Shop · 4"), texts(".graph-frame-title"));
    }

    @Test
    void aMapTooBigToReadWholeIsShownAtTheSmallestReadableSize() {
        List<Link> links = new ArrayList<>();
        List<String> screens = new ArrayList<>(List.of("HOME"));
        for (int i = 0; i < 150; i++) {
            links.add(link(screens.get(i / 6), "S" + i, "b" + i));
            screens.add("S" + i);
        }
        shown(links, screens.toArray(String[]::new));
        interact(() -> canvas.fit());
        sleep(600);
        assertEquals(GroupLayout.LEAST_ZOOM, canvas.graph().zoomProperty().get(), 1e-6);
    }

    /** As the window opens: the map is read, shown and fitted before it has a size. */
    @Test
    void aFitAskedBeforeTheWindowHasASizeIsDoneOnceItHas() {
        List<Link> links = new ArrayList<>();
        List<Card> cards = new ArrayList<>(List.of(card("HOME")));
        for (int i = 0; i < 150; i++) {
            links.add(link(cards.get(i / 6).constant(), "S" + i, "b" + i));
            cards.add(card("S" + i));
        }
        interact(() -> {
            canvas = new ScreenCanvas(null, id -> 1);
            canvas.show(cards, links, "HOME");
            canvas.fit();
            window(900, 700);
        });
        sleep(600);
        assertEquals(GroupLayout.LEAST_ZOOM, canvas.graph().zoomProperty().get(), 1e-6);
    }

    @Test
    void aWordTooLongForACardIsCutNotBrokenOverTwoLines() {
        assertEquals("Shop offers", ScreenCanvas.shortened("Shop offers", 92));
        String cut = ScreenCanvas.shortened("Achievementsandmedals list", 92);
        assertTrue(cut.startsWith("Achieve") && cut.endsWith("… list"), cut);
    }

    @Test
    void aShotIsCutToItsCardsShape() {
        ScreenCanvas.Box wide = ScreenCanvas.crop(1920, 1080);
        assertEquals(1080, wide.height(), 1e-9, "a wide shot keeps its height");
        assertEquals(960, wide.x() + wide.width() / 2, 1e-9, "from its middle");
        ScreenCanvas.Box tall = ScreenCanvas.crop(1080, 1920);
        assertEquals(1080, tall.width(), 1e-9, "a tall one its width");
        assertTrue(tall.y() > 0 && tall.y() + tall.height() / 2 < 960, "from above its middle");
    }

    /** {@link NeighboursTest#map()}, drawn as 🗺 Screens does. */
    private ScreenGraph neighbourMap() {
        ScreenGraph map = NeighboursTest.map();
        interact(() -> {
            canvas = new ScreenCanvas(null, id -> 1);
            window(1200, 760);
            canvas.show(ScreenCards.cards(map, Map.of()), ScreenCards.links(map), "HOME");
            canvas.graph().applyCss();
            canvas.graph().layout();
        });
        return map;
    }

    /** The screens whose card is marked {@code mark}, by name. */
    private Set<String> marked(String mark) {
        return canvas.graph().lookupAll(".screen-card-view").stream()
                .filter(view -> view.getPseudoClassStates().contains(PseudoClass.getPseudoClass(mark)))
                .map(view -> ((Labeled) view.lookup(".screen-card-name")).getText()).collect(Collectors.toSet());
    }

    private List<String> steps() {
        return texts(".screen-card-step").stream().filter(text -> !text.isEmpty()).toList();
    }

    @Test
    void aPickedScreenBringsOutWhatItOpensAndWhatOpensIt() {
        ScreenGraph map = neighbourMap();
        interact(() -> canvas.around(Neighbours.of(map, "SHOP")));
        assertEquals(Set.of("Shop"), marked("picked"));
        assertEquals(Set.of("Home", "Offer"), marked("out"));
        assertEquals(Set.of("Home"), marked("in"));
        assertEquals(Set.of("Closed", "Bag", "Reward"), marked("dimmed"));
        interact(() -> canvas.around(null));
        for (String mark : List.of("picked", "out", "in", "dimmed")) assertEquals(Set.of(), marked(mark), mark);
    }

    @Test
    void theWayBetweenTwoScreensIsNumberedBothWaysRound() {
        ScreenGraph map = neighbourMap();
        interact(() -> canvas.way(WayBetween.of(map, "HOME", "OFFER").steps()));
        assertEquals(List.of("1", "2", "start"), steps());
        assertEquals(Set.of("Home", "Shop", "Offer"), marked("step"));
        interact(() -> canvas.way(WayBetween.of(map, "SHOP", "HOME").steps()));
        assertEquals(List.of("1", "start"), steps());
        assertEquals(Set.of("Offer", "Closed", "Bag", "Reward"), marked("dimmed"));
        interact(() -> canvas.way(List.of()));
        assertEquals(List.of(), steps());
        assertEquals(Set.of(), marked("dimmed"));
    }

    @Test
    void whatAPickBringsOutStaysOverALaterDrawing() {
        ScreenGraph map = neighbourMap();
        interact(() -> {
            canvas.light(Set.of("HOME", "BAG"));
            canvas.redraw();
        });
        assertEquals(Set.of("Home", "Bag"), marked("picked"));
        assertEquals(Set.of("Shop", "Offer", "Closed", "Reward"), marked("dimmed"));
        interact(() -> canvas.light(Set.of()));
        assertEquals(Set.of(), marked("dimmed"));
    }

    @Test
    void aCardSaysWhatIsUntriedAndThatNothingLeadsBack() {
        ScreenGraph map = neighbourMap();
        assertEquals(map.traps().size(), texts(".screen-card-trap").size());
        assertTrue(map.traps().contains("OFFER"), map.traps().toString());
        assertTrue(texts(".screen-card-untried").contains(map.untried("REWARD").size() + "?"),
                texts(".screen-card-untried").toString());
        interact(() -> canvas.light(Set.of("HOME")));
        assertTrue(canvas.graph().lookupAll(".screen-card-trap").stream().noneMatch(Node::isVisible),
                "a pick is read without them");
    }

    @Test
    void aLineWhoseButtonFailedIsRedAndItsLinkSaysWhy() {
        ScreenGraph map = neighbourMap();
        assertEquals(List.of("nothing moved"), ScreenCards.links(map).stream().map(Link::failed)
                .filter(why -> !why.isEmpty()).toList());
        assertFalse(canvas.graph().lookupAll(".graph-link-failed").isEmpty());
        interact(() -> canvas.show(ScreenCards.cards(map, Map.of()), ScreenCards.links(map).stream()
                .filter(link -> link.failed().isEmpty()).toList(), "HOME"));
        assertTrue(canvas.graph().lookupAll(".graph-link-failed").isEmpty());
    }
}
