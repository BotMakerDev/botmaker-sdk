// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Lead;
import com.botmaker.sdk.plugin.assist.PartEdits;
import com.botmaker.sdk.plugin.assist.ScreenEdits;
import com.botmaker.sdk.plugin.map.InputInspector.Result;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.pictures.InputExprs;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * The settings of one button, in the place of its screen's list: what it opens and whether it may be pressed first,
 * each changed in place, then ▶ Try it and Remove, and everything else under More settings.
 */
final class ButtonSettings {

    /** What the settings ask of the panel they are in. */
    interface Host {
        /** An edit answered: said, and the map read again. */
        void wrote(String said);

        /** The screen {@code constant} was asked for. */
        void open(String constant);

        /** ▶ Try {@code row}. */
        void tryIt(Row row);

        /** A new image is cut for the bot's picture {@code picture}, on the screen's kept picture. */
        void cutAgain(String picture);

        /** The picture of {@code row}, in each of its looks. */
        Node thumb(Row row);

        /** What else must be known of {@code row}: its picture away from its place, a goal it may serve. */
        List<String> notes(Row row);
    }

    static final String CUT_AGAIN = "Cut its picture again";

    /** What a button may be said to open: a screen of the map, a new one ({@code to} null), or none and why. */
    private record Choice(Result result, String to) {}

    private final StudioServices services;
    private final ScreenGraph graph;
    private final ScreenHands hands;
    private final InputInspector inspector;
    private final boolean busy;
    private final Host host;

    ButtonSettings(StudioServices services, ScreenGraph graph, ScreenHands hands, InputInspector inspector,
                   boolean busy, Host host) {
        this.services = services;
        this.graph = graph;
        this.hands = hands;
        this.inspector = inspector;
        this.busy = busy;
        this.host = host;
    }

    /** The settings of {@code row}, a button of {@code constant}; none when it is there no more. */
    List<Node> of(String constant, Row row) {
        Input input = graph.input(constant, row.key()).orElse(null);
        if (input == null) return List.of();
        boolean own = row.key() instanceof PartKey.Own;
        // A shared bar written by hand is only read: the reason is said once, its editors are held.
        Optional<String> byHand = PartEdits.byHand(services.pluginValues(), row.key());
        boolean held = busy || byHand.isPresent();
        List<Node> all = new ArrayList<>();
        all.add(head(constant, row));
        byHand.ifPresent(why -> all.add(small(why)));
        host.notes(row).forEach(note -> all.add(small(note)));
        List<Node> set = new ArrayList<>();
        // Held, what it opens is only read: the way to that screen still works.
        if (!(input instanceof Scrolling)) all.addAll(opens(constant, row.key(), input, held));
        set.add(inspector.pressing(constant, row.key(), input));
        FlowPane acts = new FlowPane(8, 8);
        // The bot's own code runs only in a run: nothing to try here.
        Optional<String> notTried = Optional.empty();
        if (own && !(input instanceof Custom) && !(input instanceof Scrolling)) {
            Button play = button("▶ Try it", "Try " + row.label() + " as the assistant's try_input does",
                    () -> host.tryIt(row));
            play.getStyleClass().add("screen-panel-primary");
            notTried = InputInspector.notTried(input).or(() -> input.locked() == null ? Optional.empty()
                    : Optional.of("Marked as locked: take the mark off to try it."));
            play.setDisable(notTried.isPresent());
            acts.getChildren().add(play);
        }
        if (input instanceof com.botmaker.sdk.api.screens.Button cut && cut.picture() != null) {
            acts.getChildren().add(button(CUT_AGAIN, MapGuide.CUT_AGAIN, () -> host.cutAgain(cut.picture().id())));
        }
        if (own) {
            acts.getChildren().add(button("Remove", "Take " + row.label() + " off this screen; ↶ brings it back",
                    () -> host.wrote(ScreenEdits.removeInput(services, constant, row.field()))));
        }
        if (own) acts.getChildren().add(hands.rowMenu(constant, row));
        set.add(acts);
        notTried.ifPresent(why -> set.add(small(why)));
        set.forEach(node -> node.setDisable(held));
        all.addAll(set);
        List<Node> more = more(constant, row, input, own);
        if (input instanceof Scrolling) {
            all.addAll(more);
        } else {
            TitledPane folded = PanelParts.of(MapGuide.Part.MORE, input, more);
            all.add(folded);
        }
        return all;
    }

    private Node head(String constant, Row row) {
        Label name = new Label(ScreenParts.plain(row.key().field()));
        name.getStyleClass().add("screen-one-heading");
        name.setWrapText(true);
        VBox words = new VBox(2, name);
        String about = String.join(" · ", Stream.of(row.kind(), row.traits(), row.result(),
                row.look().isEmpty() ? "" : "look " + row.look(), row.when().isEmpty() ? "" : "while " + row.when())
                .filter(s -> !s.isEmpty()).toList());
        if (!about.isEmpty()) words.getChildren().add(small(about));
        if (row.key() instanceof PartKey.OfGroup part) {
            // The same on every screen showing it: said once, edited on the group.
            words.getChildren().add(small("In " + graph.groupShown(part.constant()) + ", the same on "
                    + String.join(", ", graph.screens().entrySet().stream()
                    .filter(s -> s.getValue().groupConstants().contains(part.constant()))
                    .map(s -> graph.shown(s.getKey())).toList())));
        }
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        HBox head = new HBox(10, host.thumb(row), words);
        head.setAlignment(Pos.CENTER_LEFT);
        return head;
    }

    // --- what it opens ---

