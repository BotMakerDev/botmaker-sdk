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
import com.botmaker.sdk.plugin.assist.BoardCuts;
import com.botmaker.sdk.plugin.assist.ElementRows;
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
import javafx.scene.control.CheckBox;
import javafx.scene.control.Labeled;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The frozen frame, headless: what replaces it, what keeps it, and a read of the game that fails. */
class LiveBoardTest extends ApplicationTest {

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

    private static final String TREE = """
            <hierarchy><node index="0" text="Play" resource-id="game:id/play" class="android.widget.Button"
            package="game" clickable="true" enabled="true" visible-to-user="true" bounds="[2,2][20,12]"/></hierarchy>
            """;

    @TempDir
    static Path project;

    private final Game game = new Game();
    private final List<String> said = new ArrayList<>();
    private final List<String> selected = new ArrayList<>();
    private ScreenBoard board;
    private LiveBoard live;

    @Override
    public void start(Stage stage) {
        StudioServices services = services();
        ScreenGraph graph = ScreenGraph.of(Map.of(
                "HOME", MapFixtures.screen(MapFixtures.marks("home_title"), Setup.named("Home")),
                "SHOP", MapFixtures.screen("Shop")), Map.of());
        board = new ScreenBoard();
        live = new LiveBoard(services, board, new ScreenHands(services, () -> graph, said::add), () -> graph, game,
                said::add, selected::add, lit -> {}, (doing, screen, work) -> true);
        stage.setScene(new Scene((Parent) board.node(), 1200, 700));
        stage.show();
    }

