// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.TraceLine;
import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.internal.plan.PlanValues;
import com.botmaker.sdk.internal.plan.Round.Block;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.plan.Round.Why;
import com.botmaker.sdk.plugin.Showing;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.plan.GoalsRead.Section;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Card;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Mark;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Row;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Way;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.MouseButton;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import javax.lang.model.SourceVersion;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;

/**
 * The Goals tab beside the map: the bot's goals, plan by plan and in the order a run takes them, each opening to the
 * buttons that do it, in the order {@link com.botmaker.sdk.internal.plan.Planner#round} would try them. A press on a
 * button shows its way on the map itself, from where the game is while that is known, else from the map's first
 * screen; a double press opens its screen. A goal goes to another group of its plan, and a button before another or
 * first or last, by its ⋮ or by a drag. During a run the button it is on is marked.
 * What it shows is a {@link GoalsRead}, so nothing here runs the game. FX thread only.
 */
public final class GoalsPanel {

    /** What the panel asks of the map it stands beside. */
    public interface OnMap {

        /** Shows {@code way}, or that there is none, until something else is picked on the map; null shows no way. */
        void way(Way way);

        /** Opens the screen {@code constant}. */
        void open(String constant);
    }

    private static final String SHEET = Objects.requireNonNull(GoalsPanel.class.getResource("goals.css"))
            .toExternalForm();
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass RUNNING = PseudoClass.getPseudoClass("running");
    private static final PseudoClass OFF = PseudoClass.getPseudoClass("off");
    private static final PseudoClass TARGET = PseudoClass.getPseudoClass("target");
    private static final PseudoClass MET = PseudoClass.getPseudoClass("met");
    /** What a dragged goal carries before {@code PLAN.GOAL}; a dragged button carries {@code SCREEN.field}. */
    private static final String GOAL_DRAG = "goal:";
    static final String NOW = "being done now";

    private final StudioServices services;
    private final OnMap map;
    private final VBox root = new VBox();
    private final Label said = new Label();
    private final Label warnings = new Label();
    /** Whose done-records are shown, and what was done before accounts were told apart. */
    private final VBox account = new VBox(4);
    private final VBox list = new VBox(6);
    private final ChoiceBox<RunParameter> factPick = new ChoiceBox<>();
    private final ChoiceBox<PlanEdits.Shortcut> needPick = new ChoiceBox<>();
    private final TextField limitText = new TextField();
    private final TextField planName = new TextField();
    private final ChoiceBox<String> planGoal = new ChoiceBox<>();
    private final Button addPlan = new Button("+ Plan");
    /** Around {@link #addPlan}: a disabled button shows no tooltip, so the one saying why it waits is on this. */
    private final StackPane addPlanBox = new StackPane(addPlan);
    private final Tooltip addPlanTip = new Tooltip();
    private final List<AutoCloseable> subscriptions = new ArrayList<>();
    /** Held: the binding behind it is let go of once nothing names it. */
    private final ObservableValue<Boolean> showing;
    /** What the last read found, and what is drawn of it. */
    private GoalsRead last = GoalsRead.none("");
    private final List<GoalLine> goals = new ArrayList<>();
    /** The goals opened to their buttons; null until a read drew some, which opens the first. */
    private Set<Place> open;
    /** The button whose way the map shows; null for none. */
    private Picked picked;
    /** The action the run is on, {@code SCREEN.field}; null for none. */
    private String running;
    /** The screen the game is on, while that is known. */
    private String here;
    /** Each read asked, counted: one that another overtook draws nothing. */
    private long reads;

    /** A goal where it is listed: under a plan, or, when it is null, among those of no plan. */
    private record Place(String plan, String goal) {}

    /** The button {@code action}, {@code SCREEN.field}, of the goal at {@code place}. */
    private record Picked(Place place, String action) {}

