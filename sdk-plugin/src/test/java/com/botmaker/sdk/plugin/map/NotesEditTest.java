// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The panel's notes box: what is typed for a screen stays until it is saved, and newer notes are told, not hidden. */
class NotesEditTest extends ApplicationTest {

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

    private final NotesEdit notes = new NotesEdit();

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new StackPane(), 200, 100));
        stage.show();
    }

    private NotesEdit.Box box(String constant, String onMap) {
        NotesEdit.Box[] box = new NotesEdit.Box[1];
        interact(() -> box[0] = notes.of(constant, onMap));
        return box[0];
    }

    private void type(NotesEdit.Box box, String text) {
        interact(() -> box.area().setText(text));
    }

    @Test
    void whatIsTypedStaysWhileAnotherScreenIsShown() {
        type(box("HOME", "plain"), "plain, and a timer");
        assertEquals("sells", box("SHOP", "sells").area().getText());
        type(box("SHOP", "sells"), "sells gems");

        assertEquals("plain, and a timer", box("HOME", "plain").area().getText());
        assertEquals("", box("HOME", "plain").told(), "nothing changed under it");
        assertEquals("sells gems", box("SHOP", "sells").area().getText());
    }

    @Test
    void aBoxNotTypedInTakesTheNewerNotes() {
        box("HOME", "plain");
        assertEquals("newer", box("HOME", "newer").area().getText());
        box("SHOP", "sells");
        assertEquals("newest", box("HOME", "newest").area().getText());
        assertEquals("", box("HOME", "newest").told());
    }

    @Test
    void notesChangedUnderWhatIsTypedAreToldUntilTakenOrSaved() {
        type(box("HOME", "plain"), "mine");
        NotesEdit.Box box = box("HOME", "theirs");
        assertEquals("mine", box.area().getText());
        assertTrue(box.told().contains("theirs"), box.told());
        assertTrue(box("HOME", "theirs").told().contains("theirs"), "still told at the next redraw");

        assertEquals("", box("HOME", "mine").told(), "saved: the map holds what is typed");
        assertEquals("later", box("HOME", "later").area().getText(), "and newer notes are taken again");
    }

    @Test
    void theirsCanBeTaken() {
        type(box("HOME", "plain"), "mine");
        NotesEdit.Box box = box("HOME", "theirs");
        interact(box::takeTheirs);
        assertEquals("theirs", box.area().getText());
        assertEquals("", box.told());
    }

    @Test
    void notesRemovedUnderWhatIsTypedAreTold() {
        type(box("HOME", "plain"), "mine");
        assertTrue(box("HOME", "").told().contains("removed"));
    }

    @Test
    void whatIsTypedGoesWithARenamedScreen() {
        interact(() -> notes.screens(Map.of("HOME", "plain", "SHOP", "sells")));
        type(box("HOME", "plain"), "mine");
        interact(() -> notes.screens(Map.of("LOBBY", "plain", "SHOP", "sells")));
        assertEquals("mine", box("LOBBY", "plain").area().getText());
        assertEquals("", box("LOBBY", "plain").told());
    }

    @Test
    void aDeletedScreensTextIsNotALaterOnesOfTheSameName() {
        interact(() -> notes.screens(Map.of("HOME", "", "SHOP", "sells")));
        type(box("HOME", ""), "mine");
        interact(() -> notes.screens(Map.of()));
        assertEquals("mine", box("HOME", "").area().getText(), "a map not read yet drops nothing");
        interact(() -> notes.screens(Map.of("SHOP", "sells")));
        interact(() -> notes.screens(Map.of("HOME", "", "SHOP", "sells")));
        assertEquals("", box("HOME", "").area().getText());
    }

    /** The map keeps notes without the blanks around them. */
    @Test
    void aSaveThatDropsTheBlanksAroundIsASave() {
        type(box("HOME", "plain"), "mine\n");
        assertEquals("", box("HOME", "mine").told());
        assertEquals("later", box("HOME", "later").area().getText());
    }

    /** A save that was refused leaves the map as it was. */
    @Test
    void whatIsTypedStaysWhenTheMapStaysAsItWas() {
        type(box("HOME", "plain"), "mine");
        assertEquals("mine", box("HOME", "plain").area().getText());
        assertEquals("mine", box("HOME", "plain").area().getText());
    }
}
