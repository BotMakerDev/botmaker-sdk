// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.testing.TestContexts;
import com.botmaker.sdk.api.bot.Launcher;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.input.KeySequence;
import com.botmaker.sdk.api.input.MouseButton;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.time.Duration;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An editor shows what the bot holds: a pick the host refuses changes neither its words nor what it selects. */
class RefusedPickTest extends ApplicationTest {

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

    private static final String WHY = "It would not compile.";

    private StackPane root;

    @Override
    public void start(Stage stage) {
        root = new StackPane();
        stage.setScene(new Scene(root, 400, 400));
        stage.show();
    }

    @Test
    void aGame() {
        interact(() -> {
            TestContexts.Recording ctx = TestContexts.typedSlot(Launcher.class, "Launcher.of(\"steam:1\")");
            MenuButton pill = new MenuButton("Held");
            Button launch = new Button();
            HBox row = new HBox(pill, launch);

            LauncherEditors.pick(ctx.withRefusal(WHY), pill, row, "steam:570");
            assertEquals("Held", pill.getText());
            assertSame(launch, row.getChildren().get(1));

            LauncherEditors.pick(ctx.withRefusal(null), pill, row, "steam:570");
            assertTrue(pill.getText().contains("570"), pill.getText());
            assertNotSame(launch, row.getChildren().get(1));
        });
    }

    /** A command line is listed by its program, the whole of it smaller underneath. */
    @Test
    void aCommandLineIsListedByItsProgram() {
        interact(() -> {
            MenuItem item = LauncherEditors.line(null, "cli:/opt/game/play --level 3", " (not installed)", null);
            List<String> said = ((VBox) ((CustomMenuItem) item).getContent()).getChildren().stream()
                    .map(label -> ((Label) label).getText()).toList();
            assertEquals(List.of("play (not installed)", "/opt/game/play --level 3"), said);
            assertEquals("Steam game 570", LauncherEditors.line(null, "steam:570", "", null).getText());
        });
    }

    @Test
    void aCaptureSource() {
        interact(() -> {
            TestContexts.Recording ctx = TestContexts.typedSlot(CaptureSource.class, "CaptureSource.monitor(0)");
            MenuButton pill = new MenuButton("Monitor 1");

            CaptureSourceEditors.pick(ctx.withRefusal(WHY), pill, CaptureSource.monitor(1));
            assertEquals("Monitor 1", pill.getText());

            CaptureSourceEditors.pick(ctx.withRefusal(null), pill, CaptureSource.monitor(1));
            assertEquals("Monitor 2", pill.getText());
        });
    }

    @Test
    void aPicture() {
        interact(() -> {
            TestContexts.Recording ctx = TestContexts.typedSlot(ImageTemplate.class, "Pictures.GOLD")
                    .withValue(new ImageTemplate("images/gold.png"));
            MenuButton pill = (MenuButton) TemplateEditors.template(ctx);
            pill.getOnShowing().handle(new Event(Event.ANY));

            ctx.withRefusal(WHY);
            pill.getItems().getLast().fire();
            assertEquals("gold", pill.getText());

            ctx.withRefusal(null);
            pill.getItems().getLast().fire();
            assertEquals(TemplateLibrary.DEFAULT_TEMPLATE_NAME, pill.getText());
        });
    }

    @Test
    void aMouseButton() {
        interact(() -> {
            TestContexts.Recording ctx = TestContexts.typedSlot(MouseButton.class, "MouseButton.LEFT")
                    .withValue(MouseButton.LEFT);
            Node mouse = shown(InputEditors.mouseButton(ctx));
            ToggleButton left = find(mouse, ToggleButton.class, ToggleButton::isSelected);
            ToggleButton other = find(mouse, ToggleButton.class, titled("Wheel"));
            ToggleButton right = find(mouse, ToggleButton.class, titled("Right"));

            ctx.withRefusal(WHY);
            other.fire();
            assertTrue(left.isSelected() && !other.isSelected(), "the button pressed is shown as picked");
            pressStrip(mouse);
            assertTrue(left.isSelected(), "the button clicked on the strip is shown as picked");

            ctx.withRefusal(null);
            other.fire();
            assertTrue(other.isSelected());
            pressStrip(mouse);
            assertEquals(MouseButton.RIGHT, ctx.value());
            assertTrue(right.isSelected());
        });
    }

