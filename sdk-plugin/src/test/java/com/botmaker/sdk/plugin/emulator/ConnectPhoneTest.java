// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.shared.emulator.SavedDevices;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Connect a phone's saved addresses: a list that cannot be read is said, and the form stays. */
class ConnectPhoneTest extends ApplicationTest {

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
    Path dir;

    private Path file;

    @Override
    public void start(Stage stage) {}

    @BeforeEach
    void aList() {
        file = dir.resolve("devices.json");
        System.setProperty(SavedDevices.FILE_PROPERTY, file.toString());
    }

    @AfterEach
    void noList() {
        System.clearProperty(SavedDevices.FILE_PROPERTY);
    }

    /** A folder where the list should be: neither read nor written. */
    private void unreadable() throws Exception {
        Files.deleteIfExists(file);
        Files.createDirectories(file.resolve("in the way"));
    }

    @Test
    void anAddressThatCannotBeSavedIsSaid() throws Exception {
        unreadable();
        interact(() -> {
            VBox section = new VBox(new Label("Saved addresses"));
            HBox row = ConnectPhone.addRow(section);
            all(row, TextField.class).findFirst().orElseThrow().setText("127.0.0.1:1");
            all(row, Button.class).findFirst().orElseThrow().fire();
            assertTrue(says(row, "Not saved"));
            assertEquals(1, section.getChildren().size(), "the form stays, with what was typed");
        });
    }

    @Test
    void aPhoneThatCannotBeForgottenIsSaid() throws Exception {
        unreadable();
        interact(() -> {
            VBox section = new VBox(new Label("Saved addresses"));
            HBox row = ConnectPhone.savedRow(section, SavedDevices.parseAddress("127.0.0.1:1", "Mine"));
            all(row, Button.class).findFirst().orElseThrow().fire();
            assertTrue(says(row, "Not forgotten"));
            assertEquals(1, section.getChildren().size(), "its row stays");
        });
    }

    @Test
    void aPhoneSavedThenForgottenLeavesTheList() {
        interact(() -> {
            VBox section = new VBox(new Label("Saved addresses"));
            HBox row = ConnectPhone.addRow(section);
            all(row, TextField.class).findFirst().orElseThrow().setText("127.0.0.1:1");
            all(row, Button.class).findFirst().orElseThrow().fire();
            assertEquals(1, SavedDevices.load().size());
            assertTrue(section.getChildren().size() > 1, "the list is drawn again");

            HBox saved = ConnectPhone.savedRow(section, SavedDevices.load().getFirst());
            all(saved, Button.class).findFirst().orElseThrow().fire();
            assertTrue(SavedDevices.load().isEmpty());
        });
    }

    private static boolean says(Parent row, String words) {
        return all(row, Label.class).anyMatch(label -> label.getText().contains(words));
    }

    private static <T> Stream<T> all(Parent in, Class<T> type) {
        return in.getChildrenUnmodifiable().stream().filter(type::isInstance).map(type::cast);
    }
}