    /** One line for each screen it opens, else one saying what it did. */
    private List<Node> opens(String constant, PartKey key, Input input, boolean held) {
        List<Lead> leads = graph.leads(constant, key);
        List<Node> lines = new ArrayList<>();
        if (leads.isEmpty() && graph.isBack(constant, key)) {
            VBox back = new VBox(4, new Label("Opens"), new Label("It is this screen's way back."));
            graph.goesTo(constant, key).ifPresent(to -> back.getChildren().add(show(to)));
            lines.add(back);
            return lines;
        }
        if (leads.isEmpty()) lines.add(opens(constant, key, input, null, true, held));
        for (String to : leads.stream().map(Lead::to).distinct().toList()) {
            // A way open only at times, or by one copy or one look, says so where ways are edited: here it would be lost.
            boolean always = leads.stream().filter(lead -> lead.to().equals(to)).allMatch(lead -> lead.when() == null
                    && lead.state() == null && (lead.pick() == null || lead.pick().mode() == Pick.Mode.FIRST));
            lines.add(opens(constant, key, input, to, always, held));
        }
        return lines;
    }

    private Node opens(String constant, PartKey key, Input input, String was, boolean always, boolean held) {
        boolean own = key instanceof PartKey.Own;
        Choice now = was == null ? new Choice(Result.of(input, false), null) : new Choice(Result.OPENS, was);
        List<Choice> choices = new ArrayList<>(List.of(new Choice(Result.UNTRIED, null),
                new Choice(Result.NOTHING, null), new Choice(Result.LEAVES, null)));
        // A screen a shared bar's button opens is written from a screen that shows the bar, on its own button.
        if (own) {
            graph.screens().keySet().stream().filter(to -> !to.equals(constant))
                    .forEach(to -> choices.add(new Choice(Result.OPENS, to)));
            choices.add(new Choice(Result.OPENS, null));
        } else if (was != null) {
            choices.add(now);
        }
        ComboBox<Choice> pick = new ComboBox<>(FXCollections.observableArrayList(choices));
        pick.setConverter(new StringConverter<>() {
            @Override
            public String toString(Choice choice) {
                return choice == null ? "" : said(choice);
            }

            @Override
            public Choice fromString(String text) {
                return null;
            }
        });
        pick.setValue(now);
        pick.setMaxWidth(Double.MAX_VALUE);
        if (was != null && !own) {
            pick.setDisable(true);
            pick.setTooltip(new Tooltip("It opens a screen from here: take its way off on the board to change it."));
        } else if (!always) {
            pick.setDisable(true);
            pick.setTooltip(new Tooltip("This way is open only at times, or by one of its copies or looks: change it in "
                    + graph.shown(was) + "'s Opened from."));
        } else {
            pick.setDisable(held);
        }
        pick.setOnAction(e -> {
            Choice to = pick.getValue();
            if (to == null || to.equals(now)) return;
            // Until it is written, the line says what the button does now; the panel draws again once it is.
            pick.setValue(now);
            opened(constant, key, was, to);
        });
        VBox line = new VBox(4, new Label("Opens"), pick);
        // A disabled control shows no tooltip: the reason is said by what holds it.
        if (pick.getTooltip() != null) Tooltip.install(line, pick.getTooltip());
        if (was != null) line.getChildren().add(show(was));
        return line;
    }

    /** Writes that {@code constant}'s {@code key}, which opened {@code was} (null: none), does {@code now}. */
    private void opened(String constant, PartKey key, String was, Choice now) {
        UnaryOperator<Expr<Input>> did = switch (now.result()) {
            case UNTRIED, OPENS -> InputExprs::untried;
            case NOTHING -> InputExprs::tried;
            case LEAVES -> InputExprs::leaving;
        };
        if (now.result() == Result.OPENS && now.to() == null) {
            Consumer<String> made = name -> {
                if (was != null) host.wrote(ScreenEdits.removeWay(services, was, constant, key.field()));
            };
            hands.newScreen(constant, key.field(), true, made);
        } else if (was != null) {
            host.wrote(ScreenEdits.changeWay(services, constant, key.field(), was, now.to(), did));
        } else if (now.to() != null) {
            host.wrote(ScreenEdits.addWay(services, now.to(), constant, key.field()));
        } else {
            inspector.edit(constant, key, did);
        }
    }

    private String said(Choice choice) {
        return switch (choice.result()) {
            case UNTRIED -> "not tried yet";
            case NOTHING -> "nothing new";
            case LEAVES -> "leaves for a screen reached otherwise";
            case OPENS -> choice.to() == null ? "A new screen…" : graph.shown(choice.to());
        };
    }

    private Node show(String to) {
        Hyperlink show = new Hyperlink("Show " + graph.shown(to) + " →");
        show.getStyleClass().add("screen-one-link");
        show.setOnAction(e -> host.open(to));
        return show;
    }

    // --- the rest ---

    private List<Node> more(String constant, Row row, Input input, boolean own) {
        List<Node> more = new ArrayList<>();
        more.add(small("In the bot: " + (own ? "Screens." + constant + "." : "Groups.") + row.key()));
        if (own && !(input instanceof Scrolling)) {
            Button another = button("Opens another screen too…", MapGuide.LEADS_TO,
                    () -> hands.addWay(constant, row.field()));
            another.setDisable(busy);
            more.add(another);
        }
        more.addAll(inspector.of(constant, row));
        return more;
    }

    private static Label small(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.getStyleClass().add("screen-row-kind");
        return label;
    }

    private static Button button(String text, String tip, Runnable onPress) {
        Button button = new Button(text);
        button.setTooltip(new Tooltip(tip));
        button.setOnAction(e -> onPress.run());
        return button;
    }
}
