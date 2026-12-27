// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenParts.Part;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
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

/** One screen beside the map, headless: its picture, its list, and the settings of the button picked. */
class ScreenViewTest extends ApplicationTest {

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

    private static final double WIDTH = 400;

    @TempDir
    Path resources;
    private ScreenCanvas canvas;
    private ScrollPane around;
    private ScreenView view;
    private ScreenGraph graph;
    private Map<PartKey, Rect> boxes = Map.of();
    private Map<String, FrameCut> cuts = Map.of();
    private boolean pictured = true;
    private PartKey picked;
    private final List<String> opened = new ArrayList<>();

    private final ScreenView.Host host = new ScreenView.Host() {
        @Override
        public void pick(PartKey key) {
            picked = key;
            view.pick(key);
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
            return canvas.thumb(null, 48, "screen-row-thumb");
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
        around = new ScrollPane();
        around.setFitToWidth(true);
        around.setVbarPolicy(ScrollPane.ScrollBarPolicy.ALWAYS);
        around.getStylesheets().add(ScreenCanvas.SHEET);
        around.getStyleClass().add("screen-map");
        view = new ScreenView(around, host);
        around.setContent(view.node());
        stage.setScene(new Scene(around, WIDTH + 30, 600));
        stage.show();
        // The window is the same for every test, of other classes too, and some of them size it.
        stage.sizeToScene();
    }

    @BeforeEach
    void aPicture() throws IOException {
        ImageIO.write(new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB), "png",
                resources.resolve("home.png").toFile());
    }

    /** Home's picture and its buttons, {@code shop} and {@code bag} cut on it, {@code more} not on it. */
    private void home(int more) {
        List<Input> inputs = new ArrayList<>(List.of(click("shop"), click("bag")));
        for (int i = 0; i < more; i++) inputs.add(click("a_button_with_quite_a_long_name_number_" + i));
        Map<String, MapScreen> screens = new LinkedHashMap<>();
        screens.put("HOME", screen(Setup.named("Home").start().shot("home.png"), inputs.toArray(Input[]::new)));
        screens.put("SHOP", screen(Setup.named("Shop").from(ref("HOME", "shop"))));
        graph = ScreenGraph.of(screens);
        cuts = Map.of("shop", FrameCut.of(200, 100, new Rect(10, 10, 60, 30)),
                "bag", FrameCut.of(200, 100, new Rect(120, 50, 60, 30)));
    }

    private void shown(double width) {
        interact(() -> {
            canvas = new ScreenCanvas(pictured ? resources : null, id -> 1);
            canvas.show(List.of(ScreenCards.card(graph, "HOME", "")), List.of(), "HOME");
        });
        redrawn(width);
    }

