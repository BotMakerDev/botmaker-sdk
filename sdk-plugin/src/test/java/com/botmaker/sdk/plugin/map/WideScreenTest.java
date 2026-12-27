// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenParts.Part;
import com.botmaker.sdk.plugin.map.ScreenReadings.Reading;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.shape.Line;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.botmaker.sdk.internal.screens.MapFixtures.click;
import static com.botmaker.sdk.internal.screens.MapFixtures.ref;
import static com.botmaker.sdk.internal.screens.MapFixtures.screen;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One screen with most of the window, headless: its picture, the names around it, and the settings of the one picked. */
class WideScreenTest extends ApplicationTest {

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
    private WideScreen wide;
    private ScreenGraph graph;
    private Map<String, FrameCut> cuts;
    private PartKey picked;
    private List<Reading> reads = List.of();
    private final List<String> opened = new ArrayList<>();

    private final ScreenView.Host host = new ScreenView.Host() {
        @Override
        public void pick(PartKey key) {
            picked = key;
            wide.pick(key);
        }

        @Override
        public void open(String constant) {
            opened.add(constant);
        }

        @Override
        public Optional<Node> picture(double width, List<Part> parts) {
            return canvas.shotWithParts("HOME", graph, width, ScreenCards.rows(graph, "HOME"), List.of(), cuts, null,
                    picked == null ? null : picked.toString(), parts, row -> pick(row.key()));
        }

        @Override
        public List<Node> settings(PartKey key) {
            return List.of(new Label("settings of " + key));
        }

        @Override
        public Node thumb(PartKey key) {
            return new Label();
        }

        @Override
        public String about(PartKey key) {
            return "";
        }

        @Override
        public List<Node> beside(PartKey key) {
            return List.of();
        }
    };

    @Override
    public void start(Stage stage) {
        wide = new WideScreen(host, constant -> Optional.empty());
        stage.setScene(new Scene(new BorderPane(wide.node()), 1000, 700));
        stage.show();
        // The window is the same for every test, of other classes too, and some of them size it.
        stage.sizeToScene();
    }