    @AfterEach
    void closeTheForms() {
        interact(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
    }

    @Test
    void freezeGrabsOneFrame() {
        BufferedImage frame = image(4, 3);
        AtomicInteger looks = new AtomicInteger();
        Optional<BufferedImage> got = LiveBoard.grabOne(() -> {
            looks.incrementAndGet();
            return Optional.of(frame);
        });
        assertEquals(1, looks.get());
        assertSame(frame, got.orElseThrow());
    }

    @Test
    void aFailedReadFreezesNothing() {
        assertTrue(LiveBoard.grabOne(() -> {
            throw new IllegalStateException("no device");
        }).isEmpty());
        assertTrue(LiveBoard.grabOne(Optional::empty).isEmpty());
    }

    @Test
    void theMarkerOfAScreenATryOpenedIsCutOnTheTrysShot() {
        freeze();
        interact(() -> assertEquals(Optional.empty(), live.cutOpened("SHOP")));
        assertTrue(shows("60×20: Shop"), texts().toString());
        assertTrue(shows("✕ Stop cutting"), "the cut starts: " + texts());
    }

    @Test
    void aCutUnderWayStaysWhenATryOpensAScreen() {
        freeze();
        cutABox();
        interact(() -> {
            String kept = live.cutOpened("SHOP").orElseThrow();
            assertTrue(kept.startsWith("Shop") && kept.contains("Stop cutting"), kept);
        });
        theCutIsKept();
    }

    @Test
    void theRowsTickedStayWhenATryOpensAScreen() {
        game.tree = () -> Optional.of(UiTree.parse(TREE));
        freeze();
        until(() -> find(CheckBox.class, box -> !box.getText().isEmpty()).isPresent());
        interact(() -> find(CheckBox.class, box -> !box.getText().isEmpty()).orElseThrow().fire());
        interact(() -> {
            String kept = live.cutOpened("SHOP").orElseThrow();
            assertTrue(kept.startsWith("Shop") && kept.contains("ticked"), kept);
        });
        assertTrue(shows("40×30"), texts().toString());
        assertTrue(find(CheckBox.class, CheckBox::isSelected).isPresent());
    }

    @Test
    void rowsSavedHoldNothing() {
        List<ElementRows.Row> rows = ElementRows.of(UiTree.parse(TREE));
        interact(() -> {
            ElementList list = new ElementList(services(), () -> ScreenGraph.of(Map.of(), Map.of()),
                    (row, ticked) -> {}, (screen, picks) -> {});
            list.show(rows, null, false);
            list.tick(rows.getFirst(), true);
            assertTrue(list.hasUnsaved());
            list.saved(rows);
            assertFalse(list.hasUnsaved());
        });
    }

    @Test
    void theFrameStaysWhenTheTryTookNoShot() {
        game.shot = Optional.empty();
        freeze();
        interact(() -> assertTrue(live.cutOpened("SHOP").orElseThrow().startsWith("Shop has no shot")));
        assertTrue(shows("40×30"), texts().toString());
        assertFalse(shows("✕ Stop cutting"), texts().toString());
    }

    @Test
    void aGrabThatDiesSaysSo() {
        game.look = () -> raise(new LinkageError("no library"));
        press("❄ Freeze");
        until(() -> !said.isEmpty());
        assertEquals("It failed: no library", said.getLast());
        assertFalse(button("❄ Freeze").isDisabled());
    }

    @Test
    void aMissedFrameIsRefusedWhileCutting() throws IOException {
        Path missed = missed();
        freeze();
        cutABox();
        interact(() -> live.openMissed(missed, screen -> {}));
        until(() -> !said.isEmpty());
        assertTrue(said.getLast().startsWith("Cutting on this frame: ✓ Save or ✕ Stop cutting first"),
                said.toString());
        theCutIsKept();
    }

    @Test
    void aMissedFrameReadWhileACutBeganIsRefused() throws IOException {
        Path missed = missed();
        freeze();
        CountDownLatch cut = new CountDownLatch(1);
        game.screen = () -> {
            await(cut);
            return Optional.of("HOME");
        };
        interact(() -> live.openMissed(missed, screen -> {}));
        cutABox();
        cut.countDown();
        until(() -> !said.isEmpty());
        assertTrue(said.getLast().startsWith("Cutting on this frame"), said.toString());
        theCutIsKept();
    }

    @Test
    void aMissedFrameOpensWhenItsScreenCannotBeRead() throws IOException {
        game.screen = () -> {
            throw new IllegalStateException("no device");
        };
        Path missed = missed();
        interact(() -> live.openMissed(missed, screen -> {}));
        until(() -> shows("50×50"));
        assertTrue(said.getLast().contains("no device"), said.toString());
    }

    @Test
    void aWatchThatFailsFreesTheBoard() {
        for (Throwable failure : List.of(new IllegalStateException("no device"), new LinkageError("no library"))) {
            said.clear();
            game.watch = () -> raise(failure);
            if (!shows("40×30")) {
                freeze();
                cutABox();
            }
            press("◉ Watch");
            until(() -> !said.isEmpty());
            assertEquals("It failed: " + failure.getMessage(), said.getLast());
            assertFalse(button("◉ Watch").isDisabled());
            theCutIsKept();
        }
    }

    @Test
    void aLongerWatchThatFailsFreesTheForm() {
        game.watch = () -> new BoardCuts.Watch(new FrameWatch.Watched(List.of(image(8, 8), image(8, 8)), 60, 60,
                Duration.ofSeconds(1), Optional.empty(), FrameWatch.Ending.LONGEST_REACHED), null);
        freeze();
        cutABox();
        press("◉ Watch");
        until(() -> find(Button.class, titled("◉ Watch longer")).isPresent());
        game.watch = () -> raise(new IllegalStateException("no device"));
        press("◉ Watch longer");
        until(() -> shows("It failed: no device"));
        assertFalse(button("◉ Watch longer").isDisabled());
        assertTrue(find(CheckBox.class, box -> box.getText().equals("frame 1") && !box.isDisabled()).isPresent());
    }

    @Test
    void aLookThatFailsAfterTheTreeWasReadKeepsTheTree() {
        game.tree = () -> Optional.of(UiTree.parse(TREE));
        game.look = new Supplier<>() {
            private final AtomicInteger looks = new AtomicInteger();

            @Override
            public Optional<BufferedImage> get() {
                if (looks.getAndIncrement() > 0) throw new IllegalStateException("no device");
                return Optional.of(image(40, 30));
            }
        };
        press("❄ Freeze");
        until(() -> shows("40×30: Home"));
        assertTrue(said.getLast().contains("no device"), said.toString());
        assertTrue(find(CheckBox.class, box -> !box.getText().isEmpty()).isPresent(), texts().toString());
    }

    @Test
    void aFrameWhoseReadDiesSaysSo() {
        game.tree = () -> raise(new LinkageError("no library"));
        press("❄ Freeze");
        until(() -> !said.isEmpty());
        assertEquals("It failed: no library", said.getLast());
        assertTrue(shows(ElementRows.UNREAD), texts().toString());
        assertFalse(shows("reading which screen"), texts().toString());
    }

    // --- a frame is of one screen ---

    @Test
    void theFramesScreenIsPicked() {
        freeze();
        assertEquals(List.of("HOME"), selected);
    }

    @Test
    void anotherScreenPickedPutsTheFrameAway() {
        freeze();
        interact(() -> live.picked("SHOP"));
        assertFalse(shows("❄ Frozen"), texts().toString());
    }

    @Test
    void cuttingWithNothingDrawnEndsWhenAnotherScreenIsPicked() {
        freeze();
        press("✂ Cut");
        interact(() -> live.picked("SHOP"));
        assertFalse(shows("✕ Stop cutting"), texts().toString());
        assertFalse(shows("❄ Frozen"), texts().toString());
    }

    @Test
    void theCutsDrawnStayWhenAnotherScreenIsPicked() {
        freeze();
        cutABox();
        interact(() -> live.picked("SHOP"));
        theCutIsKept();
        interact(() -> live.cut("SHOP", true));
        assertTrue(said.getLast().contains("Home"), said.toString());
        theCutIsKept();
    }

    @Test
    void aScreenIsNotCutOnAnotherOnesFrame() {
        freeze();
        interact(() -> live.cut("SHOP", true));
        assertTrue(shows("60×20: Shop"), texts().toString());
        assertTrue(shows("✕ Stop cutting"), texts().toString());
    }

    @Test
    void theFrameOfAScreenOwingItsMarkerCutsThatMarker() {
        game.screen = Optional::empty;
        interact(() -> live.picked("SHOP"));
        press("❄ Freeze");
        until(() -> shows("This is Shop: cut its marker"));
        assertFalse(shows("no screen of the map"), texts().toString());
        press("This is Shop: cut its marker");
        assertTrue(shows("40×30: Shop"), texts().toString());
        assertTrue(shows("✕ Stop cutting"), texts().toString());
    }

    @Test
    void aFrameOfNoScreenOffersANewOne() {
        game.screen = Optional::empty;
        interact(() -> live.picked("HOME"));
        press("❄ Freeze");
        until(() -> shows("New screen…"));
        assertFalse(shows("cut its marker, a"), texts().toString());
    }

    @Test
    void cuttingSaysWhatToDrag() {
        freeze();
        press("✂ Cut");
        assertTrue(shows("drag a box"), texts().toString());
        assertFalse(visible("Click a box: go where it leads"), "the shot's hint is not the frame's");
    }

    @Test
    void aGameWithNoTreeKeepsTheBoardWhole() {
        game.readsTree = false;
        freeze();
        assertFalse(shows("No tree here"), texts().toString());
    }

    // --- the person ---

    private void freeze() {
        press("❄ Freeze");
        until(() -> shows("40×30: Home"));
    }

    /** ✂ Cut, then one box drawn on the frame. */
    private void cutABox() {
        press("✂ Cut");
        interact(() -> {
            Node marks = find(Node.class, node -> node.getCursor() == Cursor.CROSSHAIR).orElseThrow();
            mouse(marks, MouseEvent.MOUSE_PRESSED, 100);
            mouse(marks, MouseEvent.MOUSE_DRAGGED, 300);
            mouse(marks, MouseEvent.MOUSE_RELEASED, 300);
        });
        assertFalse(button("✓ Save it…").isDisabled(), "a cut is drawn");
    }

    private void theCutIsKept() {
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(shows("40×30"), texts().toString());
        assertFalse(button("✓ Save it…").isDisabled(), "the cut is still there");
    }

    private static void mouse(Node on, EventType<MouseEvent> type, double at) {
        Event.fireEvent(on, new MouseEvent(type, at, at, at, at, MouseButton.PRIMARY, 1, false, false, false, false,
                true, false, false, false, false, false, null));
    }

    private void press(String title) {
        interact(() -> button(title).fire());
    }

    private Button button(String title) {
        return find(Button.class, titled(title)).orElseThrow(() -> new AssertionError(title + " in " + texts()));
    }

    private static Predicate<Button> titled(String title) {
        return button -> title.equals(button.getText());
    }

    private boolean shows(String part) {
        return texts().stream().anyMatch(text -> text.contains(part));
    }

    private List<String> texts() {
        return onFx(() -> nodes().filter(Labeled.class::isInstance).map(node -> ((Labeled) node).getText())
                .filter(text -> text != null && !text.isEmpty()).toList());
    }

    /** Whether a label holding {@code part} is on the window and not hidden. */
    private boolean visible(String part) {
        return find(Labeled.class, label -> label.isVisible() && label.getText() != null
                && label.getText().contains(part)).isPresent();
    }

    private <T extends Node> Optional<T> find(Class<T> type, Predicate<T> which) {
        return onFx(() -> nodes().filter(type::isInstance).map(type::cast).filter(which).findFirst());
    }

    private static <T> T onFx(Callable<T> read) {
        return WaitForAsyncUtils.waitForAsyncFx(10_000, read);
    }

    private static Stream<Node> nodes() {
        return List.copyOf(Window.getWindows()).stream().flatMap(window -> under(window.getScene().getRoot()));
    }

    private static Stream<Node> under(Node node) {
        return Stream.concat(Stream.of(node), node instanceof Parent parent
                ? List.copyOf(parent.getChildrenUnmodifiable()).stream().flatMap(LiveBoardTest::under)
                : Stream.empty());
    }

    private void until(Callable<Boolean> met) {
        try {
            WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, met);
            WaitForAsyncUtils.waitForFxEvents();
        } catch (TimeoutException late) {
            throw new AssertionError("Said " + said + ", shown " + texts(), late);
        }
    }

