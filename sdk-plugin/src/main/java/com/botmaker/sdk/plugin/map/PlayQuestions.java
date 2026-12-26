// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * What stands beside a game played: the questions a press leaves, filled in with what was read from the game, then the
 * screens found so far. Shows only; {@link PlayBoard} decides what is asked and what an answer writes.
 */
final class PlayQuestions {

    private static final double WIDTH = 280;
    /** The pressed button is shown at most this high. */
    private static final double BUTTON_HEIGHT = 70;
    static final String IDLE = "Click the picture to play. Boxes are on the map already.";
    static final String READ = "Read from the game. Change it if it is wrong.";
    static final String UNREAD = "It could not be read. Type it.";

    /**
     * What a card asks.
     *
     * @param heading what happened
     * @param screen  the screen's name as read, empty when it was not; null to ask no screen
     * @param over    whether that screen is a window over the one before; null to ask nothing of it
     * @param button  the button's name as read, empty when it was not; null to ask no button
     * @param note    what else is needed or was refused; null for nothing
     * @param actions the buttons under it, the one that keeps first
     */
    record Card(String heading, String screen, Over over, String button, Image picture, Rectangle2D box, String note,
                List<Button> actions) {
    }

    /** Whether a new screen opened over {@code screen}, by its name, {@code ticked} the answer so far. */
    record Over(String screen, boolean ticked) {
    }

    private final CheckBox over = new CheckBox();
    private final TextField screen = field("its name, as the game shows it");
    private final TextField button = field("a short name");
    private final VBox card = new VBox(8);
    private final Button allCut = new Button("✓ Done with this screen");
    private final VBox doneRow = new VBox(4, new Label("Pressed everything here?"), allCut);
    private final VBox found = new VBox(4);
    private final ScrollPane root;

    /** @param below what stands between the question and the screens found */
    PlayQuestions(Runnable keep, Runnable done, Node below) {
        screen.setOnAction(e -> keep.run());
        button.setOnAction(e -> keep.run());
        allCut.setOnAction(e -> done.run());
        over.setTooltip(new Tooltip(MapGuide.PLAY_OVER));
        over.setWrapText(true);
        over.setMinHeight(Region.USE_PREF_SIZE);
        doneRow.managedProperty().bind(doneRow.visibleProperty());
        VBox content = new VBox(14, card, doneRow, below, found);
        content.setPadding(new Insets(10));
        content.getStyleClass().add("screen-panel");
        root = new ScrollPane(content);
        root.setFitToWidth(true);
        root.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        root.setPrefWidth(WIDTH);
        root.setMinWidth(WIDTH);
        root.getStyleClass().add("screen-panel-scroller");
        idle(IDLE);
    }

    Node node() {
        return root;
    }

    /** Nothing asked: {@code said} instead, with {@code offered} under it. */
    void idle(String said, Button... offered) {
        card.getChildren().setAll(text(said));
        if (offered.length > 0) card.getChildren().add(row(List.of(offered)));
    }

    void ask(Card asked) {
        List<Node> shown = new ArrayList<>();
        Label heading = text(asked.heading());
        heading.getStyleClass().add("screen-panel-name");
        shown.add(heading);
        if (asked.screen() != null) question(shown, "What is this screen called?", screen, asked.screen());
        if (asked.over() != null) {
            over.setText("Did it open over " + asked.over().screen() + "?");
            over.setSelected(asked.over().ticked());
            shown.add(over);
        }
        if (asked.button() != null) question(shown, "What is this button called?", button, asked.button());
        if (asked.picture() != null) {
            ImageView view = new ImageView(asked.picture());
            view.setViewport(asked.box());
            view.setPreserveRatio(true);
            // Never drawn bigger than it is: a small icon enlarged is a blur.
            view.setFitWidth(Math.min(WIDTH - 40, asked.box().getWidth()));
            view.setFitHeight(Math.min(BUTTON_HEIGHT, asked.box().getHeight()));
            shown.add(view);
        }
        if (asked.note() != null) {
            Label note = text(asked.note());
            note.getStyleClass().add("screen-board-news");
            shown.add(note);
        }
        shown.add(row(asked.actions()));
        card.getChildren().setAll(shown);
        TextField first = asked.screen() != null && asked.screen().isEmpty() ? screen
                : asked.button() != null && asked.button().isEmpty() ? button : null;
        if (first != null) first.requestFocus();
    }

    private static void question(List<Node> shown, String asked, TextField field, String read) {
        field.setText(read);
        Label hint = text(read.isEmpty() ? UNREAD : READ);
        hint.getStyleClass().add("screen-panel-notes");
        shown.addAll(List.of(new Label(asked), field, hint));
    }

    /** What the screen's field holds, on one line. */
    String screen() {
        return screen.getText().strip();
    }

    /** Whether the screen is said to be a window over the one before. */
    boolean over() {
        return over.isSelected();
    }

    String button() {
        return button.getText().strip();
    }

    /** The screens found, {@code here} the one the game shows (null: none of them), which may be said done. */
    void found(List<String> screens, String here) {
        found.getChildren().setAll(new Label("Your map: " + screens.size() + (screens.size() == 1 ? " screen"
                : " screens")));
        for (String name : screens) found.getChildren().add(text((name.equals(here) ? "● " : "   ") + name));
        doneRow.setVisible(here != null);
    }

    private static TextField field(String prompt) {
        TextField field = new TextField();
        field.setPromptText(prompt);
        return field;
    }

    private static FlowPane row(List<Button> actions) {
        FlowPane row = new FlowPane(8, 6);
        row.getChildren().setAll(actions);
        return row;
    }

    private static Label text(String said) {
        Label label = new Label(said);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }
}
