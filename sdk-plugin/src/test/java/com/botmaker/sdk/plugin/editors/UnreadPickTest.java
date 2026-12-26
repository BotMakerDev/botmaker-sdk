// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.toolkit.testing.TestContexts;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.plugin.emulator.host.HostSecrets;
import com.botmaker.sdk.plugin.emulator.host.KeptSecrets;
import com.botmaker.shared.emulator.google.PasswordStore;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.io.IOException;
import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A value an editor cannot read is shown as written, never as one of the editor's own. */
class UnreadPickTest extends ApplicationTest {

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

    @Override
    public void start(Stage stage) {}

    @Test
    void aBackend() {
        interact(() -> {
            assertEquals("chosen()", ((MenuButton) BackendEditors.inputBackend(
                    TestContexts.typedSlot(BotSettings.InputBackend.class, "chosen()"))).getText());
            BotSettings.InputBackend held = BotSettings.InputBackend.values()[1];
            assertEquals(held.displayName(), ((MenuButton) BackendEditors.inputBackend(
                    TestContexts.typedSlot(BotSettings.InputBackend.class, "x").withValue(held))).getText());
        });
    }

    @Test
    void aRenderer() {
        interact(() -> {
            VBox unread = (VBox) BackendEditors.renderer(TestContexts.typedSlot(Renderer.class, "chosen()"));
            assertEquals("chosen()", ((MenuButton) unread.getChildren().getFirst()).getText());
            assertFalse(unread.getChildren().getLast().isVisible(), "what FAST costs is said of FAST alone");
            VBox fast = (VBox) BackendEditors.renderer(TestContexts.typedSlot(Renderer.class, "x")
                    .withValue(Renderer.FAST));
            assertTrue(fast.getChildren().getLast().isVisible());
        });
    }

    @Test
    void aState() {
        interact(() -> {
            TestContexts.Recording ctx = TestContexts.typedSlot(State.class, "chosen()");
            HBox row = (HBox) ScreenEditors.state(ctx);
            assertEquals(List.of(), selected(row));
            assertEquals(1, captions(row));

            ctx.withRefusal("It would not compile.");
            ((ToggleButton) row.getChildren().get(1)).fire();
            assertEquals(List.of(), selected(row), "a refused pick is not shown as picked");
            assertEquals(1, captions(row));

            ctx.withRefusal(null);
            ((ToggleButton) row.getChildren().get(1)).fire();
            assertEquals(List.of(State.SELECTED.displayName()), selected(row));
            assertEquals(0, captions(row));
            ((ToggleButton) row.getChildren().get(1)).fire();
            assertEquals(List.of(State.SELECTED.displayName()), selected(row), "a second press leaves it picked");
        });
    }

    @Test
    void theSecretsOfThisPc() {
        KeptSecrets.Index unread = new KeptSecrets.Index() {
            @Override
            public HostSecrets read() throws IOException {
                throw new IOException("its list could not be opened");
            }

            @Override
            public void change(String label, UnaryOperator<HostSecrets> edit) {}
        };
        interact(() -> {
            List<MenuItem> items = SecretEditors.offered(SecretEditors.listed(unread, PasswordStore.NONE), secret -> {});
            assertEquals(1, items.size());
            assertTrue(items.getFirst().isDisable());
            assertTrue(items.getFirst().getText().contains("its list could not be opened"));
        });
    }

    @Test
    void aSecretTypedIsCopiedAsCharacters() {
        interact(() -> {
            PasswordField field = new PasswordField();
            field.setText("made up");
            assertArrayEquals("made up".toCharArray(), SecretEditors.typed(field));
        });
    }

    private static List<String> selected(Parent row) {
        return row.getChildrenUnmodifiable().stream().filter(ToggleButton.class::isInstance)
                .map(ToggleButton.class::cast).filter(ToggleButton::isSelected).map(ToggleButton::getText).toList();
    }

    private static long captions(Parent row) {
        return row.getChildrenUnmodifiable().stream().filter(node -> written(node)).count();
    }

    private static boolean written(Node node) {
        return node instanceof Label label && "chosen()".equals(label.getText());
    }
}
