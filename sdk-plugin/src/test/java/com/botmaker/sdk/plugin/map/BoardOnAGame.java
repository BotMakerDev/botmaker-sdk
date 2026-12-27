// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.Dialogs;
import com.botmaker.plugin.api.History;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.Theme;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapFixtures;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.plugin.assist.BoardCuts;
import com.botmaker.sdk.plugin.map.CutLayer.Drawn;
import com.botmaker.sdk.plugin.pictures.FrameWatch;
import com.botmaker.shared.emulator.tree.UiTree;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A board over a made up game, headless: what its tests press, draw and read. */
abstract class BoardOnAGame extends ApplicationTest {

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

    static final String TREE = """
            <hierarchy><node index="0" text="Play" resource-id="game:id/play" class="android.widget.Button"
            package="game" clickable="true" enabled="true" visible-to-user="true" bounds="[2,2][20,12]"/></hierarchy>
            """;

    @TempDir
    static Path project;

    final Game game = new Game();
    final List<String> said = new ArrayList<>();
    final List<String> selected = new ArrayList<>();
    /** The map: Home, told by its title, and Shop, which owes its marker. */
    volatile ScreenGraph graph;
    AnswerLine answer;
    GameView board;
    LiveBoard live;

    @Override
    public void start(Stage stage) {
        StudioServices services = services();
        graph = ScreenGraph.of(Map.of(
                "HOME", MapFixtures.screen(MapFixtures.marks("home_title"), Setup.named("Home")),
                "SHOP", MapFixtures.screen("Shop")), Map.of());
        answer = new AnswerLine();
        board = new GameView(answer, () -> {});
        live = new LiveBoard(services, board, new ScreenHands(services, () -> graph, said::add), () -> graph, game,
                said::add, selected::add, lit -> {}, (doing, screen, work) -> true, area -> {});
        BorderPane panel = panel();
        FlowPane bar = new FlowPane();
        bar.getChildren().addAll(live.controls());
        bar.getChildren().add(board.tools());
        panel.setTop(bar);
        stage.setScene(new Scene(panel, 1200, 700));
        stage.show();
    }

    /** The game over what the last action answered, as the Screen tab has them. */
    BorderPane panel() {
        BorderPane panel = new BorderPane(board.node());
        panel.setBottom(answer.node());
        return panel;
    }

    @AfterEach
    void closeTheForms() {
        interact(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
    }

    // --- the person ---

    void freeze() {
        press("❄ Freeze");
        until(() -> shows("40×30: Home"));
    }

    /** ✂ Cut, then one box drawn on the frame. */
    void cutABox() {
        press("✂ Cut");
        drawABox();
    }

    void drawABox() {
        interact(() -> {
            Node marks = find(Node.class, node -> node.getCursor() == Cursor.CROSSHAIR).orElseThrow();
            mouse(marks, MouseEvent.MOUSE_PRESSED, 100);
            mouse(marks, MouseEvent.MOUSE_DRAGGED, 300);
            mouse(marks, MouseEvent.MOUSE_RELEASED, 300);
        });
        assertFalse(button("✓ Save it…").isDisabled(), "a cut is drawn");
    }

    void theCutIsKept() {
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(shows("40×30"), texts().toString());
        assertFalse(button("✓ Save it…").isDisabled(), "the cut is still there");
    }

    static void mouse(Node on, EventType<MouseEvent> type, double at) {
        Event.fireEvent(on, new MouseEvent(type, at, at, at, at, MouseButton.PRIMARY, 1, false, false, false, false,
                true, false, false, false, false, false, null));
    }

    void press(String title) {
        interact(() -> button(title).fire());
    }

    Button button(String title) {
        return find(Button.class, titled(title)).orElseThrow(() -> new AssertionError(title + " in " + texts()));
    }

    static Predicate<Button> titled(String title) {
        return button -> title.equals(button.getText());
    }

    boolean shows(String part) {
        return texts().stream().anyMatch(text -> text.contains(part));
    }

    List<String> texts() {
        return onFx(() -> nodes().filter(Labeled.class::isInstance).map(node -> ((Labeled) node).getText())
                .filter(text -> text != null && !text.isEmpty()).toList());
    }

    /** Whether a label holding {@code part} is on the window and not hidden. */
    boolean visible(String part) {
        return find(Labeled.class, label -> label.isVisible() && label.getText() != null
                && label.getText().contains(part)).isPresent();
    }

    <T extends Node> Optional<T> find(Class<T> type, Predicate<T> which) {
        return onFx(() -> nodes().filter(type::isInstance).map(type::cast).filter(which).findFirst());
    }

    static <T> T onFx(Callable<T> read) {
        return WaitForAsyncUtils.waitForAsyncFx(10_000, read);
    }

    static Stream<Node> nodes() {
        return List.copyOf(Window.getWindows()).stream().flatMap(window -> under(window.getScene().getRoot()));
    }

    static Stream<Node> under(Node node) {
        return Stream.concat(Stream.of(node), node instanceof Parent parent
                ? List.copyOf(parent.getChildrenUnmodifiable()).stream().flatMap(BoardOnAGame::under)
                : Stream.empty());
    }

    void until(Callable<Boolean> met) {
        try {
            WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, met);
            WaitForAsyncUtils.waitForFxEvents();
        } catch (TimeoutException late) {
            throw new AssertionError("Said " + said + ", shown " + texts(), late);
        }
    }