    /** A value shown as written stays shown until a pick is written over it. */
    @Test
    void aMouseButtonOverAValueNotRead() {
        interact(() -> {
            TestContexts.Recording ctx = TestContexts.typedSlot(MouseButton.class, "pressed");
            Node mouse = shown(InputEditors.mouseButton(ctx));
            Predicate<Label> written = label -> "pressed".equals(label.getText());

            ctx.withRefusal(WHY);
            find(mouse, ToggleButton.class, button -> true).fire();
            assertEquals(1, all(mouse, Label.class).filter(written).count());
            assertEquals(0, all(mouse, ToggleButton.class).filter(ToggleButton::isSelected).count());

            ctx.withRefusal(null);
            find(mouse, ToggleButton.class, button -> true).fire();
            assertEquals(0, all(mouse, Label.class).filter(written).count());
            assertEquals(1, all(mouse, ToggleButton.class).filter(ToggleButton::isSelected).count());
        });
    }

    @Test
    void aKey() {
        assertPill(TestContexts.typedSlot(Key.class, "Key.B").withValue(Key.B), InputEditors::key, "B", "A",
                window -> find(window, ToggleButton.class, cap -> "A".equals(cap.getText())).fire());
    }

    @Test
    void aCombination() {
        Combo held = Combo.of(Key.CTRL);
        assertPill(TestContexts.typedSlot(Combo.class, "x").withValue(held), InputEditors::combo, "Ctrl", "Ctrl+A",
                window -> {
                    find(window, ToggleButton.class, cap -> "A".equals(cap.getText())).fire();
                    find(window, Button.class, Button::isDefaultButton).fire();
                });
    }

    @Test
    void aKeySequence() {
        KeySequence held = KeySequence.of(KeySequence.step(Combo.of(Key.A), Duration.ZERO),
                KeySequence.step(Combo.of(Key.B), Duration.ZERO));
        assertPill(TestContexts.typedSlot(KeySequence.class, "x").withValue(held), InputEditors::sequence,
                held.toString(), KeySequence.of(KeySequence.step(Combo.of(Key.B), Duration.ZERO)).toString(),
                window -> {
                    find(window, Button.class, button -> "✕".equals(button.getText())).fire();
                    find(window, Button.class, Button::isDefaultButton).fire();
                });
    }

    /** Opens {@code editor}'s window and makes {@code pick} in it, refused then written. */
    private void assertPill(TestContexts.Recording ctx, Function<ValueContext, Node> editor, String before,
                            String after, java.util.function.Consumer<Parent> pick) {
        interact(() -> {
            Button pill = (Button) shown(editor.apply(ctx));
            assertEquals(before, pill.getText());
            for (String why : new String[] {WHY, null}) {
                ctx.withRefusal(why);
                List<Window> open = List.copyOf(Window.getWindows());
                pill.fire();
                Window window = Window.getWindows().stream().filter(each -> !open.contains(each)).findFirst()
                        .orElseThrow();
                pick.accept(window.getScene().getRoot());
                assertEquals(why == null ? after : before, pill.getText());
                assertTrue(!window.isShowing(), "the window closes on a pick");
            }
        });
    }

    private Node shown(Node editor) {
        root.getChildren().setAll(editor);
        return editor;
    }

    private static void pressStrip(Node mouse) {
        Label strip = find(mouse, Label.class, label -> label.getText().startsWith("Click here"));
        strip.getOnMousePressed().handle(new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0,
                javafx.scene.input.MouseButton.SECONDARY, 1, false, false, false, false, false, false, true, false,
                false, true, null));
    }

    private static Predicate<ToggleButton> titled(String tooltip) {
        return button -> tooltip.equals(button.getTooltip().getText());
    }

    private static <T extends Labeled> T find(Node in, Class<T> type, Predicate<T> which) {
        return all(in, type).filter(which).findFirst().orElseThrow();
    }

    private static <T> Stream<T> all(Node in, Class<T> type) {
        Stream<T> self = type.isInstance(in) ? Stream.of(type.cast(in)) : Stream.empty();
        return in instanceof Parent parent
                ? Stream.concat(self, parent.getChildrenUnmodifiable().stream().flatMap(child -> all(child, type)))
                : self;
    }
}
