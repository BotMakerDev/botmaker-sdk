// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.accounts;

import com.botmaker.shared.emulator.config.AccountRecord;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** When an account's note is written: as the window closes too, and once. */
class NoteEditTest extends ApplicationTest {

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

    private static final AccountRecord FARM = new AccountRecord(AccountRecord.Kind.GOOGLE, "farm@example.com", "farm");

    private final List<String> written = new ArrayList<>();
    private Button other;
    private NoteEdit note;
    private Stage stage;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        other = new Button("Other");
        note = new NoteEdit(FARM, account -> written.add(account.note()));
        stage.setScene(new Scene(new VBox(note.field(), other), 300, 200));
        stage.show();
    }

    private void type(String text) {
        interact(() -> {
            note.field().requestFocus();
            note.field().setText(text);
        });
    }

    @Test
    void closingTheWindowWritesTheNoteBeingTyped() {
        type("moved");
        assertEquals(List.of(), written);
        interact(stage::hide);
        assertEquals(List.of("moved"), written);
    }

    @Test
    void closingTheWindowWritesNothingWhenNothingWasTyped() {
        interact(stage::hide);
        assertEquals(List.of(), written);
    }

    @Test
    void leavingTheFieldWritesItOnce() {
        type("moved");
        interact(other::requestFocus);
        interact(stage::hide);
        assertEquals(List.of("moved"), written);
    }

    @Test
    void aReadLeavesWhatIsBeingTyped() {
        type("mov");
        interact(() -> note.reread("from the book"));
        assertEquals("mov", note.field().getText());

        interact(() -> note.field().setText("from the book"));
        interact(other::requestFocus);
        assertEquals(List.of(), written, "as the book has it");
        interact(() -> note.reread("newer"));
        assertEquals("newer", note.field().getText());
    }

    @Test
    void aNoteOnlyClickedIntoFollowsTheBook() {
        interact(() -> note.field().requestFocus());
        interact(() -> note.reread("newer"));
        assertEquals("newer", note.field().getText());
        interact(stage::hide);
        assertEquals(List.of(), written, "the older note is not written over the newer one");
    }
}