    /** A goal drawn: its box, its state's label and the words for it, and its buttons while it is open. */
    private record GoalLine(Place place, Node box, Label state, String standing, List<String> actions,
                            List<ButtonLine> buttons) {}

    /** A button drawn, with the label that says its way. */
    private record ButtonLine(Section section, Row row, Picked picked, Button line, Label way) {}

    /** The panel over {@code map}, following the bot's runs until {@link #close}; it reads each time it is shown. */
    public GoalsPanel(StudioServices services, OnMap map) {
        this.services = services;
        this.map = map;
        root.getStylesheets().add(SHEET);
        root.getStyleClass().add("goals-panel");
        Label note = small("A goal is something the bot must make true. A plan says which goals one run works on.");
        said.getStyleClass().add("goals-refused");
        said.setWrapText(true);
        warnings.getStyleClass().add("goals-warnings");
        warnings.setWrapText(true);
        tell(said, null);
        tell(warnings, null);
        Button again = new Button("⟳ Read again");
        again.setOnAction(e -> read());
        VBox all = new VBox(note, said, warnings, account, list, adding(), again);
        all.getStyleClass().add("goals-list");
        ScrollPane scroll = new ScrollPane(all);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        root.getChildren().add(scroll);
        subscriptions.add(services.runs().onTrace(this::traced));
        subscriptions.add(services.runs().onStateChanged(on -> Platform.runLater(() -> runningOn(null))));
        showing = Showing.of(root);
        showing.addListener((o, was, is) -> {
            if (is) read();
        });
    }

    public Node node() {
        return root;
    }

    /** Stops following the bot's runs. */
    public void close() {
        reads++;
        for (AutoCloseable each : subscriptions) {
            try {
                each.close();
            } catch (Exception ignored) {
                // a handle that fails to close leaves a listener feeding a panel nobody shows
            }
        }
        subscriptions.clear();
    }

    /** The bot changed: read again now if the panel can be seen, else when it is shown. */
    public void changed() {
        if (showing.getValue()) read();
    }

    /** The game is on the screen {@code constant}, null when that is not known: every way starts there. */
    public void at(String constant) {
        if (Objects.equals(here, constant)) return;
        here = constant;
        for (ButtonLine each : buttons()) each.way().setText(wayWords(each));
        pickedLine().ifPresent(line -> map.way(way(line)));
    }

    /** Something else was picked on the map, which shows no goal's way any more. */
    public void unpick() {
        picked = null;
        markPicked();
    }

    /**
     * The tiers of the bot's first plan that reads, as they stand now; empty when none reads. Reads the bot: call it
     * off the JavaFX thread.
     */
    public static Optional<PlanViewModel> planNow(StudioServices services) {
        return GoalsRead.of(services).sections().stream().filter(section -> section.plan() != null).findFirst()
                .map(Section::view).filter(GoalsViewModel::planned)
                .map(view -> PlanViewModel.of(view, ZoneId.systemDefault()));
    }

    /** Reads the plans, the goals and the map off the FX thread, then draws them. */
    private void read() {
        read(null);
    }

    /** {@link #read()}, then {@code after}, a write's refusal, shown over what the read says; null for none. */
    private void read(String after) {
        long asked = ++reads;
        CompletableFuture.supplyAsync(() -> GoalsRead.of(services)).whenComplete((read, failed) ->
                Platform.runLater(() -> {
                    if (asked != reads) return;
                    if (failed != null) {
                        tell(said, "The bot could not be read: " + failed.getMessage());
                        return;
                    }
                    draw(read);
                    if (after != null) tell(said, after);
                }));
    }