    /** Home on a picture of this size: {@code shop} at its left, {@code bag} at its right, {@code away} not on it. */
    private void home(int width, int height, boolean page) throws IOException {
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png",
                resources.resolve("home.png").toFile());
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("Home").start().shot("home.png"), click("shop"), click("bag"),
                click("away")));
        screens.put("SHOP", screen(Setup.named("Shop").from(ref("HOME", "shop"))));
        graph = ScreenGraph.of(screens);
        cuts = Map.of("shop", FrameCut.of(width, height, new Rect(10, 10, 60, 30)),
                "bag", FrameCut.of(width, height, new Rect(width - 80, height - 50, 60, 30)));
        interact(() -> {
            canvas = new ScreenCanvas(resources, id -> 1);
            canvas.show(List.of(ScreenCards.card(graph, "HOME", "")), List.of(), "HOME");
            Map<PartKey, Rect> boxes = canvas.places("HOME", graph, cuts, null);
            wide.show(new ScreenView.Shown(graph, "HOME", ScreenParts.of(graph, "HOME", boxes), boxes,
                    canvas.shotSize("HOME"), page, 0), Map.of(), reads, picked, List.of(), new FlowPane());
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private Node name(String name) {
        return wide.node().lookupAll(".wide-name-label").stream()
                .filter(node -> name.equals(((Labeled) node).getText())).findFirst().orElseThrow();
    }

    private Node box(String field) {
        return wide.node().lookupAll(".screen-shot-box").stream()
                .filter(node -> node.getProperties().values().stream()
                        .anyMatch(p -> p instanceof ScreenCanvas.Pickable one && one.field().equals(field)))
                .findFirst().orElseThrow();
    }

    private static Bounds at(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    /** Whether {@code node} and all it is in are shown. */
    private static boolean seen(Node node) {
        for (Node each = node; each != null; each = each.getParent()) if (!each.isVisible()) return false;
        return true;
    }

    private boolean says(String text) {
        return wide.node().lookupAll(".label").stream().filter(WideScreenTest::seen)
                .anyMatch(node -> text.equals(((Labeled) node).getText()));
    }

    /** At a tall picture's sides, a line from each name to its button. */
    @Test
    void theNamesAreAroundATallPicture() throws IOException {
        home(300, 600, false);
        assertTrue(at(name("Shop")).getMaxX() < at(box("shop")).getMinX());
        assertTrue(at(name("Bag")).getMinX() > at(box("bag")).getMaxX());
        assertTrue(says(WideScreen.AWAY));
        List<Node> lines = List.copyOf(wide.node().lookupAll(".wide-line"));
        assertEquals(2, lines.size(), "none to the one not on the picture");
        Line shop = (Line) lines.getFirst();
        assertEquals(at(box("shop")).getCenterY(), shop.localToScene(shop.getEndX(), shop.getEndY()).getY(), 1);
    }

    @Test
    void theNamesAreUnderAWidePictureByNumber() throws IOException {
        home(600, 300, false);
        assertTrue(at(name("Shop")).getMinY() > at(box("bag")).getMaxY());
        assertTrue(wide.node().lookupAll(".wide-line").isEmpty());
        // One on the button and one before its name.
        assertEquals(2, wide.node().lookupAll(".wide-number").stream()
                .filter(node -> "1".equals(((Labeled) node).getText())).count());
    }

    /** A pick keeps the picture where it is, and its settings are where the names were. */
    @Test
    void thePictureStaysAndTheSettingsTakeTheNamesPlace() throws IOException {
        for (boolean tall : List.of(true, false)) {
            picked = null;
            home(tall ? 300 : 600, tall ? 600 : 300, false);
            Node bag = box("bag");
            Bounds before = at(bag);
            Bounds name = at(name("Bag"));
            clickOn(bag);
            WaitForAsyncUtils.waitForFxEvents();
            assertEquals(PartKey.own("bag"), picked);
            // Its middle: the box picked has a thicker edge.
            assertEquals(before.getCenterX(), at(bag).getCenterX(), 0.5);
            assertEquals(before.getCenterY(), at(bag).getCenterY(), 0.5);
            assertTrue(box("bag") == bag, "the picture is not drawn again");
            assertTrue(says("settings of bag"));
            assertFalse(seen(name("Bag")));
            Bounds settings = at(wide.node().lookupAll(".label").stream()
                    .filter(node -> "settings of bag".equals(((Labeled) node).getText())).findFirst().orElseThrow());
            if (tall) assertTrue(settings.getMinX() > before.getMaxX());
            else assertTrue(settings.getMinY() > before.getMaxY());
            assertTrue(name.getWidth() > 0);

            interact(wide.node().lookupAll(".hyperlink").stream().map(Hyperlink.class::cast)
                    .filter(link -> ScreenView.ALL_BUTTONS.equals(link.getText())).findFirst().orElseThrow()::fire);
            WaitForAsyncUtils.waitForFxEvents();
            assertNull(picked);
            assertTrue(seen(name("Bag")));
        }
    }

    /** Along a page, a button's settings are at its height and scroll with it. */
    @Test
    void aPagesNamesAndSettingsAreAtTheirButtonsHeight() throws IOException {
        home(300, 1_500, true);
        assertEquals(at(box("bag")).getCenterY(), at(name("Bag")).getCenterY(), 6);
        interact(() -> host.pick(PartKey.own("bag")));
        WaitForAsyncUtils.waitForFxEvents();
        Node settings = wide.node().lookupAll(".label").stream()
                .filter(node -> "settings of bag".equals(((Labeled) node).getText())).findFirst().orElseThrow();
        assertEquals(at(box("bag")).getCenterY(), at(settings).getCenterY(), 60);
    }

    @Test
    void aNamePicksItsButtonAndItsLinkOpensTheOtherScreen() throws IOException {
        home(300, 600, false);
        interact(wide.node().lookupAll(".hyperlink").stream().map(Hyperlink.class::cast)
                .filter(link -> "opens Shop".equals(link.getText())).findFirst().orElseThrow()::fire);
        assertEquals(List.of("SHOP"), opened);
        assertNull(picked);
        clickOn(name("Shop"));
        assertEquals(PartKey.own("shop"), picked);
        assertTrue(box("shop").getStyleClass().contains("screen-shot-box-picked"));
    }

    /** A button not found yet is not said to be missing until the search has ended. */
    @Test
    void whileThePictureIsSearchedNothingIsSaidToBeMissing() throws IOException {
        interact(() -> wide.looking(true));
        home(300, 600, false);
        assertTrue(says(WideScreen.LOOKING));
        assertFalse(says(WideScreen.AWAY));
        interact(() -> wide.looked());
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(says(WideScreen.AWAY));
        assertFalse(says(WideScreen.LOOKING));
    }

    /** With no picture no button is on it or off it, and none has a number to look for. */
    @Test
    void aScreenWithoutAPictureListsItsButtonsByPart() throws IOException {
        home(300, 600, false);
        interact(() -> wide.show(new ScreenView.Shown(graph, "HOME", ScreenParts.of(graph, "HOME", Map.of()), Map.of(),
                Optional.empty(), false, 0), Map.of(), reads, null, List.of(), new FlowPane()));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(says(ScreenView.NO_PICTURE));
        assertTrue(says("Shop"));
        assertFalse(says(WideScreen.AWAY));
        assertTrue(wide.node().lookupAll(".wide-number").isEmpty());
    }

    /** What the bot reads is boxed and named as a button is, and a click there does nothing. */
    @Test
    void whatTheBotReadsIsBoxedAndNamed() throws IOException {
        reads = List.of(new Reading("Gold", "digits gold", Optional.of(new Rect(100, 200, 80, 20))),
                new Reading("Battery", "text", Optional.empty()));
        home(300, 600, false);
        assertTrue(says(WideScreen.READ));
        assertTrue(says("digits gold"));
        assertTrue(says("Battery"));
        assertEquals(1, wide.node().lookupAll(".wide-read-box").size(), "none for the one with no place");
        assertEquals(3, wide.node().lookupAll(".wide-line").size(), "one more than the buttons' two");
        Bounds picture = at(box("shop"));
        double scale = (at(box("bag")).getMinX() - picture.getMinX()) / (220 - 10);
        assertEquals(picture.getMinX() + 90 * scale, at(wide.node().lookup(".wide-read-box")).getMinX(), 2);
        clickOn(name("Gold"));
        assertNull(picked);

        home(600, 300, false);
        assertEquals(6, wide.node().lookupAll(".wide-number").size(), "two buttons and a reading, twice each");
    }

    @Test
    void aReadingTakesNoClickFromTheButtonUnderIt() throws IOException {
        reads = List.of(new Reading("Gold", "digits gold", Optional.of(new Rect(0, 0, 200, 200))));
        home(300, 600, false);
        clickOn(box("shop"));
        assertEquals(PartKey.own("shop"), picked);
    }

    /** Picked while it has no size yet: drawn with it once it has one. */
    @Test
    void aPickBeforeItIsDrawnIsKept() {
        WideScreen early = new WideScreen(host, constant -> Optional.empty());
        interact(() -> early.pick(PartKey.own("shop")));
        assertTrue(early.settingsWidth() > 0);
    }
}