    // --- the game ---

    /** A game on HOME, 40×30, giving no tree; each read is a test's to change. */
    private static final class Game implements BoardReads {

        private volatile Supplier<Optional<BufferedImage>> look = () -> Optional.of(image(40, 30));
        private volatile Supplier<Optional<UiTree>> tree = Optional::empty;
        private volatile Supplier<Optional<String>> screen = () -> Optional.of("HOME");
        private volatile Supplier<BoardCuts.Watch> watch = () -> new BoardCuts.Watch(null, "Not watched.");
        private volatile boolean readsTree = true;
        private volatile Optional<BufferedImage> shot = Optional.of(image(60, 20));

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
        public Optional<String> screen(PanelContext context, BufferedImage frame) {
            return screen.get();
        }

        @Override
        public BoardCuts.Watch watch(PanelContext context, Drawn cut, BufferedImage frame, List<BufferedImage> kept,
                                     Consumer<FrameWatch.Progress> seen) {
            return watch.get();
        }

        @Override
        public Optional<BufferedImage> shot(String constant) {
            return shot;
        }
    }

    private static <T> T raise(Throwable failure) {
        if (failure instanceof Error error) throw error;
        throw (RuntimeException) failure;
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private static Path missed() throws IOException {
        Path file = project.resolve("missed.png");
        ImageIO.write(image(50, 50), "png", file.toFile());
        return file;
    }

    private static BufferedImage image(int width, int height) {
        return new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    }

    private static StudioServices services() {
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