    void draw(GoalsRead read) {
        last = read;
        tell(said, read.refused());
        tell(warnings, read.warnings().isEmpty() ? null
                : String.join("\n", read.warnings().stream().map(w -> "⚠ " + w).toList()));
        drawAccount(read.account());
        offerFacts(read.facts());
        offerGoals(read.readGoals());
        addPlan.setDisable(read.planWaits() != null);
        addPlanTip.setText(read.planWaits() != null ? read.planWaits() : PlanEdits.PLAN_HELP);
        if (open == null) {
            read.sections().stream().filter(section -> !section.cards().isEmpty()).findFirst()
                    .ifPresent(section -> open = new HashSet<>(Set.of(
                            new Place(section.plan(), section.cards().getFirst().name()))));
        }
        drawList();
        if (picked == null) return;
        // The map or the plan may have changed under the way shown; its button may be gone.
        pickedLine().ifPresentOrElse(line -> map.way(way(line)), () -> {
            picked = null;
            map.way(null);
        });
    }

    /**
     * Whose records tell what is done, and each action an older record holds back for good, with what frees it for this
     * account ({@link GoalsRead.Account#before}). Nothing for a bot set to no account.
     */
    private void drawAccount(GoalsRead.Account now) {
        account.getChildren().clear();
        account.setManaged(now != null);
        account.setVisible(now != null);
        if (now == null) return;
        account.getChildren().add(small("What is done is shown for " + now.who().shown() + "."));
        for (Step step : now.before()) {
            String action = step.screen() + "." + step.field();
            Label told = small(action + ": done before accounts were told apart");
            Button free = new Button("Not done on this account");
            free.setTooltip(new Tooltip("The next run does it for " + now.who().shown()
                    + ". It stays done for the other accounts of this device."));
            free.setMinWidth(Region.USE_PREF_SIZE);
            free.setOnAction(e -> {
                free.setDisable(true);
                CompletableFuture.supplyAsync(() -> PlanWrites.notDone(services, now.whose(), step.key()))
                        .exceptionally(failed -> Optional.of("It could not be written: " + failed.getMessage()))
                        .thenAccept(refused -> Platform.runLater(() -> read(refused.orElse(null))));
            });
            HBox line = new HBox(8, grow(told), free);
            line.getStyleClass().add("goals-before");
            account.getChildren().add(line);
        }
    }

    // ---- the list ----------------------------------------------------------------------------------------------

    private void drawList() {
        goals.clear();
        list.getChildren().clear();
        for (Section section : last.sections()) {
            Label heading = new Label(section.plan() == null ? "In no plan" : "Plan: " + words(section.plan()));
            heading.getStyleClass().add("goals-heading");
            if (section.plan() != null) heading.setTooltip(new Tooltip("Plans." + section.plan()));
            list.getChildren().add(heading);
            int groups = groups(section);
            int group = -1;
            for (Card card : section.cards()) {
                if (groups > 1 && card.tier() != group) {
                    group = card.tier();
                    list.getChildren().add(groupHeading(section.plan(), group, groups));
                }
                list.getChildren().add(goal(section, card, groups));
            }
            if (section.cards().isEmpty()) list.getChildren().add(small("It has no goal."));
        }
        markPicked();
        markRunning();
    }

    /** How many groups the plan of {@code section} has; 0 for the goals of no plan. */
    private static int groups(Section section) {
        return section.cards().stream().mapToInt(card -> card.tier() + 1).max().orElse(0);
    }

    /** What a run makes of the goals of the group {@code group} of {@code groups}, most important first. */
    static String groupWords(int group, int groups) {
        if (group == 0) return "Do these first";
        return group == groups - 1 && groups > 2 ? "When nothing else is left"
                : "Then, once those are met or waiting";
    }

    /** The heading a goal of the same plan is dropped on to go into its group. */
    private Node groupHeading(String plan, int group, int groups) {
        Label heading = new Label(groupWords(group, groups));
        heading.getStyleClass().add("goals-group");
        heading.setMaxWidth(Double.MAX_VALUE);
        accept(heading, dragged -> dragged.startsWith(GOAL_DRAG + plan + "."), dragged ->
                move(plan, dragged.substring((GOAL_DRAG + plan + ".").length()), group, false));
        return heading;
    }

