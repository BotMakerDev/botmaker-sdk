// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.toolkit.Modals;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Order;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.assist.BotStates;
import com.botmaker.sdk.plugin.pictures.InputExprs;
import com.botmaker.sdk.plugin.assist.PartEdits;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.assist.ScreenDesk.Trying;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.assist.Verdicts;
import com.botmaker.sdk.plugin.map.MapGuide.Part;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.types.ScreenTypes;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * The input picked on 🗺 Screens' board, edited by its type under its row: what it does (its result, information only,
 * comes and goes, never, locked), a button's looks (each with its state, in order), whether the screen shows it more
 * than once and the copy each of its ways goes through, the scrolling area a button is in, a hotkey's key,
 * an area's scroll, and ▶ Try with try_input's own settings; and the panel's ＋ Scrolling area…. Each change is one
 * {@link ScreenEdits} write, as the tools make it, so ↶ undoes it.
 */
final class InputInspector {

    /** What the inspector acts through: the panel's own. */
    interface Panel {
        /** An edit answered: said, and the map read again. */
        void wrote(String said);

        /** {@code work} run off the FX thread while {@code doing} is said, on {@code constant}'s card. */
        void run(String doing, String constant, Supplier<String> work);

        /** A try of {@code constant}'s input run as {@link #run}: a screen it opens gets its marker cut started. */
        void tryIt(String doing, String constant, Supplier<String> work);

        /** A picture's thumb. */
        Node thumb(String picture);

        /** What ▶ Try acts through: the project's capture, made on the FX thread. */
        AgentContext tryContext();
    }

    /** What an input did when tried, as the inspector sets it; opening a screen is said by the ways it opens. */
    enum Result {
        UNTRIED("Untried"),
        NOTHING("Tried, opens nothing"),
        LEAVES("Leaves for a screen reached otherwise"),
        OPENS("Opens a screen");

        private final String displayName;

        Result(String displayName) {
            this.displayName = displayName;
        }

        String displayName() {
            return displayName;
        }

        /** What {@code input}, of a screen whose ways say whether it {@code opens} one, did. */
        static Result of(Input input, boolean opens) {
            return opens ? OPENS : input.isTried() ? NOTHING : input.isLeaving() ? LEAVES : UNTRIED;
        }
    }

    /** How an area is scrolled, as its editor picks it. */
    enum ScrollKind {
        WHEEL("The wheel"),
        DRAG("A drag"),
        NONE("None: it does not scroll");

        private final String displayName;

        ScrollKind(String displayName) {
            this.displayName = displayName;
        }

        String displayName() {
            return displayName;
        }

        /** How {@code scroll} goes; none for a scroll that moves nothing. */
        static ScrollKind of(Scroll scroll) {
            return scroll == null || !scroll.moves() ? NONE : scroll.drag() == null ? WHEEL : DRAG;
        }
    }

    /** The picks a way through a repeated button may take: {@link Pick.Mode#UNTIL} is a body's, never a way's. */
    static final List<Pick.Mode> WAY_PICKS = List.of(Pick.Mode.FIRST, Pick.Mode.NTH, Pick.Mode.EACH,
            Pick.Mode.UNTIL_NONE);

    private final StudioServices services;
    private final ScreenGraph graph;
    private final ScreenHands hands;
    private final boolean busy;
    private final Panel panel;

    InputInspector(StudioServices services, ScreenGraph graph, ScreenHands hands, boolean busy, Panel panel) {
        this.services = services;
        this.graph = graph;
        this.hands = hands;
        this.busy = busy;
        this.panel = panel;
    }

    /** The editors of {@code row}, an input of {@code constant}, under its row. */
    List<Node> of(String constant, Row row) {
        if (row.key() instanceof PartKey.OfGroup part) return ofGroup(constant, part, row);
        String field = row.field();
        PartKey key = row.key();
        Input input = graph.input(constant, key).orElse(null);
        if (input == null) return List.of();
        List<Node> all = new ArrayList<>();
        all.add(does(constant, key, input));
        switch (input) {
            case Button words when words.isWords() -> all.add(PanelParts.of(Part.WORDS, input, words(words)));
            case Button button -> {
                all.add(PanelParts.of(Part.PRESSED_BY, input, gesture(constant, key, button)));
                all.add(PanelParts.of(Part.TEXT_FIELD, input, typing(constant, field, button)));
                all.add(PanelParts.of(Part.DRAG, input, drag(constant, field, button)));
                all.add(PanelParts.of(Part.BUTTON_LOOKS, input, looks(constant, key, button)));
                all.add(PanelParts.of(Part.COPIES, input, copies(constant, field, button)));
                all.add(PanelParts.of(Part.WHERE, input, where(constant, field, button)));
                all.add(PanelParts.of(Part.GROUP, input, inGroup(constant, button)));
            }
            // The typing editor reads the field as the button its walk presses; a write turns it back into a field.
            case com.botmaker.sdk.api.screens.TextField typed -> all.add(PanelParts.of(Part.TEXT_FIELD, input,
                    typing(constant, field, typed.button())));
            case Hotkey hotkey -> all.add(PanelParts.of(Part.KEYS, input, key(constant, field, hotkey)));
            case Custom custom -> all.add(PanelParts.of(Part.CODE, input, new Label(ScreenTypes.methodOf(custom))));
            case Scrolling area -> all.add(PanelParts.of(Part.SCROLL, input, areaScroll(constant, field, area)));
        }
        // The bot's own code runs only in a run: nothing to try here.
        if (!(input instanceof Custom)) all.add(PanelParts.of(Part.TRY, input, trying(constant, row, input)));
        all.forEach(node -> node.setDisable(busy));
        return all;
    }

    /**
     * The editors of {@code part}, a part of a group {@code constant} shows: what it does, how it is pressed and its
     * looks, each written to the group for every screen showing it. What hangs on one screen (its copies, its place,
     * an area's scroll, ▶ Try) is the screen's own inputs' only. A group written by hand is only read, its reason said.
     */
    private List<Node> ofGroup(String constant, PartKey.OfGroup part, Row row) {
        Input input = graph.input(constant, part).orElse(null);
        if (input == null) return List.of();
        List<Node> all = new ArrayList<>();
        Optional<String> byHand = PartEdits.byHand(services.pluginValues(), part);
        byHand.ifPresent(why -> all.add(text(why)));
        all.add(does(constant, part, input));
        switch (input) {
            case Button words when words.isWords() -> all.add(PanelParts.of(Part.WORDS, input, words(words)));
            case Button button -> {
                all.add(PanelParts.of(Part.PRESSED_BY, input, gesture(constant, part, button)));
                all.add(PanelParts.of(Part.BUTTON_LOOKS, input, looks(constant, part, button)));
            }
            case Custom custom -> all.add(PanelParts.of(Part.CODE, input, new Label(ScreenTypes.methodOf(custom))));
            default -> { }
        }
        Label only = text("Its typing, drag, copies, place and ▶ Try are set on a screen's own inputs.");
        only.getStyleClass().add("screen-part-whose");
        all.add(only);
        // The reason stays readable: only the editors are held.
        Node reason = byHand.isPresent() ? all.getFirst() : null;
        all.forEach(node -> node.setDisable(node != reason && (busy || reason != null)));
        return all;
    }