    // --- the game ---

    /** A game on HOME, 40×30, giving no tree; each read is a test's to change. */
    static final class Game implements BoardReads {

        volatile Supplier<Optional<BufferedImage>> look = () -> Optional.of(image(40, 30));
        volatile Supplier<Optional<UiTree>> tree = Optional::empty;
        volatile Supplier<Shown> shown = () -> new Shown("HOME", List.of());
        volatile Supplier<BoardCuts.Watch> watch = () -> new BoardCuts.Watch(null, "Not watched.");
        volatile boolean readsTree = true;
        volatile Optional<String> title = Optional.empty();
        volatile Optional<BufferedImage> shot = Optional.of(image(60, 20));

        @Override
        public Optional<BufferedImage> look(PanelContext context) {
            return look.get();
        }

        @Override
        public Optional<UiTree> tree(PanelContext context) {
            return tree.get();
        }

        @Override
        public boolean readsTree(PanelContext context) {
            return readsTree;
        }

        @Override
        public Shown shown(PanelContext context, BufferedImage frame) {
            return shown.get();
        }

        @Override
        public BoardCuts.Watch watch(PanelContext context, Drawn cut, BufferedImage frame, List<BufferedImage> kept,
                                     Consumer<FrameWatch.Progress> seen) {
            return watch.get();
        }

        @Override
        public Optional<String> title(BufferedImage frame) {
            return title;
        }

        @Override
        public Optional<BufferedImage> shot(String constant) {
            return shot;
        }
    }

    static <T> T raise(Throwable failure) {
        if (failure instanceof Error error) throw error;
        throw (RuntimeException) failure;
    }

    static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    static Path missed() throws IOException {
        Path file = project.resolve("missed.png");
        ImageIO.write(image(50, 50), "png", file.toFile());
        return file;
    }

    static BufferedImage image(int width, int height) {
        return new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    }

    static StudioServices services() {
        return new StudioServices() {
            @Override
            public Path projectDir() {
                return project;
            }

            @Override
            public Path resourcesDir() {
                return project;
            }

            @Override
            public Theme theme() {
                return Theme.PLAIN;
            }

            @Override
            public Dialogs dialogs() {
                return Dialogs.NONE;
            }

            @Override
            public PluginValues pluginValues() {
                return null;
            }

            @Override
            public History history() {
                return History.NONE;
            }
        };
    }
}