    private Node goal(Section section, Card card, int groups) {
        Place place = new Place(section.plan(), card.name());
        boolean opened = open != null && open.contains(place);
        Label name = new Label((opened ? "▾  " : "▸  ") + words(card.name()));
        name.getStyleClass().addAll("goals-name", "goals-goal-name");
        PlanViewModel.Chip chip = PlanViewModel.chip(card, ZoneId.systemDefault());
        Label state = new Label(chip.said());
        state.getStyleClass().add("goals-state");
        state.setMinWidth(Region.USE_PREF_SIZE);
        state.pseudoClassStateChanged(MET, chip.state() == PlanViewModel.State.MET);
        state.pseudoClassStateChanged(OFF, chip.state() == PlanViewModel.State.NOT_NOW
                || chip.state() == PlanViewModel.State.UNKNOWN);
        String more = chip.said().equals(card.state()) ? card.fill() : card.fill() + "\n" + card.state();
        Button line = line(new HBox(8, grow(name), state), small(more));
        line.getStyleClass().add("goals-head");
        line.setTooltip(new Tooltip("Goals." + card.name() + ", " + card.where()));
        line.setOnAction(e -> toggle(place));
        List<MenuItem> moves = moves(section, card, groups);
        VBox box = new VBox(moves.isEmpty() ? line : new HBox(grow(line), menu(moves)));
        box.getStyleClass().add("goals-goal");
        if (!moves.isEmpty()) drags(line, GOAL_DRAG + section.plan() + "." + card.name());
        List<ButtonLine> buttons = new ArrayList<>();
        if (opened) {
            for (int i = 0; i < card.rows().size(); i++) {
                box.getChildren().add(button(section, card, place, i, buttons));
            }
            if (card.rows().isEmpty()) {
                Label none = small(!section.view().ranked() || card.goal() == null
                        ? "Which buttons do it is not worked out."
                        : "No button does it yet: give one .serves(Goals." + card.name() + ") in Screens.java.");
                none.setStyle("-fx-padding: 0 9 8 9;");
                box.getChildren().add(none);
            }
        }
        goals.add(new GoalLine(place, box, state, chip.said(), card.rows().stream().map(Row::name).toList(), buttons));
        return box;
    }

