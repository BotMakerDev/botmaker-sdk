// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.plugin.assist.ScreenEdits;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * What the last action answered, under whatever the Screen tab shows, a screen or the game: kept until the next
 * answer or ✕, a refusal in its own colour. Nothing scrolls it out of view.
 */
final class AnswerLine {

    private static final double WHOLE_HEIGHT = 130;
    private static final PseudoClass REFUSED = PseudoClass.getPseudoClass("refused");

    private final Label news = new Label();
    private final HBox row;
    private final ToggleButton details = new ToggleButton("Details");
    /** The whole answer, under {@link #news} while Details is on: scrolled, so it never pushes the picture away. */
    private final Label whole = new Label();
    /** Whether the row's room is kept while nothing is said ({@link #keepRoom}). */
    private final BooleanProperty kept = new SimpleBooleanProperty();
    private final VBox root;

    AnswerLine() {
        news.setWrapText(true);
        news.setMinHeight(Region.USE_PREF_SIZE);
        news.getStyleClass().add("screen-board-news");
        HBox.setHgrow(news, Priority.ALWAYS);
        Button dismiss = new Button("✕");
        dismiss.setTooltip(new Tooltip("Hide this message"));
        dismiss.setOnAction(e -> say(null));
        dismiss.setMinWidth(Region.USE_PREF_SIZE);
        details.setTooltip(new Tooltip("The whole answer, as the assistant reads it"));
        details.setMinWidth(Region.USE_PREF_SIZE);
        details.managedProperty().bind(details.visibleProperty());
        whole.setWrapText(true);
        whole.getStyleClass().add("screen-board-news");
        ScrollPane wholeRow = new ScrollPane(whole);
        wholeRow.setFitToWidth(true);
        wholeRow.setMaxHeight(WHOLE_HEIGHT);
        wholeRow.managedProperty().bind(wholeRow.visibleProperty());
        wholeRow.visibleProperty().bind(details.selectedProperty());
        row = new HBox(8, news, details, dismiss);
        row.setAlignment(Pos.CENTER_LEFT);
        row.managedProperty().bind(row.visibleProperty().or(kept));
        row.setVisible(false);
        root = new VBox(6, row, wholeRow);
        root.setPadding(new Insets(6, 10, 6, 10));
        root.managedProperty().bind(root.visibleProperty());
        root.visibleProperty().bind(row.managedProperty());
    }

    Node node() {
        return root;
    }

    /**
     * {@code kept}: the row's room stays while nothing is said, as when the game is live: a picture that changes size
     * takes the next click beside its button.
     */
    void keepRoom(boolean kept) {
        this.kept.set(kept);
    }

    /** What the last action answered; null or blank hides it. */
    void say(String said) {
        say(said, said);
    }

    /** {@link #say(String)}, {@code full} the whole answer {@code said} was made of: Details shows it. */
    void say(String said, String full) {
        boolean shown = said != null && !said.isBlank();
        news.setText(shown ? said.strip() : "");
        news.pseudoClassStateChanged(REFUSED, shown && refused(full == null ? said : full));
        // Off, it hides the whole answer too, whatever hid the row.
        details.setSelected(false);
        details.setVisible(shown && full != null && !full.strip().equals(said.strip()));
        whole.setText(details.isVisible() ? full.strip() : "");
        row.setVisible(shown);
    }

    /** What it says now; empty for nothing. */
    String said() {
        return news.getText();
    }

    /** Whether {@code said} is a refusal, as the edits and the tools word one. */
    static boolean refused(String said) {
        String s = said.strip();
        return s.contains(ScreenEdits.NOT_WRITTEN) || s.contains(ScreenEdits.WRITTEN_IN_PART)
                || s.startsWith("It failed") || s.contains("Nothing was saved");
    }
}
