// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The screen panel's notes boxes, one for each screen whose notes are being typed: what is typed stays over redraws and
 * while other screens are shown, until the map holds it. Kept while the panel stands; FX thread only.
 */
final class NotesEdit {

    private final Map<String, Box> boxes = new HashMap<>();
    /** The map's screens, as last told. */
    private Set<String> screens = Set.of();

    /**
     * The map's screens are {@code notes}' keys now, each with its notes: what is typed for a renamed one goes with it,
     * and a deleted one's is dropped, so a later screen of that name starts from its own. An empty map is one that did
     * not read yet: nothing is dropped for it.
     */
    void screens(Map<String, String> notes) {
        if (notes.isEmpty()) return;
        Set<String> gone = new HashSet<>(screens);
        gone.removeAll(notes.keySet());
        Set<String> come = new HashSet<>(notes.keySet());
        come.removeAll(screens);
        if (gone.size() == 1 && come.size() == 1) {
            String renamed = come.iterator().next();
            Box box = boxes.get(gone.iterator().next());
            // Another screen's notes: one deleted and one added, not a rename.
            if (box != null && Box.same(box.now, notes.get(renamed))) boxes.put(renamed, box);
        }
        boxes.keySet().retainAll(notes.keySet());
        boxes.forEach((constant, box) -> box.read(notes.get(constant)));
        screens = Set.copyOf(notes.keySet());
    }

    /** {@code constant}'s box, told that the map's notes for it are {@code notes} now. */
    Box of(String constant, String notes) {
        // A box nobody typed in holds nothing the map does not.
        boxes.entrySet().removeIf(e -> !e.getKey().equals(constant) && !e.getValue().typed());
        Box box = boxes.computeIfAbsent(constant, c -> new Box(notes));
        box.read(notes);
        return box;
    }

    /** One screen's notes as edited, and the line that says when the map's changed meanwhile. */
    static final class Box {

        private final TextArea area = new TextArea();
        private final Label told = new Label();
        private final VBox changed;
        /** The map's notes the text was begun from, and those the map holds now. */
        private String from;
        private String now;

        private Box(String notes) {
            area.setWrapText(true);
            area.setPrefRowCount(6);
            area.setPromptText("What this screen spends and earns, its timers, badges and quirks");
            area.getStyleClass().add("screen-panel-notes");
            told.setWrapText(true);
            told.setMinHeight(Region.USE_PREF_SIZE);
            Button take = new Button("Take the map's");
            take.setTooltip(new Tooltip("Drops what you typed for the notes the map holds now"));
            take.setOnAction(e -> takeTheirs());
            changed = new VBox(4, told, take);
            changed.managedProperty().bind(changed.visibleProperty());
            now = notes;
            takeTheirs();
        }

        TextArea area() {
            return area;
        }

        /** The line that says the notes changed, with what takes them; hidden while they did not. */
        VBox changed() {
            return changed;
        }

        /** What {@link #changed} says; empty while it is hidden. */
        String told() {
            return changed.isVisible() ? told.getText() : "";
        }

        /** Whether the box holds what the map did not when it was filled. */
        private boolean typed() {
            return !same(area.getText(), from);
        }

        private void read(String notes) {
            now = notes;
            if (!typed()) {
                if (!from.equals(now)) takeTheirs();
            } else if (same(area.getText(), now)) {
                // Saved: the text stays as it is, the caret with it.
                from = now;
                changed.setVisible(false);
            } else {
                told.setText(now.isBlank() ? "The notes were removed since you began. Save notes puts yours there."
                        : "The notes changed since you began. Save notes puts yours over these:\n" + now);
                changed.setVisible(!same(now, from));
            }
        }

        /** Fills the box with the map's notes, over what is typed. */
        void takeTheirs() {
            from = now;
            area.setText(now);
            changed.setVisible(false);
        }

        /** Whether two notes are the same as the map keeps them: without the blanks around, a line end as the box has it. */
        private static boolean same(String one, String other) {
            return one.replace("\r", "").strip().equals(other.replace("\r", "").strip());
        }
    }
}