    /** The {@code i}th button that does {@code card}'s goal, added to {@code drawn}. */
    private Node button(Section section, Card card, Place place, int i, List<ButtonLine> drawn) {
        Row row = card.rows().get(i);
        Label number = new Label(String.valueOf(i + 1));
        number.getStyleClass().add("goals-number");
        Label name = new Label(section.view().screenName(row.step().screen()) + ": press "
                + section.view().inputName(row));
        name.getStyleClass().add("goals-name");
        name.setWrapText(true);
        Label why = small(whyWords(row));
        Label way = small("");
        VBox texts = new VBox(2, name, why, way);
        texts.setMinWidth(0);
        HBox.setHgrow(texts, Priority.ALWAYS);
        Button line = line(new HBox(8, number, texts));
        line.setTooltip(new Tooltip("Screens." + row.name() + ". A double click opens its screen."));
        line.pseudoClassStateChanged(OFF, !row.possible());
        ButtonLine made = new ButtonLine(section, row, new Picked(place, row.name()), line, way);
        way.setText(wayWords(made));
        line.setOnAction(e -> pick(made));
        line.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) map.open(row.step().screen());
        });
        drags(line, row.name());
        accept(line, dragged -> !dragged.startsWith(GOAL_DRAG) && !dragged.equals(row.name()),
                dragged -> before(dragged, row));
        drawn.add(made);
        HBox box = new HBox(grow(line), menu(orders(card, row)));
        box.getStyleClass().add("goals-does");
        return box;
    }

    /** A line pressed as a button: {@code parts} one under the other, as wide as the panel gives it. */
    private static Button line(Node... parts) {
        VBox lines = new VBox(2, parts);
        // As tall as its words at the width it has: a button asks its graphic's height at no width, one word a line.
        Button line = new Button() {
            @Override
            public Orientation getContentBias() {
                return Orientation.HORIZONTAL;
            }

            @Override
            protected double computePrefHeight(double width) {
                double sides = snappedLeftInset() + snappedRightInset();
                return snappedTopInset() + lines.prefHeight((width < 0 ? getWidth() : width) - sides)
                        + snappedBottomInset();
            }

            @Override
            protected double computeMinHeight(double width) {
                return computePrefHeight(width);
            }
        };
        line.getStyleClass().setAll("button", "goals-line");
        line.setGraphic(lines);
        line.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        line.setAlignment(Pos.TOP_LEFT);
        line.setMinWidth(0);
        line.setMaxWidth(Double.MAX_VALUE);
        // A button gives its graphic the width it asks for: held to the line's own, a long sentence wraps.
        lines.setMinWidth(0);
        lines.prefWidthProperty().bind(line.widthProperty().subtract(20));
        lines.maxWidthProperty().bind(line.widthProperty().subtract(20));
        return line;
    }

    private static <T extends Region> T grow(T node) {
        node.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(node, Priority.ALWAYS);
        return node;
    }

    private static Label small(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("goals-small");
        label.setWrapText(true);
        label.setMinWidth(0);
        return label;
    }

    private static void tell(Label label, String text) {
        label.setText(text == null ? "" : text);
        label.setManaged(text != null);
        label.setVisible(text != null);
    }

    /** {@code LINK_GOOGLE} as a person writes it, {@code Link google}. */
    static String words(String constant) {
        if (!SourceVersion.isName(constant)) return constant;
        String lower = constant.replace('_', ' ').strip().toLowerCase(Locale.ROOT);
        return lower.isEmpty() ? constant : lower.substring(0, 1).toUpperCase(Locale.ROOT) + lower.substring(1);
    }

    /** What the planner makes of {@code row}, where it was put, and the bots it calls. */
    private static String whyWords(Row row) {
        List<String> said = new ArrayList<>();
        // No way there is told by the line of the way, with the screen it is missing from.
        if (!(row.why() instanceof Why.Blocked(Block block)) || block != Block.NO_WAY_THERE) said.add(row.said());
        if (row.mark() == Mark.FIRST) said.add("put first");
        if (row.mark() == Mark.LAST) said.add("put last");
        String line = String.join(", ", said);
        var action = row.step().action();
        List<String> calls = new ArrayList<>();
        if (action.then() != null) calls.add("Then the bot " + action.then().artifactId() + " runs.");
        if (action.answeredBy() != null) {
            calls.add((action.isIfUnmet() ? "If the goal is still not met, "
                    : "If the game shows the words it waits for, ")
                    + action.answeredBy().artifactId() + " runs and the button is pressed again.");
        }
        return line + (line.isEmpty() || calls.isEmpty() ? "" : "\n") + String.join(" ", calls);
    }

    // ---- the way on the map ------------------------------------------------------------------------------------

    private Way way(ButtonLine line) {
        return line.section().view().way(line.row(), here);
    }

    private String wayWords(ButtonLine line) {
        Way way = way(line);
        GoalsViewModel view = line.section().view();
        if (way.from() == null) return "No way is known: the map has no first screen.";
        boolean game = way.from().equals(here);
        String from = view.screenName(way.from()) + (game ? ", where the game is" : "");
        if (way.steps().isEmpty()) {
            return "No way is known: from " + from + ", no button found so far leads to "
                    + view.screenName(way.to()) + ".";
        }
        if (way.steps().get().isEmpty()) return "It is on " + from + (game ? "." : ", where a run starts.");
        return way.presses() + (way.presses() == 1 ? " press" : " presses") + " from " + from
                + (way.takes() > 0 ? ", " + seconds(way.takes()) : "");
    }

    private static String seconds(long ms) {
        return ms < 1000 ? ms + " ms" : String.format(Locale.ROOT, "%.1f s", ms / 1000.0);
    }

    private void pick(ButtonLine line) {
        // The map first: letting go of what was picked on it before tells the panel so.
        map.way(way(line));
        picked = line.picked();
        markPicked();
    }

    private List<ButtonLine> buttons() {
        return goals.stream().flatMap(goal -> goal.buttons().stream()).toList();
    }

    private Optional<ButtonLine> pickedLine() {
        return buttons().stream().filter(each -> each.picked().equals(picked)).findFirst();
    }

    private void markPicked() {
        for (ButtonLine each : buttons()) {
            each.line().getParent().pseudoClassStateChanged(SELECTED, each.picked().equals(picked));
        }
    }

    private void toggle(Place place) {
        if (!open.remove(place)) open.add(place);
        boolean shut = picked != null && picked.place().equals(place) && !open.contains(place);
        if (shut) {
            picked = null;
            map.way(null);
        }
        drawList();
    }

    // ---- the run -----------------------------------------------------------------------------------------------

    /** A line of the run: the action it is about is the one marked. */
    private void traced(TraceLine line) {
        String action = line.values().get(PlanValues.ACTION);
        if (action != null) Platform.runLater(() -> runningOn(action));
    }

    void runningOn(String action) {
        running = action;
        markRunning();
    }

    private void markRunning() {
        for (GoalLine goal : goals) {
            boolean on = running != null && goal.actions().contains(running);
            goal.box().pseudoClassStateChanged(RUNNING, on);
            goal.state().setText(on ? NOW : goal.standing());
            for (ButtonLine each : goal.buttons()) {
                each.line().getParent().pseudoClassStateChanged(RUNNING, each.row().name().equals(running));
            }
        }
    }

    // ---- the order: a goal's group, a button before another (2026-11-06) ----------------------------------------

    private static MenuButton menu(List<MenuItem> items) {
        MenuButton menu = new MenuButton("⋮");
        menu.getStyleClass().add("goals-menu");
        menu.getItems().setAll(items);
        menu.setMinWidth(Region.USE_PREF_SIZE);
        return menu;
    }

    private static MenuItem item(String text, Runnable does) {
        MenuItem item = new MenuItem(text);
        item.setMnemonicParsing(false);
        item.setOnAction(e -> does.run());
        return item;
    }

    /** Where {@code card}'s goal can go in its plan; empty for one it says nothing of by name. */
    private List<MenuItem> moves(Section section, Card card, int groups) {
        // A goal written inline in the plan names no constant of Goals: there is nothing to move it by.
        if (section.plan() == null || card.tier() < 0 || !SourceVersion.isName(card.name())) return List.of();
        List<MenuItem> moves = new ArrayList<>();
        for (int to = 0; to < groups; to++) {
            if (to == card.tier()) continue;
            int group = to;
            moves.add(item("Move to group " + (to + 1) + ": " + groupWords(to, groups),
                    () -> move(section.plan(), card.name(), group, false)));
        }
        boolean alone = section.cards().stream().filter(other -> other.tier() == card.tier()).count() == 1;
        if (!alone) {
            moves.add(item("A group of its own, before this one",
                    () -> move(section.plan(), card.name(), card.tier(), true)));
            moves.add(item("A group of its own, after this one",
                    () -> move(section.plan(), card.name(), card.tier() + 1, true)));
        }
        return moves;
    }

    private void move(String plan, String goal, int to, boolean newGroup) {
        shown(PlanWrites.setTier(services, plan, goal, to, newGroup));
    }

    /** What {@code row}'s ⋮ offers: its screen, and where it stands among the buttons of {@code card}'s goal. */
    private List<MenuItem> orders(Card card, Row row) {
        List<MenuItem> items = new ArrayList<>();
        items.add(item("Open its screen", () -> map.open(row.step().screen())));
        if (row.mark() != Mark.FIRST) items.add(item("Try it first", () -> mark(row, Mark.FIRST)));
        if (row.mark() != Mark.LAST) {
            items.add(item("Try it last, when nothing else can be", () -> mark(row, Mark.LAST)));
        }
        if (row.mark() != Mark.NONE) items.add(item("Try it in its turn", () -> mark(row, Mark.NONE)));
        List<MenuItem> others = card.rows().stream().filter(other -> !other.name().equals(row.name()))
                .map(other -> item(other.name(), () -> before(row.name(), other))).toList();
        if (!others.isEmpty()) {
            Menu before = new Menu("Try it before");
            before.getItems().setAll(others);
            items.add(before);
        }
        return items;
    }

    private void mark(Row row, Mark mark) {
        shown(PlanWrites.setMark(services, row.step().screen(), row.step().field(), mark));
    }

    /** Has the button {@code action}, {@code SCREEN.field}, tried before {@code other}. */
    private void before(String action, Row other) {
        String[] parts = action.split("\\.", 2);
        if (parts.length != 2) return;
        shown(PlanWrites.setOver(services, parts[0], parts[1], other.step().screen(), other.step().field()));
    }

    /** Reads the bot again after a write, then shows the write's refusal, if it was one, over what the read says. */
    private void shown(String answer) {
        read(answer.startsWith(ScreenEdits.NOT_WRITTEN) ? answer : null);
    }

    private static void drags(Node node, String carried) {
        node.setOnDragDetected(e -> {
            Dragboard board = node.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            content.putString(carried);
            board.setContent(content);
            e.consume();
        });
    }

    /** Lets {@code target} take what {@code takes} accepts, and hands it to {@code dropped}. */
    private static void accept(Node target, Predicate<String> takes, Consumer<String> dropped) {
        Predicate<Dragboard> taken = board -> board.hasString() && takes.test(board.getString());
        target.setOnDragOver(e -> {
            if (taken.test(e.getDragboard())) e.acceptTransferModes(TransferMode.MOVE);
            e.consume();
        });
        target.setOnDragEntered(e -> target.pseudoClassStateChanged(TARGET, taken.test(e.getDragboard())));
        target.setOnDragExited(e -> target.pseudoClassStateChanged(TARGET, false));
        target.setOnDragDropped(e -> {
            boolean is = taken.test(e.getDragboard());
            if (is) dropped.accept(e.getDragboard().getString());
            e.setDropCompleted(is);
            e.consume();
        });
    }

    // ---- a new goal, a new plan --------------------------------------------------------------------------------

    /** {@code + Goal} and {@code + Plan}, built once: a read refreshes what they offer, never what was typed. */
    private Node adding() {
        needPick.setConverter(shownAs(PlanEdits.Shortcut::label));
        factPick.setConverter(shownAs(GoalsPanel::factName));
        limitText.setPromptText("limit");
        limitText.setPrefColumnCount(6);
        factPick.setOnAction(e -> {
            RunParameter fact = factPick.getValue();
            needPick.getItems().setAll(fact == null ? List.of() : PlanEdits.shortcuts(fact.type()));
            if (!needPick.getItems().isEmpty()) needPick.setValue(needPick.getItems().getFirst());
        });
        needPick.setOnAction(e -> limitText.setDisable(needPick.getValue() == null
                || !needPick.getValue().takesLimit()));
        Button addGoal = new Button("+ Goal");
        addGoal.setOnAction(e -> addGoal());
        planName.setPromptText("PLAN_NAME");
        planName.setPrefColumnCount(10);
        addPlan.setOnAction(e -> addPlan());
        Tooltip.install(addPlanBox, addPlanTip);
        VBox forms = new VBox(new FlowPane(6, 6, new Label("Goal:"), factPick, needPick, limitText, addGoal),
                new FlowPane(6, 6, new Label("Plan:"), planName, planGoal, addPlanBox));
        forms.getStyleClass().add("goals-adding");
        TitledPane adding = new TitledPane("Add a goal or a plan", forms);
        adding.setExpanded(false);
        adding.setAnimated(false);
        return adding;
    }

    private static <T> StringConverter<T> shownAs(Function<T, String> words) {
        return new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : words.apply(value);
            }

            @Override
            public T fromString(String text) {
                return null;
            }
        };
    }

    private static String factName(RunParameter fact) {
        return fact.group() + " › " + fact.name();
    }

    /** {@code names} offered as a new plan's goal, the one picked kept while it is still there. */
    private void offerGoals(List<String> names) {
        String was = planGoal.getValue();
        if (!planGoal.getItems().equals(names)) planGoal.getItems().setAll(names);
        if (was != null && names.contains(was)) planGoal.setValue(was);
        else if (!names.isEmpty()) planGoal.setValue(names.getFirst());
    }

    /**
     * {@code facts} offered in the fact pick, the one picked kept across a read that changed its value: a parameter is
     * the same one by its group and name, what the host lists it by.
     */
    private void offerFacts(List<RunParameter> facts) {
        // A run's reading changes a fact's value, not which facts there are: the pick and its need stay as they were.
        if (facts.size() == factPick.getItems().size() && IntStream.range(0, facts.size())
                .allMatch(i -> sameFact(facts.get(i), factPick.getItems().get(i)))) return;
        RunParameter was = factPick.getValue();
        factPick.getItems().setAll(facts);
        if (was == null) return;
        facts.stream().filter(fact -> sameFact(fact, was)).findFirst().ifPresent(factPick::setValue);
    }

    private static boolean sameFact(RunParameter one, RunParameter other) {
        return one.group().equals(other.group()) && one.name().equals(other.name());
    }

    /** {@code + Goal}: the fact, the {@code Need} shortcut its type takes and a limit, named after them. */
    private void addGoal() {
        RunParameter fact = factPick.getValue();
        PlanEdits.Shortcut need = needPick.getValue();
        if (fact == null || need == null) {
            tell(said, ScreenEdits.NOT_WRITTEN + "pick a fact and what it needs.");
            return;
        }
        Optional<Object> bound = need.takesLimit() ? PlanEdits.limit(fact.type(), limitText.getText())
                : Optional.empty();
        if (need.takesLimit() && bound.isEmpty()) {
            tell(said, ScreenEdits.NOT_WRITTEN + "\"" + limitText.getText() + "\" is no " + fact.type() + ".");
            return;
        }
        Object value = bound.orElse(null);
        Optional<Expr<Object>> named = services.parameter(Object.class, fact);
        if (named.isEmpty()) {
            tell(said, ScreenEdits.NOT_WRITTEN + factName(fact) + " is no fact of the bot now.");
            return;
        }
        String name = PlanEdits.goalName(fact.name(), need, value, Set.copyOf(last.goals()));
        shown(PlanWrites.addGoal(services, name, PlanEdits.fromNeed(named.get(), need, value)));
    }

    /** {@code + Plan}: a name and the goal it starts with. */
    private void addPlan() {
        String constant = planName.getText().strip().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]+", "_");
        if (!SourceVersion.isName(constant) || planGoal.getValue() == null) {
            tell(said, ScreenEdits.NOT_WRITTEN + "a plan needs a name and a goal to start with.");
            return;
        }
        if (last.planNames().contains(constant)) {
            tell(said, ScreenEdits.NOT_WRITTEN + "Plans." + constant + " is there already.");
            return;
        }
        String answer = PlanWrites.addPlan(services, constant, planGoal.getValue());
        if (!answer.startsWith(ScreenEdits.NOT_WRITTEN)) planName.clear();
        shown(answer);
    }
}