    private void redrawn(double width) {
        interact(() -> {
            boxes = canvas.places("HOME", graph, cuts, null);
            view.show(new ScreenView.Shown(graph, "HOME", ScreenParts.of(graph, "HOME", boxes), boxes,
                    canvas.shotSize("HOME"), false, width), picked, List.of(), new FlowPane(), List.of());
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private List<String> said() {
        return view.node().lookupAll(".label").stream().map(node -> ((Labeled) node).getText()).toList();
    }

    private Hyperlink link(String text) {
        return view.node().lookupAll(".hyperlink").stream().map(Hyperlink.class::cast)
                .filter(link -> text.equals(link.getText())).findFirst().orElseThrow();
    }

    private Node line(String name) {
        return view.node().lookupAll(".screen-row-label").stream()
                .filter(node -> name.equals(((Labeled) node).getText())).findFirst().orElseThrow();
    }

    /** The boxes drawn on the picture, by the button each is of. */
    private Node box(String field) {
        return view.node().lookupAll(".screen-shot-box").stream()
                .filter(node -> node.getProperties().values().stream()
                        .anyMatch(p -> p instanceof ScreenCanvas.Pickable one && one.field().equals(field)))
                .findFirst().orElseThrow();
    }

    @Test
    void aBoxAndItsLinePickTheSameButton() {
        home(0);
        shown(WIDTH);
        clickOn(box("shop"));
        assertEquals(PartKey.own("shop"), picked);
        assertTrue(said().contains("settings of shop"), said().toString());
        assertTrue(box("shop").getStyleClass().contains("screen-shot-box-picked"));

        interact(link(ScreenView.ALL_BUTTONS)::fire);
        assertNull(picked);
        clickOn(line("Bag"));
        assertEquals(PartKey.own("bag"), picked);
        assertTrue(box("bag").getStyleClass().contains("screen-shot-box-picked"));
        assertFalse(box("shop").getStyleClass().contains("screen-shot-box-picked"));
    }

    @Test
    void theLinkOfALineOpensTheOtherScreenAndPicksNothing() {
        home(0);
        shown(WIDTH);
        clickOn(link("opens Shop"));
        assertEquals(List.of("SHOP"), opened);
        assertNull(picked);
    }

    @Test
    void allButtonsComesBackWhereTheListWas() {
        home(60);
        shown(WIDTH);
        interact(() -> around.setVvalue(0.5));
        double at = view.offset();
        assertTrue(at > 200, "the list is long enough to scroll: " + at);
        interact(() -> host.pick(PartKey.own("bag")));
        interact(link(ScreenView.ALL_BUTTONS)::fire);
        assertEquals(at, view.offset(), 2);
    }

    /** A bar's button stays where it is while the area moves under it: it is seen, and picked, over it. */
    @Test
    void aButtonOverAnAreaThatScrollsIsBoxedStill() throws IOException {
        Files.createDirectories(resources.resolve("screens/HOME@island"));
        for (String view : List.of("0-0.png", "1-0.png")) {
            Files.copy(resources.resolve("home.png"), resources.resolve("screens/HOME@island/" + view));
        }
        home(0);
        Map<String, MapScreen> screens = new LinkedHashMap<>(graph.screens());
        screens.put("HOME", screens.get("HOME").withInput("island", Scrolling.of(Area.ofFrame(0, 0, 1, 1),
                Scroll.drag(Order.WEST, 200, Duration.ofMillis(300))).axes(Axes.HORIZONTAL)
                .views("screens/HOME@island").columns(2).rows(1)));
        graph = ScreenGraph.of(screens);
        shown(WIDTH);
        assertTrue(said().contains("Island: its views, the one shown outlined"), said().toString());
        clickOn(box("bag"));
        assertEquals(PartKey.own("bag"), picked);
        assertTrue(box("bag").getStyleClass().contains("screen-shot-box-picked"));
    }

    /** A run going on adds a button: the button picked stays so, and the list stays where it was. */
    @Test
    void aButtonAddedByARunMovesNothing() {
        home(60);
        shown(WIDTH);
        interact(() -> around.setVvalue(0.5));
        double at = view.offset();
        home(61);
        redrawn(WIDTH);
        assertEquals(at, view.offset(), 2);

        interact(() -> host.pick(PartKey.own("bag")));
        home(62);
        redrawn(WIDTH);
        assertTrue(said().contains("settings of bag"));
        interact(link(ScreenView.ALL_BUTTONS)::fire);
        assertEquals(at, view.offset(), 2);
    }

    @Test
    void noPictureAndNoButtonSayWhatToDo() {
        pictured = false;
        graph = ScreenGraph.of(Map.of("HOME", screen(Setup.named("Home").start())));
        shown(WIDTH);
        assertTrue(said().containsAll(List.of(ScreenView.NO_PICTURE, ScreenView.NO_BUTTON)), said().toString());
    }

    @Test
    void longNamesStayInANarrowPanel() {
        home(60);
        interact(() -> around.getScene().getWindow().setWidth(290));
        shown(232);
        for (Node row : view.node().lookupAll(".screen-row")) {
            assertTrue(row.getBoundsInParent().getWidth() <= around.getViewportBounds().getWidth() + 1,
                    row.getBoundsInParent() + " in " + around.getViewportBounds());
        }
    }
}
