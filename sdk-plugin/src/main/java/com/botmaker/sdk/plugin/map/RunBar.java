// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.Showing;
import com.botmaker.sdk.plugin.run.SdkRuns;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The Map page's second row: what to map and ▶ while no explore run goes, else how long it has run, what it found and
 * ■. It reads the run's journal once a second, off the FX thread and only while it shows, and hands the map what the
 * run makes of its screens ({@link RunStates}).
 */
final class RunBar {

    /** How often the journal is read again. */
    private static final Duration TICK = Duration.seconds(1);

    private final ExploreRuns runs;
    /** Whether a bot is open: with none there is nothing to explore. */
    private final boolean open;
    private final Supplier<ScreenGraph> graph;
    private final Consumer<RunStates> shown;
    private final LongSupplier nowMs;

    private final TextField whatToMap = new TextField();
    private final SplitMenuButton start = new SplitMenuButton();
    private final Label said = new Label();
    private final Button stop = new Button("■ Stop");
    private final HBox row = new HBox(8);
    private final Timeline ticker = new Timeline(new KeyFrame(TICK, e -> tick()));
    private final AutoCloseable runState;
    /** Set while a read runs off the FX thread: one at a time. */
    private final AtomicBoolean reading = new AtomicBoolean();
    private boolean closed;

    /** One read: the journal's run, and what it makes of the map as it was when asked. */
    private record Read(JournalView journal, RunStates states) {}

    /** The row of the bot open in {@code services}, whose map is {@code graph}; {@code shown} is handed each read. */
    RunBar(StudioServices services, Supplier<ScreenGraph> graph, Consumer<RunStates> shown, LongSupplier nowMs) {
        runs = ExploreRuns.of(services);
        open = services.projectDir() != null;
        this.graph = graph;
        this.shown = shown;
        this.nowMs = nowMs;

        whatToMap.setText(runs.lastAsked());
        whatToMap.setPromptText("What to map (empty: everything)");
        whatToMap.setTooltip(new Tooltip(MapGuide.WHAT_TO_MAP));
        whatToMap.setOnAction(e -> runs.start(whatToMap.getText()));
        HBox.setHgrow(whatToMap, Priority.ALWAYS);
        whatToMap.setMaxWidth(420);
        start.setText("▶ " + SdkRuns.KEEP_EXPLORING);
        start.setTooltip(new Tooltip(MapGuide.EXPLORE));
        start.setOnAction(e -> runs.start(whatToMap.getText()));
        MenuItem once = new MenuItem("One pass over the map");
        once.setOnAction(e -> runs.startPass());
        start.getItems().setAll(once);
        start.setMinWidth(Region.USE_PREF_SIZE);
        said.getStyleClass().add("screen-run-said");
        said.setMinWidth(0);
        stop.setTooltip(new Tooltip(MapGuide.STOP_EXPLORING));
        stop.setOnAction(e -> runs.stop());
        stop.setMinWidth(Region.USE_PREF_SIZE);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(6, 10, 6, 10));
        row.getStyleClass().add("screen-map-bar");
        show(false);

        ticker.setCycleCount(Animation.INDEFINITE);
        runState = services.runs().onStateChanged(running -> Platform.runLater(this::tick));
        Showing.of(row).addListener((o, was, is) -> {
            if (is && !closed) {
                ticker.play();
                tick();
            } else {
                ticker.stop();
            }
        });
    }

    Node node() {
        return row;
    }

    /** Nothing is read any more: the window or the project closed. */
    void close() {
        closed = true;
        ticker.stop();
        try {
            runState.close();
        } catch (Exception ignored) {
            // the host has let go of it already
        }
    }

    /** ▶ and its field, or, while an explore run goes, its line and ■. */
    private void show(boolean exploring) {
        if (exploring) {
            if (!row.getChildren().contains(stop)) row.getChildren().setAll(said, stop);
            return;
        }
        if (!row.getChildren().contains(start)) row.getChildren().setAll(whatToMap, start);
        // The bot's own run is stopped where it was started.
        boolean off = !open || runs.running();
        whatToMap.setDisable(off);
        start.setDisable(off);
    }

    /** Reads the run's journal off the FX thread, then shows it and hands the map its states. */
    private void tick() {
        if (closed || !open || !ticker.getStatus().equals(Animation.Status.RUNNING)) return;
        if (!reading.compareAndSet(false, true)) return;
        ScreenGraph map = graph.get();
        Thread.ofVirtual().name("map-run").start(() -> {
            Read read = null;
            try {
                JournalView journal = runs.journal().map(runs::read).orElse(null);
                read = journal == null || !runs.live(journal) ? new Read(null, RunStates.NONE)
                        : new Read(journal, RunStates.at(journal, map));
            } finally {
                Read done = read;
                reading.set(false);
                // A read that failed shows nothing new: the next tick reads again.
                if (done != null) Platform.runLater(() -> shown(done));
            }
        });
    }

    private void shown(Read read) {
        if (closed) return;
        show(read.journal() != null);
        if (read.journal() != null) {
            said.setText(ExploreLines.runLine(read.journal(), read.states(), nowMs.getAsLong(), graph.get()::shown));
        }
        shown.accept(read.states());
    }
}