    // --- what it does ---

    private Node does(String constant, PartKey key, Input input) {
        boolean opens = graph.opens(constant, key).isPresent();
        // A screen a group's part opens is added on the board, from a screen that shows the group: newScreen asks for
        // one of the screen's own fields.
        ComboBox<Result> result = new ComboBox<>(FXCollections.observableArrayList(Stream.of(Result.values())
                .filter(r -> r != Result.OPENS || opens || key instanceof PartKey.Own).toList()));
        result.setConverter(named(Result::displayName));
        result.setValue(Result.of(input, opens));
        // A group's part opening a screen does so by this screen's way: its result written to the group would leave
        // that way standing here and change every other screen; the way is taken off on the board instead.
        if (opens && key instanceof PartKey.OfGroup) {
            result.setDisable(true);
            result.setTooltip(new Tooltip("It opens a screen from here: take its way off on the board to change it."));
        }
        result.setOnAction(e -> {
            Result now = result.getValue();
            if (now == null || now == Result.of(input, opens)) return;
            switch (now) {
                case UNTRIED -> edit(constant, key, InputExprs::untried);
                case NOTHING -> edit(constant, key, InputExprs::tried);
                case LEAVES -> edit(constant, key, InputExprs::leaving);
                // A screen it opens is a new one, or one of the map: the same choice ⋯ ▸ Result offers. Until it is
                // written the combo says what the input did; the panel draws again once it is.
                case OPENS -> {
                    result.setValue(Result.of(input, opens));
                    if (key instanceof PartKey.Own own) hands.newScreen(constant, own.field());
                }
            }
        });
        Label resultSaid = new Label("Result");
        HBox resultLine = line(resultSaid, result);

        CheckBox info = check("Information only", "It only tells: help, rules, a leaderboard. Tried last",
                input.isInfo(), on -> edit(constant, key, x -> InputExprs.info(x, on)));
        CheckBox sometimes = check("Comes and goes", "The screen shows it only at times", input.isOccasional(),
                on -> edit(constant, key, x -> InputExprs.sometimes(x, on)));

        TextField why = new TextField(input.never() == null ? "" : input.never());
        why.setPromptText("why: it spends gems, real money");
        HBox.setHgrow(why, Priority.ALWAYS);
        CheckBox never = new CheckBox("Never, because");
        never.setSelected(input.never() != null);
        never.setTooltip(new Tooltip("A run never presses it, and Discovery never tries it"));
        Runnable writeNever = () -> {
            if (!never.isSelected()) {
                if (input.never() != null) edit(constant, key, InputExprs::untried);
                return;
            }
            if (why.getText().isBlank()) {
                never.setSelected(false);
                panel.wrote("Say why it is never pressed, then press Enter.");
                return;
            }
            if (!why.getText().strip().equals(input.never())) {
                String said = why.getText().strip();
                edit(constant, key, x -> InputExprs.never(x, said));
            }
        };
        never.setOnAction(e -> writeNever.run());
        why.setOnAction(e -> {
            never.setSelected(true);
            writeNever.run();
        });

        ComboBox<String> proof = new ComboBox<>(FXCollections.observableArrayList(ScreenEdits.pictures(services)));
        proof.setEditable(true);
        proof.setPromptText("the picture proving it (a padlock)");
        proof.setValue(input.locked() == null ? null : input.locked().id());
        HBox.setHgrow(proof, Priority.ALWAYS);
        CheckBox locked = new CheckBox("Locked, shown by");
        locked.setSelected(input.locked() != null);
        locked.setTooltip(new Tooltip("Locked on this account: a run never presses it, and Discovery never tries it"));
        // The lock last written from here: an editable combo commits on focus loss too, and a click on the box after
        // typing would write it twice against the input as it was drawn.
        String[] lock = {input.locked() == null ? null : input.locked().id()};
        Runnable writeLock = () -> {
            String picture = proof.getValue() == null ? "" : proof.getValue().strip();
            if (!locked.isSelected()) {
                if (lock[0] != null) edit(constant, key, InputExprs::untried);
                lock[0] = null;
                return;
            }
            if (picture.isEmpty()) {
                locked.setSelected(false);
                panel.wrote("Pick the picture proving it locked.");
                return;
            }
            if (!picture.equals(lock[0])) {
                lock[0] = picture;
                edit(constant, key, x -> InputExprs.locked(x, SdkExprs.picture(services, picture)));
            }
        };
        locked.setOnAction(e -> writeLock.run());
        // A picture picked writes only while the box is ticked; ticking it writes the picture shown.
        proof.setOnAction(e -> {
            if (locked.isSelected()) writeLock.run();
        });
        // Exploring alone (2026-11-09): free, spends a fact, never (typed with why) or none, as crop_pictures takes it.
        ComboBox<String> verdict = new ComboBox<>(FXCollections.observableArrayList(Verdicts.offered(services)));
        verdict.setEditable(true);
        verdict.setValue(Verdicts.said(input));
        verdict.setTooltip(new Tooltip(MapGuide.VERDICT));
        HBox.setHgrow(verdict, Priority.ALWAYS);
        // The verdict last written from here: an editable combo commits on focus loss too, as the lock's does.
        Verdict[] judged = {input.verdict()};
        verdict.setOnAction(e -> {
            Verdicts.Read read = Verdicts.read(services, verdict.getValue());
            if (read.refused() != null) panel.wrote(read.refused());
            else if (!read.verdict().equals(judged[0])) {
                judged[0] = read.verdict();
                edit(constant, key, read::write);
            }
        });
        return new VBox(6, resultLine, new FlowPane(12, 6, info, sometimes), line(new Label("Exploring alone"),
                verdict), line(never, why), line(locked, proof));
    }

    // --- a button's looks ---

