// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.toolkit.Slots;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.map.ScreenCards.Card;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.pictures.ConditionWords;
import com.botmaker.sdk.plugin.pictures.FrameViews;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A {@code Screens} class as the bot's {@code Screens.java} shows its setup: one line with its card as 🗺 Screens
 * draws it (marker, name, how far Discovery got) and a button opening the map on it (the user's call, 2026-10-15),
 * which its ▸ opens onto its shot, what each input does, what it owes and its notes (2026-10-17). The file is the plugin's, read-only in the editor; the map and the
 * assistant's tools edit it.
 */
public final class ScreenConstantView {

    private static final double THUMB = 40;
    private static final double SHOT = 360;

    private ScreenConstantView() {}

    /** Whether {@code ctx} is a {@code Screens} class's setup, the value its {@code setup()} returns. */
    public static boolean isScreenConstant(ValueContext ctx) {
        return ctx.type().is(Setup.class) && constantOf(rules(ctx).map(), written(ctx)).isPresent();
    }

    /**
     * The screen's line (marker, name, how far Discovery got, the button opening the map on it) and, once its ▸ opens
     * it, its shot, inputs, debts and notes: a file of fifty screens reads as a list (2026-10-17).
     */
    public static Node node(ValueContext ctx) {
        StudioServices services = ctx.services();
        // The map read once, and safely: a map being written draws the slot as written, never a broken editor.
        MapRules rules = rules(ctx);
        Optional<String> found = constantOf(rules.map(), written(ctx));
        if (found.isEmpty()) return new Label(Slots.raw(ctx));
        String constant = found.get();
        Card card = ScreenCards.card(rules, constant, ScreenDesk.stages(rules.map()).getOrDefault(constant, ""));
        String key = key(services.projectDir(), constant);

        Label name = new Label(card.name());
        name.setStyle("-fx-font-weight: bold;");
        Label state = new Label(String.join(" · ", ScreenCards.pills(card).stream().map(ScreenCards.Pill::text)
                .toList()) + "  (" + card.tried() + "/" + card.inputs() + " tried)");
        Button toggle = new Button();
        toggle.setFocusTraversable(false);
        toggle.setStyle("-fx-background-color: transparent; -fx-padding: 0 4 0 0;");
        Button open = new Button("Open in 🗺");
        open.setOnAction(e -> ScreenMap.open(services, constant));
        HBox head = new HBox(8, toggle);
        head.setAlignment(Pos.CENTER_LEFT);
        thumb(services,card.marker()).ifPresent(head.getChildren()::add);
        head.getChildren().addAll(name, state, open);
        // A narrow pane cuts the pills short, never the button.
        HBox.setHgrow(state, Priority.SOMETIMES);
        open.setMinWidth(Region.USE_PREF_SIZE);

        VBox box = new VBox(6, head);
        box.setPadding(new Insets(2, 4, 2, 4));
        // Built on its first opening only: the shot and the rows are most of what a card costs.
        VBox[] body = {null};
        Runnable show = () -> {
            boolean shown = isOpen(key);
            toggle.setText(shown ? "▾" : "▸");
            if (shown && body[0] == null) body[0] = body(services, rules, read(ctx), constant);
            if (shown && !box.getChildren().contains(body[0])) box.getChildren().add(body[0]);
            if (!shown && body[0] != null) box.getChildren().remove(body[0]);
        };
        toggle.setOnAction(e -> {
            setOpen(key, !isOpen(key));
            show.run();
        });
        name.setOnMouseClicked(e -> toggle.fire());
        show.run();
        return box;
    }

    /** What the line opens onto: the shot, the way back, the looks, each input, the debts and the notes. */
    private static VBox body(StudioServices services, MapRules rules, ScreenGraph graph, String constant) {
        ScreenShape written = rules.map().screen(constant).orElseThrow();
        // Rows and debts still come off the evaluated map (plan 2026-12-14, part 2b-ii): none when it lacks the screen.
        MapScreen screen = graph.screens().get(constant);
        VBox box = new VBox(6);
        box.setPadding(new Insets(0, 0, 4, 20));
        shot(services.resourcesDir(), ScreenCards.card(rules, constant, "")).ifPresent(box.getChildren()::add);
        Optional.ofNullable(ScreenCards.Via.of(rules.wayOut(constant)))
                .ifPresent(back -> box.getChildren().add(new Label("Way back: " + back.label())));
        for (MapShape.ScreenLook look : written.looks()) {
            String when = ConditionWords.of(look.when());
            HBox line = new HBox(8, new Label("Look " + look.name() + (when.isEmpty() ? "" : ", while " + when)));
            line.setAlignment(Pos.CENTER_LEFT);
            thumb(services, MapShape.pictures(look.written()).stream().findFirst().flatMap(p -> MapShape.id(p))
                    .orElse(null)).ifPresent(line.getChildren()::addFirst);
            box.getChildren().add(line);
        }
        for (Row row : screen == null ? List.<Row>of() : ScreenCards.rows(graph, constant)) {
            Label leads = new Label(row.result());
            Node picture = LookToggle.of(row.looks(), id -> thumb(services,id)
                    .orElseGet(Region::new), leads, row.result());
            String about = (row.kind().isEmpty() ? "" : " (" + row.kind() + ")")
                    + (row.traits().isEmpty() ? "" : " {" + row.traits() + "}")
                    + (row.look().isEmpty() ? "" : " [look " + row.look() + "]")
                    + (row.when().isEmpty() ? "" : " while " + row.when());
            HBox line = new HBox(8, picture, new Label(row.label() + about + ":"), leads);
            line.setAlignment(Pos.CENTER_LEFT);
            box.getChildren().add(line);
        }
        if (screen != null) for (String what : screen.owes()) box.getChildren().add(new Label("Owes: " + what));
        written.notes().ifPresent(said -> {
            Label notes = new Label(said);
            notes.setWrapText(true);
            notes.setMaxWidth(720);
            box.getChildren().add(notes);
        });
        return box;
    }

    /**
     * The screens opened this session, by project and constant: kept across the redraws an edit makes, gone when
     * Studio closes. Shut is the default, so a new screen draws as a line.
     */
    private static final Set<String> OPEN = ConcurrentHashMap.newKeySet();

    static String key(Path project, String constant) {
        return (project == null ? "" : project.toAbsolutePath().normalize()) + "#" + constant;
    }

    static boolean isOpen(String key) {
        return OPEN.contains(key);
    }

    static void setOpen(String key, boolean open) {
        if (open) OPEN.add(key);
        else OPEN.remove(key);
    }

    private static Optional<Node> thumb(StudioServices services, String picture) {
        Path resources = services.resourcesDir();
        if (resources == null || picture == null) return Optional.empty();
        Path file = TemplateLibrary.fileForName(resources, picture);
        if (!Files.isRegularFile(file)) return Optional.empty();
        // In the background, as the shot: a file of fifty screens draws at once, each picture as it arrives.
        int frames = FrameViews.frames(services, picture);
        ImageView view = FrameViews.firstFrame(new ImageView(FrameViews.load(file, THUMB, THUMB, frames, true)),
                frames);
        return Optional.of(view);
    }

    private static Optional<Node> shot(Path resources, Card card) {
        Optional<Path> named = Optional.ofNullable(resources).flatMap(r -> Optional.ofNullable(card.shot(null))
                .map(r::resolve)).filter(Files::isRegularFile);
        if (named.isEmpty()) return Optional.empty();
        Path file = named.get();
        ImageView view = new ImageView(new Image(file.toUri().toString(), SHOT * 2, 0, true, true, true));
        view.setFitWidth(SHOT);
        view.setPreserveRatio(true);
        return Optional.of(view);
    }

    /** The map, one read for every card the tab draws until the code changes ({@link ScreenMapRead#orEmpty}). */
    private static ScreenGraph read(ValueContext ctx) {
        return ScreenMapRead.orEmpty(ctx.services());
    }

    /** The map as written, with its card rules; no screens when it will not read. */
    private static MapRules rules(ValueContext ctx) {
        return ScreenMapRead.rules(ctx.services());
    }

    /** The setup {@code ctx} holds as written; empty when the host reads none. */
    private static Optional<Expr<Setup>> written(ValueContext ctx) {
        try {
            return Optional.of(ctx.expression(Setup.class));
        } catch (RuntimeException unread) {
            return Optional.empty();
        }
    }

    /**
     * The constant of {@code map} whose setup is written as {@code held}, never by its value: two screens whose setups
     * evaluate equal stay apart, and one whose way is a method of the bot is found. Empty for none.
     */
    static Optional<String> constantOf(MapShape map, Optional<Expr<Setup>> held) {
        return held.flatMap(setup -> map.screens().values().stream()
                .filter(screen -> screen.setup().filter(setup::equals).isPresent())
                .map(ScreenShape::constant).findFirst());
    }
}
