// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.explore.Agent;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.plugin.run.RunBoxes;
import com.botmaker.sdk.plugin.run.RunMarks;
import com.botmaker.sdk.plugin.run.SdkRuns;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * What the <em>Run</em> tab beside the map shows of the game and of the run, in two parts: {@link #game}, the game's
 * frame, fitted whole into its box by width and height with its readouts' areas drawn over it, the screen's name and
 * the facts it reads; {@link #events}, the stop the run waits on, pinned, and the feed, newest first. FX thread only.
 */
final class ExploreRunTab {

    private static final PseudoClass SHOWN = PseudoClass.getPseudoClass("shown");
    /** The ring a click leaves, in view pixels. */
    private static final double CLICK_RADIUS = 10;

    private final FramePane frame = new FramePane();
    /** One chip per live run of the bot; hidden while none goes. */
    private final FlowPane runChips = new FlowPane(6, 4);
    /** Why the live frame shows nothing, or that its run ended; hidden while it shows. */
    private final Label liveNote = new Label();
    private final Label screenName = new Label();
    private final VBox facts = new VBox(2);
    private final Label pinnedStop = new Label();
    private final Label pinnedClaude = new Label();
    private final VBox pinned = new VBox(2, pinnedStop, pinnedClaude);
    private final ListView<ExploreLines.FeedRow> feed = new ListView<>();
    private final Thumbnails thumbnails;
    private final VBox game;
    private final VBox events;

    ExploreRunTab(Thumbnails thumbnails) {
        this.thumbnails = thumbnails;
        screenName.getStyleClass().add("explore-screen");
        VBox.setVgrow(frame, Priority.ALWAYS);
        liveNote.getStyleClass().add("explore-live-note");
        liveNote.setWrapText(true);
        note("");
        chips(List.of(), id -> { });
        game = new VBox(6, runChips, frame, liveNote, screenName, facts);
        game.setPadding(new Insets(8));
        game.setMinWidth(0);

        pinned.getStyleClass().add("explore-pinned");
        pinned.setPadding(new Insets(6));
        pinnedStop.setWrapText(true);
        pinnedClaude.setWrapText(true);
        pinnedClaude.getStyleClass().add("explore-claude");
        feed.setPlaceholder(new Label("Nothing yet: ▶ " + SdkRuns.KEEP_EXPLORING
                + " explores the game, and what it finds shows here."));
        feed.setCellFactory(list -> new FeedCell());
        events = new VBox(6, pinned, feed);
        VBox.setVgrow(feed, Priority.ALWAYS);
        events.setPadding(new Insets(8));
        events.setMinWidth(0);
        show(new JournalView(List.of(), List.of(), List.of()), false, true);
    }

    /** The live runs' chips, the game's frame, its screen and its facts. */
    Node game() {
        return game;
    }

    /** The stop pinned and the feed. */
    Node events() {
        return events;
    }

    /** The scale that fits a {@code width}×{@code height} frame whole into a {@code boxWidth}×{@code boxHeight} box. */
    static double fit(double width, double height, double boxWidth, double boxHeight) {
        if (width <= 0 || height <= 0 || boxWidth <= 0 || boxHeight <= 0) return 0;
        return Math.min(boxWidth / width, boxHeight / height);
    }

    /** Draws {@code image}, with {@code areas} (in its pixels) over it. */
    void frame(Image image, Map<String, Rect> areas) {
        frame.show(image, areas);
    }

    /** The live runs' chips, {@code pick} told the run id of the one clicked; none hides the row. */
    void chips(List<RunChips.Chip> chips, Consumer<String> pick) {
        runChips.setVisible(!chips.isEmpty());
        runChips.setManaged(!chips.isEmpty());
        List<String> texts = chips.stream().map(c -> c.text() + (c.shown() ? "*" : "")).toList();
        if (texts.equals(chipTexts())) return;
        runChips.getChildren().setAll(chips.stream().map(chip -> {
            Button button = new Button(chip.text());
            button.setMnemonicParsing(false); // a device's name keeps its _ (BotMaker_android-34_v2_fast)
            button.getStyleClass().setAll("explore-run-chip");
            button.pseudoClassStateChanged(SHOWN, chip.shown());
            button.setTooltip(new Tooltip("Run " + chip.runId() + ": shows its game live, with what it finds and clicks."));
            button.setOnAction(e -> pick.accept(chip.runId()));
            return (Node) button;
        }).toList());
    }

    /** The live runs' chips as shown, their texts; the shown one ends in {@code *}. */
    List<String> chipTexts() {
        return runChips.getChildren().stream()
                .map(n -> ((Button) n).getText() + (n.getPseudoClassStates().contains(SHOWN) ? "*" : "")).toList();
    }

    /** Why the live frame shows nothing, or that its run ended; empty hides it. */
    void note(String text) {
        boolean any = text != null && !text.isEmpty();
        liveNote.setText(any ? text : "");
        liveNote.setVisible(any);
        liveNote.setManaged(any);
    }

    /** The note shown under the frame, or empty. */
    String noteText() {
        return liveNote.isVisible() ? liveNote.getText() : "";
    }

    /** The watched run's marks, in the frame's pixels, drawn over it. */
    void marks(List<RunBoxes.Box> boxes) {
        frame.marks(boxes);
    }

    /** The areas drawn over the frame, which stays as last seen. */
    void areas(Map<String, Rect> areas) {
        frame.show(frame.image.getImage(), areas);
    }

    /** The scale the frame is drawn at now; 0 while none is. */
    double frameScale() {
        return frame.scale;
    }

    /** {@code read} drawn: the stop pinned while {@code live}, and the feed when {@code changed}. */
    void show(JournalView read, boolean live, boolean changed) {
        Optional<Stop> open = live ? read.open() : Optional.empty();
        pinned.setVisible(open.isPresent());
        pinned.setManaged(open.isPresent());
        open.ifPresent(waiting -> {
            pinnedStop.setText(ExploreLines.pinnedLine(waiting));
            pinnedClaude.setText(ExploreLines.claudeSince(read, waiting).map(call -> "Claude: " + call)
                    .orElse("Claude: not on it yet"));
        });
        if (!changed) return;
        List<ExploreLines.FeedRow> rows = ExploreLines.feedRows(read);
        if (!rows.equals(feed.getItems())) feed.getItems().setAll(rows);
    }

    /** The screen the frame shows, and the facts it reads. */
    void screen(String on, List<String> factLines) {
        screenName.setText(on == null ? "No screen of the map" : on);
        List<String> shown = facts.getChildren().stream().map(n -> ((Label) n).getText()).toList();
        if (!factLines.equals(shown)) facts.getChildren().setAll(factLines.stream().map(Label::new).toList());
    }

    /** The feed shown, newest first. */
    List<ExploreLines.FeedRow> feedRows() {
        return List.copyOf(feed.getItems());
    }

    /** The stop pinned and what Claude did last, one line each; empty while nothing is pinned. */
    List<String> pinnedLines() {
        return pinned.isVisible() ? List.of(pinnedStop.getText(), pinnedClaude.getText()) : List.of();
    }

    /**
     * The game's frame, fitted whole into whatever box its column gives it, keeping its ratio (Review Focus 5): a tall
     * phone frame by its height, a wide one by its width. It asks for no size of its own, so a large frame never
     * pushes the column wider.
     */
    private static final class FramePane extends Region {

        private final ImageView image = new ImageView();
        private final Pane boxes = new Pane();
        /** The watched run's marks, redrawn whenever they are set: they fade, so each set differs. */
        private final Pane marks = new Pane();
        private List<RunBoxes.Box> marked = List.of();
        private Map<String, Rect> areas = Map.of();
        private double scale;
        /** The areas and scale they were last drawn for, so a layout pass draws them again only when one moved. */
        private Map<String, Rect> drawnAreas;
        private double drawnScale = -1;

        FramePane() {
            image.setPreserveRatio(true);
            image.setSmooth(true);
            boxes.setMouseTransparent(true);
            boxes.setManaged(false);
            marks.setMouseTransparent(true);
            marks.setManaged(false);
            image.setManaged(false);
            getChildren().addAll(image, boxes, marks);
            setMinSize(0, 0);
        }

        void show(Image frame, Map<String, Rect> areas) {
            image.setImage(frame);
            this.areas = areas;
            requestLayout();
        }

        void marks(List<RunBoxes.Box> boxes) {
            if (boxes.isEmpty() && marked.isEmpty()) return;
            marked = boxes;
            drawMarks();
        }

        private void drawMarks() {
            marks.getChildren().clear();
            if (scale == 0) return;
            marks.relocate(0, 0);
            for (RunBoxes.Box box : marked) {
                if (box.kind() == RunMarks.Kind.CLICK) {
                    Circle ring = new Circle(box.x() * scale, box.y() * scale, CLICK_RADIUS);
                    ring.getStyleClass().add("explore-live-click");
                    ring.setOpacity(box.opacity());
                    marks.getChildren().add(ring);
                    continue;
                }
                if (box.kind() == RunMarks.Kind.SWIPE) {
                    Line swipe = new Line(box.x() * scale, box.y() * scale, (box.x() + box.width()) * scale,
                            (box.y() + box.height()) * scale);
                    swipe.getStyleClass().add("explore-live-swipe");
                    swipe.setOpacity(box.opacity());
                    marks.getChildren().add(swipe);
                    continue;
                }
                if (box.kind() == RunMarks.Kind.READ) {
                    Rectangle read = new Rectangle(box.x() * scale, box.y() * scale, box.width() * scale,
                            box.height() * scale);
                    read.getStyleClass().add("explore-live-read");
                    read.setOpacity(box.opacity());
                    marks.getChildren().add(read);
                    continue;
                }
                Rectangle found = new Rectangle(box.x() * scale, box.y() * scale, box.width() * scale,
                        box.height() * scale);
                found.getStyleClass().add("explore-live-found");
                found.setOpacity(box.opacity());
                Label label = new Label(box.label());
                label.getStyleClass().add("explore-live-found-label");
                label.setManaged(false);
                label.setOpacity(box.opacity());
                marks.getChildren().addAll(found, label);
                label.applyCss();
                label.autosize();
                double above = box.y() * scale - label.getHeight();
                label.relocate(box.x() * scale, above >= 0 ? above : (box.y() + box.height()) * scale);
            }
        }

        @Override
        protected double computePrefWidth(double height) {
            return 240;
        }

        @Override
        protected double computePrefHeight(double width) {
            return 240;
        }

        @Override
        protected void layoutChildren() {
            Image frame = image.getImage();
            scale = frame == null ? 0 : fit(frame.getWidth(), frame.getHeight(), getWidth(), getHeight());
            if (scale == 0) {
                image.setVisible(false);
                boxes.getChildren().clear();
                marks.getChildren().clear();
                drawnScale = -1;
                return;
            }
            image.setVisible(true);
            image.setFitWidth(frame.getWidth() * scale);
            image.setFitHeight(frame.getHeight() * scale);
            image.relocate(0, 0);
            boxes.relocate(0, 0);
            if (scale != drawnScale || !areas.equals(drawnAreas)) {
                boxes.getChildren().clear();
                FrameBoxes.areas(boxes, areas, scale);
                drawMarks();
                drawnScale = scale;
                drawnAreas = areas;
            }
        }
    }

    /** A feed row: the agent's chip, a thumbnail of the frame its record names, and its line. */
    private final class FeedCell extends ListCell<ExploreLines.FeedRow> {

        private static final double THUMB_WIDTH = 48;

        private final Label chip = new Label();
        private final ImageView thumb = new ImageView();
        private final Label text = new Label();
        private final HBox box = new HBox(6, chip, thumb, text);

        FeedCell() {
            chip.getStyleClass().add("explore-chip");
            thumb.setPreserveRatio(true);
            thumb.setFitWidth(THUMB_WIDTH);
            text.setMinWidth(0);
            box.setAlignment(Pos.CENTER_LEFT);
        }

        @Override
        protected void updateItem(ExploreLines.FeedRow row, boolean empty) {
            super.updateItem(row, empty);
            if (empty || row == null) {
                setGraphic(null);
                setText(null);
                return;
            }
            boolean named = row.agent() != Agent.UNKNOWN;
            chip.setText(named ? row.agent().displayName() : "");
            chip.setVisible(named);
            chip.setManaged(named);
            Image image = thumbnails.of(row.frame(), THUMB_WIDTH).orElse(null);
            thumb.setImage(image);
            thumb.setVisible(image != null);
            thumb.setManaged(image != null);
            text.setText(row.text());
            setText(null);
            setGraphic(box);
        }
    }
}