    private Node looks(String constant, PartKey key, Button button) {
        VBox box = new VBox(6);
        if (button.picture() != null) {
            Label usual = new Label(button.picture().id());
            usual.getStyleClass().add("screen-row-label");
            HBox.setHgrow(usual, Priority.ALWAYS);
            box.getChildren().add(line(panel.thumb(button.picture().id()), usual, pill("usual")));
        }
        List<Look> looks = button.looks();
        for (int i = 0; i < looks.size(); i++) {
            int at = i;
            Look look = looks.get(i);
            Label name = new Label(look.picture().id());
            name.getStyleClass().add("screen-row-label");
            name.setMinWidth(0);
            HBox.setHgrow(name, Priority.ALWAYS);
            ComboBox<ButtonState> state = statePicker(look.state());
            state.setOnAction(e -> {
                if (state.getValue() != null && !state.getValue().equals(look.state()) && declared(state.getValue())) {
                    set(constant, key, button.looks(restated(looks, at, state.getValue())));
                }
            });
            javafx.scene.control.Button up = action("↑", "Before the look above it",
                    () -> set(constant, key, button.looks(moved(looks, at, at - 1))));
            up.setDisable(at == 0);
            javafx.scene.control.Button down = action("↓", "After the look below it",
                    () -> set(constant, key, button.looks(moved(looks, at, at + 1))));
            down.setDisable(at == looks.size() - 1);
            javafx.scene.control.Button off = action("✕", "No longer a look of " + button.label(),
                    () -> set(constant, key, button.looks(without(looks, at))));
            box.getChildren().add(line(panel.thumb(look.picture().id()), name, state, up, down, off));
        }
        javafx.scene.control.Button add = action("＋ Look from a picture…", "Another look of " + button.label()
                + ", and what it means: greyed out, with a badge, picked", () -> askLook(constant, key, button));
        CheckBox cycles = check("Cycles", MapGuide.CYCLES, button.cycles(),
                on -> edit(constant, key, x -> InputExprs.cycles(x, on)));
        cycles.setDisable(looks.isEmpty() && !button.cycles());
        box.getChildren().add(new FlowPane(12, 6, add, cycles));
        return box;
    }

    private void askLook(String constant, PartKey key, Button button) {
        ComboBox<String> picture = new ComboBox<>(FXCollections.observableArrayList(ScreenEdits.pictures(services)));
        picture.setEditable(true);
        ComboBox<ButtonState> state = statePicker(State.DISABLED);
        Modals.form(services, "Another look of " + button.label(), new VBox(8, new Label("The picture of it as it "
                + "looks then"), picture, new Label("What that look means"), state), () -> {
            String id = picture.getValue() == null ? "" : picture.getValue().strip();
            if (id.isEmpty()) {
                panel.wrote("Pick the picture of the look.");
                return;
            }
            if (button.picture() != null && id.equals(button.picture().id())) {
                panel.wrote(id + " is its usual look already.");
                return;
            }
            if (state.getValue() == null) {
                panel.wrote("Pick what the look means, or type one of the bot's own: Blocks.MAXED, Presses.BADGE.");
                return;
            }
            if (!declared(state.getValue())) return;
            Expr<Look> look = Expr.call(Look::of, SdkExprs.picture(services, id), Expr.of(state.getValue()));
            panel.wrote(PartEdits.edit(services, constant, key, Button.class, was -> InputExprs.withLook(was, look)));
        });
    }

    /**
     * A picker of what a look means, {@code now} picked: the SDK's and the bot's own states, and one typed as
     * {@code Blocks.MAXED} (never pressed) or {@code Presses.BADGE} (pressed), which is added to the bot's States.
     */
    private ComboBox<ButtonState> statePicker(ButtonState now) {
        ComboBox<ButtonState> box = new ComboBox<>(FXCollections.observableArrayList(
                BotStates.offered(services.pluginValues())));
        typedStates(box);
        box.setValue(now);
        return box;
    }

    /**
     * Makes {@code box} take a state typed as well as picked: the SDK's by name, the bot's as {@code Blocks.MAXED},
     * each shown the way {@link BotStates#label} names it.
     */
    static void typedStates(ComboBox<ButtonState> box) {
        box.setEditable(true);
        box.setConverter(new StringConverter<>() {
            @Override
            public String toString(ButtonState state) {
                return state == null ? "" : BotStates.label(state);
            }

            @Override
            public ButtonState fromString(String text) {
                return BotStates.parse(text).orElse(null);
            }
        });
        box.setTooltip(new Tooltip(MapGuide.STATES));
    }

    /** Whether {@code state} is held by the bot now, added to its States when new; else said why not. */
    private boolean declared(ButtonState state) {
        Optional<String> refused = BotStates.declare(services.pluginValues(), state);
        refused.ifPresent(why -> panel.wrote(ScreenEdits.NOT_WRITTEN + why));
        return refused.isEmpty();
    }

    // --- a button's copies ---

    private Node copies(String constant, String field, Button button) {
        List<ScreenGraph.Lead> leads = graph.leads(constant, field);
        CheckBox repeated = new CheckBox("Repeated");
        repeated.setSelected(button.repeats());
        repeated.setTooltip(new Tooltip(MapGuide.REPEATED));
        repeated.setOnAction(e -> {
            // A way through a copy other than the first would name a copy the button no longer has.
            if (!repeated.isSelected() && leads.stream().anyMatch(lead -> lead.pick() != null)) {
                repeated.setSelected(true);
                panel.wrote(ScreenEdits.NOT_WRITTEN + "a way it opens goes through a copy of its own: set each "
                        + "one's Copy… to the first first.");
                return;
            }
            set(constant, PartKey.own(field), button.repeats(repeated.isSelected()));
        });
        VBox box = new VBox(6, repeated);
        if (!button.repeats()) return box;
        if (leads.isEmpty()) box.getChildren().add(text("It leads nowhere yet: its ways name their copy once it does."));
        for (ScreenGraph.Lead lead : leads) {
            Label said = new Label("→ " + graph.shown(lead.to()) + " through "
                    + (lead.pick() == null ? Pick.first() : lead.pick()).label());
            said.getStyleClass().add("screen-row-label");
            said.setMinWidth(0);
            said.setWrapText(true);
            HBox.setHgrow(said, Priority.ALWAYS);
            box.getChildren().add(line(said, action("Copy…", MapGuide.WAY_COPY,
                    () -> askCopy(constant, field, lead))));
        }
        return box;
    }

    private void askCopy(String constant, String field, ScreenGraph.Lead lead) {
        Pick now = lead.pick() == null ? Pick.first() : lead.pick();
        if (!WAY_PICKS.contains(now.mode())) {
            panel.wrote("That way goes " + now.label() + ", a pick 🗺 Screens does not edit: change it in Screens.java.");
            return;
        }
        ComboBox<Pick.Mode> mode = new ComboBox<>(FXCollections.observableArrayList(WAY_PICKS));
        mode.setConverter(named(InputInspector::modeName));
        mode.setValue(now.mode());
        Spinner<Integer> nth = new Spinner<>(1, 99, Math.max(1, now.nth()));
        nth.setEditable(true);
        nth.disableProperty().bind(mode.valueProperty().isNotEqualTo(Pick.Mode.NTH));
        ComboBox<Order> order = new ComboBox<>(FXCollections.observableArrayList(Order.values()));
        order.setConverter(named(InputInspector::orderName));
        order.setValue(now.order());
        order.disableProperty().bind(mode.valueProperty().isEqualTo(Pick.Mode.UNTIL_NONE));
        Modals.form(services, "The copy it goes through", new VBox(8, new Label("Which copy of " + field + " opens "
                + graph.shown(lead.to())), mode, line(new Label("#"), nth), new Label("Counted from"), order), () -> {
            nth.commitValue();
            Pick pick = wayPick(mode.getValue(), nth.getValue(), order.getValue());
            panel.wrote(ScreenEdits.setWayPick(services, lead.to(), constant, field, pick));
        });
    }

