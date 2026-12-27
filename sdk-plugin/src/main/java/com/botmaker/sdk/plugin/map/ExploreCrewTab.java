// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.explore.Agent;
import com.botmaker.sdk.internal.explore.AgentSummary;
import com.botmaker.sdk.plugin.assist.WorkerLog;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The <em>Crew</em> tab of the run beside the map: the agent whose chip was clicked, its sessions, time and last line,
 * and its log as its worker writes it, read by {@link CrewSessions}. It follows the newest session, scrolled to its end
 * as it grows, until the user picks an earlier one in the picker. The Explorer and the Coordinator are the run's own
 * code and have no session. FX thread only.
 */
final class ExploreCrewTab {

    private final Label heading = new Label();
    private final ComboBox<CrewSessions.Session> picker = new ComboBox<>();
    private final ListView<WorkerLog.Line> log = new ListView<>();
    private final VBox root;
    /** The crew as last read; empty for a run without one. */
    private List<AgentSummary> crew = List.of();
    /** The sessions the picker holds. */
    private List<CrewSessions.Session> sessions = List.of();
    /** Set while the tab moves the picker itself, so its move is not read as the user's pick. */
    private boolean moving;
    /** See {@link #filled()}. */
    private boolean filled;
    /** Whether the log follows the newest session: until the user picks another. */
    private boolean following = true;
    /** The agent whose log is shown. */
    private Agent chosen = Agent.READER;

    /** Said in the log's place while it is empty. */
    private final Label empty = new Label();

    ExploreCrewTab() {
        heading.setWrapText(true);
        heading.getStyleClass().add("explore-heading");
        picker.setMaxWidth(Double.MAX_VALUE);
        picker.valueProperty().addListener((o, was, is) -> {
            if (moving) return;
            following = is == null || is.equals(sessions.isEmpty() ? null : sessions.getLast());
            showLog();
        });
        log.setCellFactory(list -> new LineCell());
        log.setPlaceholder(empty);
        noLog();
        root = new VBox(6, heading, picker, log);
        VBox.setVgrow(log, Priority.ALWAYS);
        root.setPadding(new Insets(8));
        root.setMinWidth(0);
    }

    Node node() {
        return root;
    }

    /** The agent whose log is shown; the Reader before any is picked. */
    Agent selected() {
        return chosen;
    }

    /** Shows {@code agent}'s log, as its chip's click does. */
    void select(Agent agent) {
        if (agent != chosen) {
            chosen = agent;
            following = true;
            clear();
        }
        heading();
    }

    private void heading() {
        boolean worker = CrewSessions.roleOf(chosen).isPresent();
        String line = crew.stream().filter(summary -> summary.agent() == chosen).findFirst().map(AgentCards::line)
                .orElse(chosen.displayName());
        heading.setText(worker ? line : line + "\nThe run's own code, no session to read: Events has its lines");
        picker.setVisible(worker);
        picker.setManaged(worker);
        noLog();
    }

    /**
     * What an empty log says. A worker's session is counted once its stop is handed to it, a moment before it writes its
     * first line, so its heading may say a session that has no log yet.
     */
    private void noLog() {
        Optional<AgentSummary> shown = crew.stream().filter(summary -> summary.agent() == chosen).findFirst();
        boolean counted = shown.filter(summary -> summary.calls() > 0).isPresent();
        boolean working = shown.filter(summary -> summary.state() == AgentSummary.State.WORKING).isPresent();
        String said = !filled ? "Reading its log…" : !counted ? "No session yet"
                : working ? "Its session has just started" : "Its session wrote nothing";
        picker.setPromptText(said);
        empty.setText(said + (filled && counted && working ? ": nothing written yet" : ""));
    }

    /** The crew's summaries: the heading says the selected agent's. */
    void crew(List<AgentSummary> summaries) {
        crew = List.copyOf(summaries);
        heading();
    }

    /**
     * Whether the log shows the selected agent's sessions as read; false once a pick cleared it, until a read is shown:
     * the next read is then a whole one, as a read with nothing new would leave the log empty.
     */
    boolean filled() {
        return filled;
    }

    /** A new agent picked: its log is empty until its sessions are read. */
    private void clear() {
        sessions(List.of());
        filled = false;
    }

    /** The selected agent's sessions as read now, oldest first. */
    void sessions(List<CrewSessions.Session> now) {
        filled = true;
        CrewSessions.Session picked = picker.getValue();
        sessions = List.copyOf(now);
        moving = true;
        try {
            picker.getItems().setAll(sessions);
            CrewSessions.Session keep = following || picked == null ? null : sessions.stream()
                    .filter(s -> s.stopId().equals(picked.stopId()) && s.number() == picked.number()).findFirst()
                    .orElse(null);
            if (keep == null) following = true;
            picker.setValue(keep != null ? keep : sessions.isEmpty() ? null : sessions.getLast());
        } finally {
            moving = false;
        }
        noLog();
        showLog();
    }

    private void showLog() {
        CrewSessions.Session session = picker.getValue();
        List<WorkerLog.Line> lines = session == null ? List.of() : session.lines();
        if (lines.equals(log.getItems())) return;
        log.getItems().setAll(lines);
        if (following && !lines.isEmpty()) log.scrollTo(lines.size() - 1);
    }

    /** What the heading says of the selected agent. */
    String headingText() {
        return heading.getText();
    }

    /** The log shown, one "Kind: text" line each. */
    List<String> logLines() {
        return log.getItems().stream().map(ExploreCrewTab::text).toList();
    }

    /** What is said in the empty log's place. */
    String emptyText() {
        return empty.getText();
    }

    /** The sessions the picker offers, by their titles. */
    List<String> sessionTitles() {
        return picker.getItems().stream().map(CrewSessions.Session::title).toList();
    }

    static String text(WorkerLog.Line line) {
        return line.kind().displayName() + ": " + line.text();
    }

    /** A log line: its kind, then its text, wrapped. */
    private final class LineCell extends ListCell<WorkerLog.Line> {

        private final Label kind = new Label();
        private final Label text = new Label();
        private final HBox box = new HBox(8, kind, text);
        private PseudoClass kindClass;

        LineCell() {
            kind.getStyleClass().add("explore-log-kind");
            kind.setMinWidth(80);
            text.setWrapText(true);
            text.setMinWidth(0);
            text.maxWidthProperty().bind(log.widthProperty().subtract(120));
            box.setAlignment(Pos.TOP_LEFT);
            box.getStyleClass().add("explore-log-line");
        }

        @Override
        protected void updateItem(WorkerLog.Line line, boolean empty) {
            super.updateItem(line, empty);
            setText(null);
            if (empty || line == null) {
                setGraphic(null);
                return;
            }
            if (kindClass != null) box.pseudoClassStateChanged(kindClass, false);
            kindClass = PseudoClass.getPseudoClass(line.kind().id());
            box.pseudoClassStateChanged(kindClass, true);
            kind.setText(line.kind().displayName());
            text.setText(Objects.requireNonNullElse(line.text(), ""));
            setGraphic(box);
        }
    }
}
