// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.source;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.plugin.screen.CaptureLabels;
import com.botmaker.sdk.plugin.source.SourcePicker.Selection;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.TabPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the Choose capture source window answers, headless, on tiles the test adds: no window or device is listed. */
class SourcePickerWindowTest extends ApplicationTest {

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

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final CaptureSource FIRST = CaptureSource.monitor(0);
    private static final CaptureSource SECOND = CaptureSource.monitor(1);

    @Override
    public void start(Stage stage) {}

    @Test
    void closingTheWindowFromItsTitleBarAnswersNothingOnEachTab() {
        for (CaptureSource current : List.of(CaptureSource.automatic(), CaptureSource.window("steam_app_0", "Game"),
                CaptureSource.emulator("Waydroid"), FIRST)) {
            assertTrue(answer(current, (picker, tiles) -> {
                add(picker, tiles, current);
                titleBarClose();
            }).isEmpty(), CaptureLabels.shortLabel(current));
        }
    }

    @Test
    void aTileOnlyClickedIsNotAnAnswer() {
        assertTrue(answer(FIRST, (picker, tiles) -> {
            click(add(picker, tiles, SECOND), 1);
            titleBarClose();
        }).isEmpty());
        assertTrue(answer(FIRST, (picker, tiles) -> {
            click(add(picker, tiles, SECOND), 1);
            press("Cancel");
        }).isEmpty());
    }

    @Test
    void selectAndADoubleClickAnswer() {
        assertAnswers(FIRST, answer(FIRST, (picker, tiles) -> {
            add(picker, tiles, FIRST);
            press("Select");
        }));
        assertAnswers(SECOND, answer(FIRST, (picker, tiles) -> click(add(picker, tiles, SECOND), 2)));
        assertAnswers(CaptureSource.automatic(), answer(CaptureSource.automatic(), (picker, tiles) -> press("Select")));
    }

    @Test
    void aTileThatArrivesAfterAClickChangesNothing() {
        assertAnswers(FIRST, answer(SECOND, (picker, tiles) -> {
            VBox clicked = add(picker, tiles, FIRST);
            click(clicked, 1);
            VBox late = add(picker, tiles, SECOND);
            assertTrue(marked(clicked));
            assertFalse(marked(late));
            press("Select");
        }));
        assertAnswers(CaptureSource.automatic(), answer(SECOND, (picker, tiles) -> {
            click(automaticCard(), 1);
            add(picker, tiles, SECOND);
            press("Select");
        }));
    }

    @Test
    void aTileThatArrivesBeforeAnyClickIsPicked() {
        assertAnswers(SECOND, answer(SECOND, (picker, tiles) -> {
            add(picker, tiles, FIRST);
            assertTrue(marked(add(picker, tiles, SECOND)));
            press("Select");
        }));
    }

    @Test
    void theClickedTileIsMarkedAgainOnceListedAgain() {
        assertAnswers(FIRST, answer(SECOND, (picker, tiles) -> {
            click(add(picker, tiles, FIRST), 1);
            tiles.getChildren().clear();
            assertFalse(marked(add(picker, tiles, SECOND)));
            assertTrue(marked(add(picker, tiles, FIRST)));
            press("Select");
        }));
    }

    /** What the picker opened on {@code current} answers once {@code user} acted in its shown window. */
    private Optional<Selection> answer(CaptureSource current, BiConsumer<SourcePicker, FlowPane> user) {
        AtomicReference<Optional<Selection>> answered = new AtomicReference<>();
        AtomicReference<Throwable> failed = new AtomicReference<>();
        interact(() -> {
            SourcePicker picker = new SourcePicker(null, null).preselect(current);
            answered.set(picker.showAndWait(grids -> Platform.runLater(() -> {
                try {
                    user.accept(picker, grids.monitors());
                } catch (Throwable wrong) {
                    failed.set(wrong);
                } finally {
                    window().ifPresent(Window::hide);
                }
            })));
        });
        if (failed.get() != null) throw new AssertionError(failed.get());
        return answered.get();
    }

    private static void assertAnswers(CaptureSource expected, Optional<Selection> answered) {
        CaptureSource target = answered.map(Selection.Concrete.class::cast).orElseThrow().target();
        assertTrue(CaptureLabels.same(expected, target), CaptureLabels.shortLabel(target));
    }

    private static VBox add(SourcePicker picker, FlowPane into, CaptureSource target) {
        VBox tile = SourcePicker.tile(CaptureLabels.shortLabel(target), "");
        picker.clickable(tile, target);
        picker.offer(tile, target);
        into.getChildren().add(tile);
        return tile;
    }

    private static boolean marked(Node tile) {
        return tile.getPseudoClassStates().contains(SELECTED);
    }

    private static Optional<Window> window() {
        return Window.getWindows().stream()
                .filter(w -> w instanceof Stage s && "Choose capture source".equals(s.getTitle())).findFirst();
    }

    /** ✕ as the system says it: a request, and the window hidden when nothing refused it. */
    private static void titleBarClose() {
        Window shown = window().orElseThrow();
        WindowEvent request = new WindowEvent(shown, WindowEvent.WINDOW_CLOSE_REQUEST);
        Event.fireEvent(shown, request);
        if (!request.isConsumed()) shown.hide();
    }

    private static void click(Node node, int count) {
        node.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, count,
                false, false, false, false, false, false, false, true, false, true, null));
    }

    private static Parent root() {
        return window().orElseThrow().getScene().getRoot();
    }

    private static Node automaticCard() {
        TabPane tabs = root().getChildrenUnmodifiable().stream().filter(TabPane.class::isInstance)
                .map(TabPane.class::cast).findFirst().orElseThrow();
        assertEquals(SourceTab.AUTOMATIC.displayName(), tabs.getTabs().getFirst().getText());
        return ((Parent) tabs.getTabs().getFirst().getContent()).getChildrenUnmodifiable().getFirst();
    }

    /** Presses the button of the bottom row that says {@code text}. */
    private static void press(String text) {
        Parent bottom = (Parent) root().getChildrenUnmodifiable().getLast();
        bottom.getChildrenUnmodifiable().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getText().equals(text)).findFirst().orElseThrow().fire();
    }
}