    /** The pick a way takes, as its factory writes it: a field the mode leaves out is its default. */
    static Pick wayPick(Pick.Mode mode, int nth, Order order) {
        return switch (mode == null ? Pick.Mode.FIRST : mode) {
            case NTH -> Pick.nth(nth, order);
            case EACH -> Pick.each(order);
            case UNTIL_NONE -> Pick.untilNone();
            case FIRST, UNTIL, AT, CELL, WHERE -> Pick.first(order);
        };
    }

    // --- how a button is pressed ---

    private Node gesture(String constant, PartKey key, Button button) {
        ComboBox<Gesture> gesture = new ComboBox<>(FXCollections.observableArrayList(Arrays.stream(Gesture.values())
                .filter(g -> g != Gesture.UNKNOWN).toList()));
        gesture.setConverter(named(Gesture::displayName));
        gesture.setValue(button.gesture());
        gesture.setTooltip(new Tooltip(MapGuide.GESTURE));
        Spinner<Integer> ms = new Spinner<>(50, 60_000, (int) button.holdTime().toMillis(), 50);
        ms.setEditable(true);
        ms.setPrefWidth(90);
        Label unit = new Label("ms");
        boolean holds = button.gesture() == Gesture.HOLD;
        ms.setVisible(holds);
        ms.setManaged(holds);
        unit.setVisible(holds);
        unit.setManaged(holds);
        gesture.setOnAction(e -> {
            if (gesture.getValue() != null && gesture.getValue() != button.gesture()) {
                press(constant, key, gesture.getValue(), null);
            }
        });
        // The spinner commits on Enter, an arrow and focus loss alike: written once its time changed.
        ms.valueProperty().addListener((o, was, is) -> {
            if (is != null && is != button.holdTime().toMillis()) {
                press(constant, key, Gesture.HOLD, Duration.ofMillis(is));
            }
        });
        return line(gesture, ms, unit);
    }

    // --- a text field's typing ---

    private Node typing(String constant, String field, Button button) {
        CheckBox isField = new CheckBox("Types text");
        isField.setSelected(button.isField());
        isField.setTooltip(new Tooltip(MapGuide.FIELD));
        TextField text = new TextField(button.types() == null ? "" : button.types().text());
        text.setPromptText("blank: the body gives it (Navigate.type)");
        HBox.setHgrow(text, Priority.ALWAYS);
        CheckBox clears = new CheckBox("Clear first");
        clears.setSelected(button.isClearing());
        CheckBox submits = new CheckBox("Enter after");
        submits.setSelected(button.isSubmitting());
        for (Node shown : List.of(text, clears, submits)) {
            shown.setVisible(button.isField());
            shown.setManaged(button.isField());
        }
        // What was last written from here: Enter, then the box losing focus as the panel redraws, write once.
        Typing[] written = {button.typing()};
        Runnable write = () -> {
            Typing now = typingOf(button.typing(), isField.isSelected(), text.getText(), submits.isSelected(), clears.isSelected());
            if (!Objects.equals(now, written[0])) {
                written[0] = now;
                panel.wrote(ScreenEdits.setTyping(services, constant, field, now));
            }
        };
        isField.setOnAction(e -> write.run());
        clears.setOnAction(e -> write.run());
        submits.setOnAction(e -> write.run());
        text.setOnAction(e -> write.run());
        text.focusedProperty().addListener((o, was, is) -> {
            if (!is) write.run();
        });
        return line(isField, text, clears, submits);
    }

    /**
     * What the text field editor writes over {@code was}: none when it is no field, the parameter {@code was} types
     * while its text is blank, else the body's text when its text is blank.
     */
    static Typing typingOf(Typing was, boolean field, String text, boolean submits, boolean clears) {
        if (!field) return null;
        boolean blank = text == null || text.isBlank();
        if (blank && was != null && was.parameter() != null) return was.with(submits, clears);
        return new Typing(blank ? null : Words.of(text), submits, clears);
    }

    // --- a button's drag ---

    /** What a drag is let go on, as the drag editor offers it. */
    enum DropKind {
        PICTURE("a picture"),
        AREA("an area");

        private final String displayName;

        DropKind(String displayName) {
            this.displayName = displayName;
        }

        String displayName() {
            return displayName;
        }
    }

    /**
     * What the drag editor writes: {@code onto} a picture by name, or {@code into} an area, the move taking {@code
     * time}.
     */
    record Drop(String onto, Area into, Duration time) {}

    private Node drag(String constant, String field, Button button) {
        CheckBox dragged = new CheckBox("Dragged onto");
        dragged.setSelected(button.isDrag());
        dragged.setTooltip(new Tooltip(MapGuide.DRAG));
        // An area is cut beside its anchor (edit_map set_input dragInto and dragBox); here it is kept, never picked.
        Area kept = button.isDrag() ? button.drag().into() : null;
        ComboBox<DropKind> kind = new ComboBox<>(FXCollections.observableArrayList(DropKind.values()));
        kind.setConverter(named(DropKind::displayName));
        kind.setValue(kept != null ? DropKind.AREA : DropKind.PICTURE);
        ComboBox<String> target = new ComboBox<>();
        target.setPromptText("which one");
        HBox.setHgrow(target, Priority.ALWAYS);
        Runnable offer = () -> target.setItems(FXCollections.observableArrayList(kind.getValue() == DropKind.AREA
                ? kept == null ? List.of() : List.of(kept.said()) : ScreenEdits.pictures(services)));
        offer.run();
        target.setValue(!button.isDrag() ? null : kept != null ? kept.said() : button.drag().onto().id());
        long time = button.isDrag() ? button.dragTime().toMillis() : Button.DRAG_TIME.toMillis();
        Spinner<Integer> ms = new Spinner<>(50, 60_000, (int) time, 50);
        ms.setEditable(true);
        ms.setPrefWidth(90);
        Label unit = new Label("ms");
        for (Node shown : List.of(kind, target, ms, unit)) {
            shown.setVisible(button.isDrag());
            shown.setManaged(button.isDrag());
        }
        // What was last written from here: a pick, then the spinner losing focus as the panel redraws, write once.
        Drop[] written = {dropOf(button.isDrag(), kind.getValue(), target.getValue(), (int) time, kept)};
        Runnable write = () -> {
            // Ticked with nothing picked yet, or another kind chosen: the pick is waited for, nothing written, so the
            // panel is not drawn again from a map that has no drag yet.
            if (dragged.isSelected() && (target.getValue() == null || target.getValue().isBlank())) {
                for (Node shown : List.of(kind, target, ms, unit)) {
                    shown.setVisible(true);
                    shown.setManaged(true);
                }
                target.setPromptText(kind.getValue() == DropKind.AREA
                        ? "an area is cut beside its anchor: ask Claude, or pick a picture"
                        : "pick the picture it is let go on");
                return;
            }
            Drop now = dropOf(dragged.isSelected(), kind.getValue(), target.getValue(), ms.getValue(), kept);
            if (!Objects.equals(now, written[0])) {
                written[0] = now;
                panel.wrote(now == null ? ScreenEdits.setDrag(services, constant, field, null, null, null)
                        : ScreenEdits.setDrag(services, constant, field, now.onto(), now.into(), now.time()));
            }
        };
        dragged.setOnAction(e -> write.run());
        kind.setOnAction(e -> {
            offer.run();
            target.setValue(null);
        });
        target.setOnAction(e -> write.run());
        ms.valueProperty().addListener((o, was, is) -> write.run());
        return line(dragged, kind, target, ms, unit);
    }

    /**
     * What the drag editor writes: none when it is not dragged or nothing is picked, else its drop and its time; an
     * area's drop is the one it has, {@code kept}, none when it has none.
     */
    static Drop dropOf(boolean dragged, DropKind kind, String target, Integer ms, Area kept) {
        if (!dragged || target == null || target.isBlank()) return null;
        Duration time = ms == null ? null : Duration.ofMillis(ms);
        if (kind == DropKind.AREA) return kept == null ? null : new Drop(null, kept, time);
        return new Drop(target.strip(), null, time);
    }

    // --- where a button is found ---

    /**
     * Where {@code button} sits in a surveyed area of {@code constant}, as the panel's side says it (layout B,
     * 2026-11-28): the area, its place in boxes, and what finds it there; empty for a part on what stays.
     */
    private Optional<Node> inArea(String constant, Button button) {
        MapScreen screen = graph.screens().get(constant);
        Inside in = screen == null ? null : screen.insideOf(button);
        if (in == null) return Optional.empty();
        Optional<String> area = screen.areaFieldOf(button);
        if (area.isEmpty()) return Optional.empty();
        Label said = new Label(String.format(Locale.ROOT, "In %s, %.2f of its box across, %.2f down; found by %s.",
                area.get(), in.across(), in.down(), button.isElement() ? "its element" : "its picture"));
        said.setWrapText(true);
        said.setTooltip(new Tooltip("A run scrolls the area through its content until this place shows inside "
                + "its box, then presses it."));
        return Optional.of(said);
    }

    /**
     * Where {@code button} is found: a spot's offset from its anchor (read only, cut again to move it), and the side of
     * a picture it is only ever found at, or anywhere. A place from words is said, and changed by set_place.
     */
    private Node where(String constant, String field, Button button) {
        List<Node> shown = new ArrayList<>();
        inArea(constant, button).ifPresent(shown::add);
        if (button.isBeside()) {
            Beside b = button.beside();
            Label spot = new Label(button.label() + (b == null ? "" : ", " + b.across() + " of its widths across, "
                    + b.down() + " of its heights down") + (button.grid() == null ? ""
                    : "; " + button.grid().rows() + "×" + button.grid().columns() + " cells"));
            spot.setWrapText(true);
            spot.setTooltip(new Tooltip(MapGuide.SPOT));
            shown.add(spot);
        }
        Place place = button.place();
        if (place != null && place.words() != null) {
            Label said = new Label("Found " + place.label() + ".");
            said.setWrapText(true);
            shown.add(said);
            return shown.size() == 1 ? shown.getFirst() : new VBox(4, shown.toArray(Node[]::new));
        }
        ComboBox<Place.Side> side = new ComboBox<>(FXCollections.observableArrayList(Place.Side.values()));
        side.setConverter(named(s -> s == Place.Side.UNKNOWN ? "Anywhere" : s.displayName()));
        side.setValue(place == null ? Place.Side.UNKNOWN : place.side());
        side.setTooltip(new Tooltip(MapGuide.PLACE));
        ComboBox<String> anchor = new ComboBox<>(FXCollections.observableArrayList(ScreenEdits.pictures(services)));
        anchor.setPromptText("a picture");
        anchor.setValue(place == null || place.picture() == null ? null : place.picture().id());
        ComboBox<String> other = new ComboBox<>(FXCollections.observableArrayList(ScreenEdits.pictures(services)));
        other.setPromptText("and");
        other.setValue(place == null || place.otherPicture() == null ? null : place.otherPicture().id());
        Runnable fit = () -> {
            boolean any = side.getValue() != Place.Side.UNKNOWN;
            anchor.setVisible(any);
            anchor.setManaged(any);
            boolean two = side.getValue() == Place.Side.BETWEEN;
            other.setVisible(two);
            other.setManaged(two);
        };
        fit.run();
        Runnable write = () -> {
            fit.run();
            Place.Side to = side.getValue();
            boolean ready = to == Place.Side.UNKNOWN || anchor.getValue() != null
                    && (to != Place.Side.BETWEEN || other.getValue() != null);
            boolean same = to == (place == null ? Place.Side.UNKNOWN : place.side())
                    && Objects.equals(anchor.getValue(), place == null || place.picture() == null ? null
                    : place.picture().id())
                    && Objects.equals(other.getValue(), place == null || place.otherPicture() == null ? null
                    : place.otherPicture().id());
            if (ready && !same) {
                panel.wrote(ScreenEdits.setPlace(services, constant, field, to, anchor.getValue(), other.getValue(),
                        null, null));
            }
        };
        side.setOnAction(e -> write.run());
        anchor.setOnAction(e -> write.run());
        other.setOnAction(e -> write.run());
        shown.add(line(side, anchor, other));
        return shown.size() == 1 ? shown.getFirst() : new VBox(4, shown.toArray(Node[]::new));
    }

    // --- a text button's words ---

    /** The words a text button is clicked on, and the area they are read in, as {@code Screens.java} writes them. */
    private Node words(Button words) {
        Caption caption = words.caption();
        String in = caption == null || caption.in() == null ? "nowhere" : caption.in().said();
        Label said = new Label((caption == null ? "?" : caption.said()) + ", read in " + in
                + (words.gesture() == Gesture.CLICK ? "" : ", " + words.gesture().displayName().toLowerCase(Locale.ROOT)));
        said.setWrapText(true);
        said.setTooltip(new Tooltip(MapGuide.TEXT_BUTTON));
        return said;
    }

    // --- a hotkey's keys ---

    private Node key(String constant, String field, Hotkey hotkey) {
        List<Key> keys = hotkey.combo() == null ? List.of() : hotkey.combo().keys();
        Key main = keys.reversed().stream().filter(k -> !MODIFIERS.contains(k)).findFirst()
                .orElse(keys.isEmpty() ? null : keys.getLast());
        ComboBox<Key> key = keyPick(main);
        List<CheckBox> with = MODIFIERS.stream().map(m -> {
            CheckBox tick = new CheckBox(m.label());
            tick.setSelected(keys.contains(m) && m != main);
            return tick;
        }).toList();
        Spinner<Integer> hold = new Spinner<>(0, 60_000,
                hotkey.combo() == null ? 0 : (int) hotkey.combo().hold().toMillis(), 50);
        hold.setEditable(true);
        hold.setPrefWidth(90);
        hold.setTooltip(new Tooltip(MapGuide.KEY_HOLD));
        // The keys last written from here: the editable combo commits on focus loss and on Enter both.
        Combo[] written = {hotkey.combo()};
        Runnable write = () -> {
            Key now = key.getValue();
            if (now == null || hold.getValue() == null) return;
            Combo combo = new Combo(retyped(keys, now, MODIFIERS.stream()
                    .filter(m -> with.get(MODIFIERS.indexOf(m)).isSelected()).toList()),
                    Duration.ofMillis(hold.getValue()));
            if (combo.equals(written[0])) return;
            Optional<String> taken = keyTaken(graph.screens().get(constant), field, combo);
            if (taken.isPresent()) {
                panel.wrote(ScreenEdits.NOT_WRITTEN + taken.get() + " is pressed by " + combo.caps() + " already.");
                return;
            }
            written[0] = combo;
            set(constant, PartKey.own(field), hotkey.combo(combo));
        };
        key.setOnAction(e -> write.run());
        with.forEach(tick -> tick.setOnAction(e -> write.run()));
        hold.valueProperty().addListener((o, was, is) -> write.run());
        List<Node> row = new ArrayList<>(with);
        row.add(key);
        return new VBox(6, line(row.toArray(Node[]::new)), line(new Label("held"), hold, new Label("ms")));
    }

    /** The keys a hotkey's ticks add to its key, in the order they go down. */
    private static final List<Key> MODIFIERS = List.of(Key.CTRL, Key.SHIFT, Key.ALT, Key.META);

    /**
     * {@code keys} as the editor changed them, in their own order: its last key that is no modifier made {@code main}
     * (added last when it has none), each modifier kept only while {@code ticked}, and a modifier newly ticked put
     * first. A modifier that is {@code main} itself stays as its key.
     */
    static List<Key> retyped(List<Key> keys, Key main, List<Key> ticked) {
        int last = -1;
        for (int i = 0; i < keys.size(); i++) if (!MODIFIERS.contains(keys.get(i))) last = i;
        List<Key> now = new ArrayList<>();
        ticked.stream().filter(m -> m != main && !keys.contains(m)).forEach(now::add);
        boolean placed = false;
        for (int i = 0; i < keys.size(); i++) {
            Key k = i == last ? main : keys.get(i);
            if (i == last) placed = true;
            else if (MODIFIERS.contains(k) && (k == main || !ticked.contains(k))) continue;
            if (!now.contains(k)) now.add(k);
        }
        if (!placed && !now.contains(main)) now.add(main);
        return now;
    }

    /** The field of {@code screen}, other than {@code field}, that is a hotkey of {@code keys}; empty for none. */
    static Optional<String> keyTaken(MapScreen screen, String field, Combo keys) {
        if (screen == null) return Optional.empty();
        return screen.inputs().entrySet().stream()
                .filter(e -> !e.getKey().equals(field) && e.getValue() instanceof Hotkey h && h.presses(keys))
                .map(Map.Entry::getKey).findFirst();
    }

    /** Every key, typed by its label or name ({@code Q}, {@code page up}) or picked from the list. */
    static ComboBox<Key> keyPick(Key initial) {
        ComboBox<Key> key = new ComboBox<>(FXCollections.observableArrayList(Arrays.asList(Key.values())));
        key.setEditable(true);
        key.setVisibleRowCount(16);
        key.setPromptText("a key: Q, Escape, F5");
        key.setConverter(new StringConverter<>() {
            @Override
            public String toString(Key value) {
                return value == null ? "" : value.label();
            }

            @Override
            public Key fromString(String typed) {
                return typed == null ? null : Key.named(typed.strip()).orElse(null);
            }
        });
        key.setValue(initial);
        return key;
    }

    // --- the scrolling area a button is in ---

    private Node inGroup(String constant, Button button) {
        MapScreen screen = graph.screens().get(constant);
        Optional<String> held = screen == null ? Optional.empty() : screen.listFieldOf(button);
        if (held.isPresent()) {
            // Held by an area, unplaced: survey_area places it in the area's content.
            Label said = text("In " + held.get() + ", not placed yet: looked for by scrolling until surveyed");
            HBox.setHgrow(said, Priority.ALWAYS);
            return line(said, action("Out of the area", "Looked for at its place again",
                    () -> panel.wrote(ScreenEdits.unhold(services, constant, button.picture()))));
        }
        if (button.picture() == null) return text("It has no picture to look for in a scrolling area.");
        Optional<String> placed = screen == null ? Optional.empty() : screen.areaFieldOf(button);
        if (placed.isPresent()) return text("Placed in " + placed.get() + ".");
        return action("Scrolling area…", MapGuide.IN_AREA, () -> askArea(constant, screen, button.picture()));
    }

    /** Asks which scrolling area {@code picture} is in: one of the screen's, or a new one. */
    private void askArea(String constant, MapScreen screen, ImageTemplate picture) {
        List<String> fields = new ArrayList<>(screen == null ? List.of() : screen.holders());
        String fresh = "A new area";
        fields.add(fresh);
        ComboBox<String> which = new ComboBox<>(FXCollections.observableArrayList(fields));
        which.setValue(fields.getFirst());
        AreaPick pick = AreaPick.of();
        pick.node().disableProperty().bind(which.valueProperty().isNotEqualTo(fresh));
        Modals.form(services, "The scrolling area " + picture.id() + " is in", new VBox(8, new Label("Put it last in"),
                which, new Label("A new one is scrolled by"), pick.node()), () -> {
            Input had = fresh.equals(which.getValue()) || screen == null ? null : screen.inputs().get(which.getValue());
            if (had instanceof Scrolling area) {
                panel.wrote(ScreenEdits.setHeld(services, constant, which.getValue(),
                        area.members(last(area.members(), picture))));
            } else {
                newArea(constant, pick, List.of(picture));
            }
        });
    }

    private static List<ImageTemplate> last(List<ImageTemplate> members, ImageTemplate picture) {
        return Stream.concat(members.stream(), Stream.of(picture)).toList();
    }

    /**
     * ＋ Scrolling area… on the screen panel: a new area of {@code constant} holding the buttons ticked, in the screen's
     * order, the ways it moves and how it is scrolled.
     */
    void askNewArea(String constant) {
        List<ImageTemplate> free = joinable(graph.screens().get(constant));
        if (noneFree(constant, free)) return;
        List<CheckBox> ticks = ticks(free);
        AreaPick pick = AreaPick.of();
        Modals.form(services, "A scrolling area of " + graph.shown(constant), new VBox(8,
                new Label("Its buttons, in order"), new VBox(4, ticks.toArray(Node[]::new)),
                new Label("Scrolled by"), pick.node()), () -> {
            List<ImageTemplate> members = ticked(free, ticks);
            if (members.isEmpty()) {
                panel.wrote(ScreenEdits.NOT_WRITTEN + "tick the buttons the area holds.");
            } else {
                newArea(constant, pick, members);
            }
        });
    }

    private void newArea(String constant, AreaPick pick, List<ImageTemplate> members) {
        panel.wrote(pick.area(members).map(area -> ScreenEdits.setHeld(services, constant, null, area))
                .orElse(ScreenEdits.NOT_WRITTEN + "the wheel turns by some notches: give them."));
    }

    /** How a new area moves, as its form picks it: which ways, and its scroll. */
    private record AreaPick(Node node, ComboBox<Axes> axes, ScrollPick scroll) {

        static AreaPick of() {
            ComboBox<Axes> axes = new ComboBox<>(FXCollections.observableArrayList(Axes.values()));
            axes.setConverter(named(InputInspector::axesName));
            axes.setValue(Axes.VERTICAL);
            ScrollPick scroll = ScrollPick.of(Scroll.wheel(-5), List.of(ScrollKind.values()));
            return new AreaPick(new VBox(6, line(new Label("Moves"), axes), scroll.node()), axes, scroll);
        }

        /** The area picked, holding {@code members}; none for the wheel turned by no notch. */
        Optional<Scrolling> area(List<ImageTemplate> members) {
            return scroll.scroll().map(by -> ScreenEdits.holding(by, members).axes(axes.getValue()));
        }
    }

    private static String axesName(Axes axes) {
        return switch (axes) {
            case VERTICAL -> "Up and down";
            case HORIZONTAL -> "Left and right";
            case BOTH -> "Both ways";
        };
    }

    /** Whether {@code free}, the buttons of {@code constant} a new scrolling area may take, is empty: said so. */
    private boolean noneFree(String constant, List<ImageTemplate> free) {
        if (!free.isEmpty()) return false;
        panel.wrote(ScreenEdits.NOT_WRITTEN + "every button of " + graph.shown(constant) + " with a picture is in a "
                + "scrolling area already: ✂ Cut inputs first.");
        return true;
    }

    /** A tick for each of {@code free}, none ticked. */
    private static List<CheckBox> ticks(List<ImageTemplate> free) {
        return free.stream().map(p -> new CheckBox(p.id())).toList();
    }

    /** Those of {@code free} whose tick is on, in order. */
    private static List<ImageTemplate> ticked(List<ImageTemplate> free, List<CheckBox> ticks) {
        List<ImageTemplate> on = new ArrayList<>();
        for (int i = 0; i < free.size(); i++) if (ticks.get(i).isSelected()) on.add(free.get(i));
        return on;
    }

    /** The buttons of {@code screen} an area may take: each with a picture, in no area yet. */
    static List<ImageTemplate> joinable(MapScreen screen) {
        if (screen == null) return List.of();
        return screen.inputs().values().stream()
                .flatMap(i -> i instanceof Button b && b.picture() != null && screen.listOf(b).isEmpty()
                        && screen.areaFieldOf(b).isEmpty()
                        ? Stream.of(b.picture()) : Stream.empty())
                .toList();
    }

    // --- an area's scroll ---

    /** A scroll as its editors pick it: the way it goes, and the wheel's notches or the drag's way and length. */
    private record ScrollPick(Node node, ComboBox<ScrollKind> kind, Spinner<Integer> notches, ComboBox<Order> way,
                              Spinner<Integer> px, Spinner<Integer> ms) {

        /** The controls set to {@code now}, offering {@code kinds}. */
        static ScrollPick of(Scroll now, List<ScrollKind> kinds) {
            ComboBox<ScrollKind> kind = new ComboBox<>(FXCollections.observableArrayList(kinds));
            kind.setConverter(named(ScrollKind::displayName));
            kind.setValue(ScrollKind.of(now));
            // Each spinner's range holds the value written: one out of it would be clamped, and written so on Set.
            int turns = now.drag() == null && now.notches() != 0 ? now.notches() : -5;
            Spinner<Integer> notches = new Spinner<>(Math.min(-20, turns), Math.max(20, turns), turns);
            notches.setEditable(true);
            notches.setPrefWidth(80);
            ComboBox<Order> way = new ComboBox<>(FXCollections.observableArrayList(Arrays.stream(Order.values())
                    .filter(o -> o != Order.CENTER).toList()));
            way.setConverter(named(InputInspector::orderName));
            way.setValue(now.drag() == null ? Order.NORTH : now.drag());
            int far = now.drag() == null ? 300 : Math.max(10, now.px());
            Spinner<Integer> px = new Spinner<>(10, Math.max(4000, far), far, 10);
            px.setEditable(true);
            px.setPrefWidth(90);
            int took = now.drag() == null ? 500 : (int) Math.min(Integer.MAX_VALUE, now.time().toMillis());
            Spinner<Integer> ms = new Spinner<>(0, Math.max(5000, took), took, 100);
            ms.setEditable(true);
            ms.setPrefWidth(90);
            HBox wheel = line(new Label("Notches"), notches, new Label("negative: down or toward you"));
            HBox drag = line(new Label("Toward"), way, px, new Label("px over"), ms, new Label("ms"));
            shownFor(wheel, kind, ScrollKind.WHEEL);
            shownFor(drag, kind, ScrollKind.DRAG);
            return new ScrollPick(new VBox(6, line(new Label("By"), kind), wheel, drag), kind, notches, way, px, ms);
        }

        /** The scroll picked; none for the wheel turned by no notch. */
        Optional<Scroll> scroll() {
            notches.commitValue();
            px.commitValue();
            ms.commitValue();
            if (kind.getValue() == ScrollKind.WHEEL && notches.getValue() == 0) return Optional.empty();
            return Optional.of(scrollOf(kind.getValue(), notches.getValue(), way.getValue(), px.getValue(),
                    ms.getValue()));
        }
    }

    /** An area's scroll: set by hand until it is surveyed, whose content was then taken by it. */
    private Node areaScroll(String constant, String field, Scrolling area) {
        Label said = text(measured(area.scroll()));
        ScrollPick pick = ScrollPick.of(area.scroll(), List.of(ScrollKind.values()));
        return new VBox(6, pick.node(), said, action("Set scroll", MapGuide.AREA_SCROLL, () -> pick.scroll()
                .ifPresentOrElse(made -> panel.wrote(ScreenEdits.setAreaScroll(services, constant, field, made)),
                        () -> panel.wrote(ScreenEdits.NOT_WRITTEN + "the wheel turns by some notches: give them."))));
    }

    private static String measured(Scroll scroll) {
        return scroll.step() == 0 ? "Not measured yet: ▶ Scroll and measure, below."
                : "Measured: its buttons move " + scroll.step() + " px a scroll and hold still within "
                + scroll.settle().toMillis() + " ms.";
    }

    /** The scroll an area's editor sets: none is a wheel of no notches. */
    static Scroll scrollOf(ScrollKind kind, int notches, Order way, int px, int ms) {
        return switch (kind == null ? ScrollKind.NONE : kind) {
            case WHEEL -> Scroll.wheel(notches);
            case DRAG -> Scroll.drag(way == null || way == Order.CENTER ? Order.NORTH : way, px,
                    Duration.ofMillis(ms));
            case NONE -> Scroll.wheel(0);
        };
    }

    private static <T> void shownFor(Node node, ComboBox<T> kind, T shown) {
        node.visibleProperty().bind(kind.valueProperty().isEqualTo(shown));
        node.managedProperty().bind(node.visibleProperty());
    }

    // --- ▶ Try ---

    private Node trying(String constant, Row row, Input input) {
        // Only a button has copies: an area is tried by a member, a hotkey by its key.
        boolean byCopy = input instanceof Button;
        Spinner<Integer> copy = new Spinner<>(0, 99, 0);
        copy.setEditable(true);
        copy.setPrefWidth(80);
        copy.setTooltip(new Tooltip("Which copy is clicked, from 1 in reading order: the button is noted repeated. "
                + "0 clicks its best match"));
        TextField opens = new TextField();
        opens.setPromptText(input instanceof Hotkey ? "the name the screen it opens shows, if it opens one"
                : "the name the screen it opens shows; blank: the picture's name");
        HBox.setHgrow(opens, Priority.ALWAYS);
        Spinner<Integer> settle = new Spinner<>(0, ScreenDesk.LONGEST_SETTLE_MS, ScreenDesk.SETTLE_MS, 500);
        settle.setEditable(true);
        settle.setPrefWidth(100);
        settle.setTooltip(new Tooltip("The longest it is given to answer, in milliseconds"));
        CheckBox stay = new CheckBox("Stay here after");
        stay.setSelected(true);
        stay.setTooltip(new Tooltip("Off: once the screen is finished, the game is walked to the next screen to "
                + "explore, as Discovery goes"));
        // An area is scrolled, which opens nothing, and measured; try_input turns the wheel only.
        if (input instanceof Scrolling area && (area.members().isEmpty() || !area.scroll().moves())) {
            return text("Nothing to scroll it over here: Survey a scrolling area… in ⋯ Screen maps it.");
        }
        boolean scrolled = input instanceof Scrolling;
        Scroll by = input instanceof Scrolling area ? area.scroll() : null;
        boolean dragged = by != null && by.drag() != null;
        javafx.scene.control.Button go = action(scrolled ? "▶ Scroll and measure" : "▶ Try",
                scrolled ? MapGuide.MEASURE : MapGuide.TRY_HOW, () -> {
            // A number typed and not yet entered is the one tried.
            copy.commitValue();
            settle.commitValue();
            Trying how = new Trying(opens.getText().isBlank() ? null : opens.getText().strip(),
                    byCopy && copy.getValue() > 0 ? copy.getValue() : null, settle.getValue(), stay.isSelected());
            AgentContext context = panel.tryContext();
            panel.tryIt("Trying " + row.label() + "…", constant, () ->
                    ScreenDesk.tryInput(context, constant, input, how));
        });
        go.getStyleClass().add("screen-panel-primary");
        go.setDisable(dragged);
        VBox box = new VBox(6, new FlowPane(12, 6, line(new Label("Wait up to"), settle, new Label("ms")), stay));
        if (!scrolled) box.getChildren().addFirst(line(new Label("Opens"), opens));
        if (byCopy) box.getChildren().addFirst(line(new Label("Copy #"), copy));
        box.getChildren().add(go);
        if (dragged) box.getChildren().add(text("try_input scrolls by the wheel only: what is dragged is "
                + "scrolled by a run."));
        return box;
    }

    // --- pure edits of a button's looks ---

    /** {@code items} with the one at {@code from} put at {@code to}; unchanged for either out of range. */
    static <T> List<T> moved(List<T> items, int from, int to) {
        if (from < 0 || from >= items.size() || to < 0 || to >= items.size()) return items;
        List<T> now = new ArrayList<>(items);
        now.add(to, now.remove(from));
        return List.copyOf(now);
    }

    /** {@code items} without the one at {@code at}. */
    static <T> List<T> without(List<T> items, int at) {
        if (at < 0 || at >= items.size()) return items;
        List<T> now = new ArrayList<>(items);
        now.remove(at);
        return List.copyOf(now);
    }

    /** {@code looks} with the one at {@code at} meaning {@code state}. */
    static List<Look> restated(List<Look> looks, int at, ButtonState state) {
        if (at < 0 || at >= looks.size()) return looks;
        List<Look> now = new ArrayList<>(looks);
        now.set(at, Look.of(looks.get(at).picture(), state));
        return List.copyOf(now);
    }

    // --- pieces ---

    /** {@code constant}'s part {@code key} put as {@code now}: a group's part written to its group. */
    private void set(String constant, PartKey key, Input now) {
        panel.wrote(PartEdits.set(services, constant, key, was -> now));
    }

    /**
     * {@code constant}'s button {@code key} pressed by {@code gesture}, read again first, so only its gesture changes;
     * one that is no longer a button is refused.
     */
    private void press(String constant, PartKey key, Gesture gesture, Duration hold) {
        if (!(graph.input(constant, key).orElse(null) instanceof Button)) {
            panel.wrote(ScreenEdits.NOT_WRITTEN + key + " is no button: only a button has a gesture.");
            return;
        }
        edit(constant, key, x -> InputExprs.gestured(x, gesture, hold));
    }

    /** {@code constant}'s part {@code key} as {@code change} edits it as the bot wrote it: a group's in its group. */
    private void edit(String constant, PartKey key, UnaryOperator<Expr<Input>> change) {
        panel.wrote(PartEdits.edit(services, constant, key, Input.class, change));
    }

    private static String modeName(Pick.Mode mode) {
        return switch (mode) {
            case FIRST -> "The first";
            case NTH -> "The nth";
            case EACH -> "Each, in turn";
            case UNTIL_NONE -> "The first, until none is left";
            case UNTIL -> "Until it shows a look";
            case AT -> "The one at a place";
            case CELL -> "A cell of its grid";
            case WHERE -> "The row a value names";
        };
    }

    private static String orderName(Order order) {
        String words = order.name().toLowerCase(Locale.ROOT).replace('_', '-');
        return order == Order.CENTER ? "the centre" : "the " + words;
    }

    private static <T> StringConverter<T> named(Function<T, String> name) {
        return new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : name.apply(value);
            }

            @Override
            public T fromString(String text) {
                return null;
            }
        };
    }

    private static CheckBox check(String text, String tip, boolean on, Consumer<Boolean> set) {
        CheckBox box = new CheckBox(text);
        box.setSelected(on);
        box.setTooltip(new Tooltip(tip));
        box.setOnAction(e -> set.accept(box.isSelected()));
        return box;
    }

    private static HBox line(Node... nodes) {
        HBox line = new HBox(8, nodes);
        line.setAlignment(Pos.CENTER_LEFT);
        return line;
    }

    private static Label text(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        return label;
    }

    private static Label pill(String text) {
        Label pill = new Label(text);
        pill.getStyleClass().addAll("screen-pill", "screen-pill-plain");
        return pill;
    }

    private static javafx.scene.control.Button action(String text, String tip, Runnable onPress) {
        javafx.scene.control.Button button = new javafx.scene.control.Button(text);
        button.setTooltip(new Tooltip(tip));
        button.setOnAction(e -> onPress.run());
        return button;
    }
}
