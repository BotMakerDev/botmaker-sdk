// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ButtonList.Group;
import com.botmaker.sdk.plugin.map.ButtonList.Line;
import com.botmaker.sdk.plugin.map.ScreenParts.Frame;
import com.botmaker.sdk.plugin.map.ScreenParts.Kind;
import com.botmaker.sdk.plugin.map.ScreenParts.Part;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * One screen beside the map: its picture, then each of its buttons once, under the part of the screen it is in. A
 * button picked, on the picture or in the list, shows its settings in the list's place, and ‹ All buttons brings the
 * list back where it was scrolled. Pointing at a part lights it, on the picture and in the list both.
 */
final class ScreenView {

    /** What the view asks of the panel it is in. */
    interface Host {
        /** A button was picked; null for none. */
        void pick(PartKey key);

        /** The screen {@code constant} was asked for. */
        void open(String constant);

        /** The screen's picture {@code width} wide, its {@code parts} on it; empty when it has none. */
        Optional<Node> picture(double width, List<Part> parts);

        /** What sets the button {@code key}. */
        List<Node> settings(PartKey key);

        /** The small picture of {@code key} at the start of its line. */
        Node thumb(PartKey key);

        /** What more is said of {@code key} in small under its name; empty for nothing. */
        String about(PartKey key);

        /** What can be done with {@code key} from its line. */
        List<Node> beside(PartKey key);
    }

    /**
     * What is shown.
     *
     * @param boxes where each input is on the picture, in its pixels
     * @param shot  the picture's size; empty without one
     * @param page  whether the picture is a website's whole page, read down rather than shrunk
     * @param width how wide the view is
     */
    record Shown(ScreenGraph graph, String constant, List<Part> parts, Map<PartKey, Rect> boxes,
                 Optional<Size> shot, boolean page, double width) {}

    /** The tallest the picture is drawn, so that the buttons under it are seen too. */
    static final double TALLEST = 400;
    /** The least room beside the picture its actions are put in; with less they go under it. */
    private static final double BESIDE = 130;
    private static final double GAP = 12;
    /** A page is longer than this many times its width before it is read down. */
    private static final double LONG = 2.5;
    /** What an inner scroller's bar takes of the width. */
    private static final double BAR = 16;
    private static final double FADED = 0.3;

    /** What a screen without a picture says. */
    static final String NO_PICTURE = "No picture of this screen yet. Show it in the game, then ⋯ Screen ▸ Retake its "
            + "shot from the game.";
    /** What a screen without a button says. */
    static final String NO_BUTTON = "No button yet. ＋ Add a button: draw a box around each button of its picture.";
    static final String GUESSED = "Dashed: drawn around its buttons, the real edge is not known.";
    static final String ALL_BUTTONS = "‹ All buttons";

    private final ScrollPane around;
    private final Host host;
    private final VBox root = new VBox(12);
    /** The picture alone, drawn again without the rest when what is marked on it changes. */
    private final VBox pictured = new VBox(4);
    /** The list, or the picked button's settings. */
    private final VBox body = new VBox(12);
    private Shown shown;
    private List<Node> list = List.of();
    private PartKey picked;
    /** How far the list was scrolled when a button was picked. */
    private double listAt;
    private Part lit;

    /** @param around the scroller the view is in, its place kept over a pick and over a redraw */
    ScreenView(ScrollPane around, Host host) {
        this.around = around;
        this.host = host;
        root.getStyleClass().add("screen-one");
        root.addEventFilter(MouseEvent.MOUSE_MOVED, e -> light(e.getTarget() instanceof Node at
                ? ScreenParts.partAt(at).orElse(null) : null));
        root.addEventFilter(MouseEvent.MOUSE_EXITED_TARGET, e -> {
            if (e.getTarget() == root) light(null);
        });
    }

    Node node() {
        return root;
    }

    /**
     * Shows {@code now} with {@code key} picked (null: none): {@code head}, the picture with {@code actions} beside it,
     * then the list and {@code foot} under it. The same screen drawn again stays scrolled where it was.
     */
    void show(Shown now, PartKey key, List<Node> head, Region actions, List<Node> foot) {
        boolean same = shown != null && shown.constant().equals(now.constant());
        double at = offset();
        boolean wasPicked = picked != null;
        shown = now;
        picked = key;
        lit = null;
        List<Node> all = new ArrayList<>(head);
        all.add(pictureWith(actions));
        all.add(body);
        List<Node> under = new ArrayList<>(lines());
        under.addAll(foot);
        list = under;
        holdFocus(root);
        fill();
        root.getChildren().setAll(all);
        if (!same) {
            listAt = 0;
            scrollTo(0);
        } else {
            if (!wasPicked && key != null) listAt = at;
            scrollTo(wasPicked && key == null ? listAt : at);
        }
    }

    /** Picks {@code key} (null: none), nothing else drawn again. */
    void pick(PartKey key) {
        if (Objects.equals(key, picked)) return;
        if (picked == null) listAt = offset();
        picked = key;
        ScreenCanvas.repick(pictured, key == null ? null : key.toString());
        holdFocus(root);
        fill();
        if (key == null) scrollTo(listAt);
        else reveal();
    }

    /** The picture drawn again: what is marked on it changed. */
    void redrawPicture() {
        if (shown != null) picture(pictureWidth());
    }

    /** How far down the view is scrolled, in pixels. */
    double offset() {
        return around.getVvalue() * hidden();
    }

    /**
     * Takes the focus from a control of {@code root} about to be taken away. Else the first control left gets it, and
     * the scroller jumps to that one.
     */
    static void holdFocus(Node root) {
        Node owner = root.getScene() == null ? null : root.getScene().getFocusOwner();
        while (owner != null && owner != root) owner = owner.getParent();
        if (owner != null) root.requestFocus();
    }

    private void fill() {
        if (picked == null) {
            body.getChildren().setAll(list);
            return;
        }
        Hyperlink back = new Hyperlink(ALL_BUTTONS);
        back.getStyleClass().add("screen-one-link");
        back.setOnAction(e -> host.pick(null));
        body.getChildren().setAll(back);
        body.getChildren().addAll(host.settings(picked));
    }

    // --- the picture ---

    /** The width the picture is drawn at: whole and no taller than {@link #TALLEST}, a long page as wide as the view. */
    private double pictureWidth() {
        if (shown.shot().isEmpty()) return shown.width();
        if (isLong()) return shown.width() - BAR;
        Size size = shown.shot().get();
        return Math.floor(Math.min(shown.width(), TALLEST * size.width() / size.height()));
    }

    private boolean isLong() {
        return shown.page() && shown.shot().filter(size -> size.height() > LONG * size.width()).isPresent();
    }

    private Node pictureWith(Region actions) {
        double width = pictureWidth();
        picture(width);
        double beside = shown.width() - width - GAP;
        if (shown.shot().isEmpty() || isLong() || beside < BESIDE) {
            actions.setMaxWidth(Region.USE_COMPUTED_SIZE);
            return new VBox(GAP, pictured, actions);
        }
        pictured.setMinWidth(width);
        actions.setMaxWidth(beside);
        HBox.setHgrow(actions, Priority.ALWAYS);
        return new HBox(GAP, pictured, actions);
    }

    private void picture(double width) {
        pictured.setMinWidth(Region.USE_COMPUTED_SIZE);
        Optional<Node> drawn = shown.shot().isEmpty() ? Optional.empty() : host.picture(width, shown.parts());
        if (drawn.isEmpty()) {
            pictured.getChildren().setAll(small(NO_PICTURE));
            return;
        }
        Node picture = drawn.get();
        if (isLong()) {
            ScrollPane page = new ScrollPane(picture);
            page.getStyleClass().add("screen-one-page");
            page.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            page.setPrefViewportHeight(TALLEST);
            page.setMinHeight(TALLEST);
            picture = page;
        }
        pictured.getChildren().setAll(picture);
        if (shown.parts().stream().map(Part::frame).flatMap(Optional::stream).anyMatch(Frame::guessed)) {
            Label guessed = small(GUESSED);
            guessed.setMaxWidth(width);
            pictured.getChildren().add(guessed);
        }
    }

    // --- the list ---

    private List<Node> lines() {
        List<Group> groups = ButtonList.of(shown.graph(), shown.constant(), shown.parts());
        if (groups.stream().allMatch(group -> group.lines().isEmpty() && group.part().area().isEmpty())) {
            return List.of(small(NO_BUTTON));
        }
        boolean alone = groups.size() == 1 && groups.getFirst().part().kind() == Kind.ONLY_HERE;
        List<Node> all = new ArrayList<>();
        for (Group group : groups) {
            VBox drawn = new VBox(4);
            if (!alone) drawn.getChildren().add(heading(group.part()));
            for (Line line : group.lines()) drawn.getChildren().add(line(line));
            all.add(ScreenParts.onPart(drawn, group.part()));
        }
        return all;
    }

    /** {@code part}'s name in its colour, and what the user must know of it. */
    private Node heading(Part part) {
        Rectangle colour = new Rectangle(10, 10);
        colour.getStyleClass().addAll("screen-part-swatch", ScreenParts.style(part.kind()));
        Label name = new Label(part.name());
        name.getStyleClass().add("screen-one-heading");
        name.setMinWidth(0);
        name.setTooltip(new Tooltip(part.name()));
        Label said = small(about(part, shown));
        VBox words = new VBox(name);
        if (!said.getText().isEmpty()) words.getChildren().add(said);
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        HBox line = new HBox(8, colour, words);
        line.setAlignment(Pos.CENTER_LEFT);
        part.area().ifPresent(area -> {
            Hyperlink settings = new Hyperlink("settings");
            settings.getStyleClass().add("screen-one-link");
            settings.setMinWidth(Region.USE_PREF_SIZE);
            settings.setOnAction(e -> host.pick(area));
            line.getChildren().add(settings);
        });
        return line;
    }

    /** What the user must know of {@code part}; empty for nothing. */
    static String about(Part part, Shown shown) {
        return String.join(" · ", Stream.of(
                part.kind() == Kind.SHARED ? "on other screens too" : "",
                part.open().map(tab -> ScreenParts.plain(tab.field()) + " is open").orElse(""),
                part.kind() == Kind.SCROLLS ? "scrolls" : "",
                part.kind() == Kind.SCROLLS && shown.shot().isPresent() && part.elsewhere() > 0
                        ? part.elsewhere() + " not on this picture" : "").filter(s -> !s.isEmpty()).toList());
    }

    private Node line(Line line) {
        Label name = new Label(line.name());
        name.getStyleClass().add("screen-row-label");
        name.setMinWidth(0);
        VBox words = new VBox(1, name);
        words.setAlignment(Pos.CENTER_LEFT);
        String about = String.join(" · ", Stream.of(host.about(line.key()), isAway(line.key())
                ? "not on this picture" : "").filter(s -> !s.isEmpty()).toList());
        if (!about.isEmpty()) words.getChildren().add(small(about));
        words.setMinWidth(0);
        HBox.setHgrow(words, Priority.ALWAYS);
        Tooltip.install(words, new Tooltip(line.name() + ": click for its settings"));
        HBox row = new HBox(8, host.thumb(line.key()), words);
        line.opens().ifPresent(to -> {
            Hyperlink opens = opens(line, to, shown, host);
            // Its name and where it goes share the line, however long either is.
            opens.setMaxWidth(shown.width() * 0.4);
            row.getChildren().add(opens);
        });
        if (!line.mark().words().isEmpty() && (line.opens().isEmpty() || line.mark() != ButtonList.Mark.UNTRIED)) {
            Label mark = new Label(line.mark().words());
            mark.getStyleClass().add(line.mark().asks() ? "screen-one-asks" : "screen-row-kind");
            mark.setMinWidth(Region.USE_PREF_SIZE);
            // Beside a link it would leave the name no room: it goes under the name.
            (line.opens().isPresent() ? words : row).getChildren().add(mark);
        }
        row.getChildren().addAll(host.beside(line.key()));
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("screen-row", "screen-row-open");
        row.setOnMouseClicked(e -> {
            if (!onAControl(e, row)) host.pick(line.key());
        });
        return row;
    }

    /** The link to {@code to}, the first screen {@code line} opens; its settings link to each when there are several. */
    static Hyperlink opens(Line line, String to, Shown shown, Host host) {
        long more = shown.graph().leads(shown.constant(), line.key()).stream().map(ScreenGraph.Lead::to).distinct()
                .count() - 1;
        Hyperlink opens = new Hyperlink("opens " + shown.graph().shown(to) + (more > 0 ? " and " + more + " more" : ""));
        opens.getStyleClass().add("screen-one-link");
        opens.setMinWidth(0);
        opens.setTooltip(new Tooltip("Show " + shown.graph().shown(to)));
        opens.setOnAction(e -> host.open(to));
        return opens;
    }

    /** Whether {@code key} has a picture that this screen's does not show: a key pressed or code run never is there. */
    private boolean isAway(PartKey key) {
        Input input = shown.graph().input(shown.constant(), key).orElse(null);
        return shown.shot().isPresent() && !shown.boxes().containsKey(key)
                && input instanceof Button button && button.picture() != null;
    }

    /** Whether {@code e} was a click on a button inside {@code line}, which acts on its own. */
    static boolean onAControl(MouseEvent e, Node line) {
        for (Node at = e.getPickResult().getIntersectedNode(); at != null && at != line; at = at.getParent()) {
            if (at instanceof ButtonBase) return true;
        }
        return false;
    }

    static Label small(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.getStyleClass().add("screen-row-kind");
        return label;
    }

    // --- pointing at a part ---

    /** Fades what is of another part than {@code part} (null: nothing). */
    private void light(Part part) {
        if (Objects.equals(part, lit)) return;
        lit = part;
        light(root, part);
    }

    /** Fades what is in {@code node} of another part than {@code part} (null: nothing). */
    static void light(Node node, Part part) {
        if (node.getProperties().get(Part.class) instanceof Part its) {
            // A list may hold a shared bar's button: what is around the part pointed at is not faded with the rest.
            boolean faded = part != null && !its.equals(part) && !holds(node, part);
            node.setOpacity(faded ? FADED : 1);
            // Faded once: what it holds would be twice.
            if (faded) part = null;
        }
        if (node instanceof ScrollPane scroll) {
            if (scroll.getContent() != null) light(scroll.getContent(), part);
        } else if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) light(child, part);
        }
    }

    private static boolean holds(Node node, Part part) {
        return part.equals(node.getProperties().get(Part.class)) || node instanceof Parent parent
                && parent.getChildrenUnmodifiable().stream().anyMatch(child -> holds(child, part));
    }

    // --- its scroller ---

    /** How much of the scroller's content is out of view. */
    private double hidden() {
        return around.getContent() == null ? 0 : Math.max(0, around.getContent().getLayoutBounds().getHeight()
                - around.getViewportBounds().getHeight());
    }

    private void laidOut() {
        if (around.getScene() == null) return;
        around.applyCss();
        around.layout();
    }

    private void scrollTo(double offset) {
        laidOut();
        double hidden = hidden();
        around.setVvalue(hidden <= 0 ? 0 : Math.clamp(offset / hidden, 0, 1));
    }

    /** Scrolls no further than needed for the settings to be read from their top. */
    private void reveal() {
        laidOut();
        if (around.getContent() == null || body.getScene() == null) return;
        Bounds at = around.getContent().sceneToLocal(body.localToScene(body.getLayoutBounds()));
        double seen = around.getViewportBounds().getHeight();
        double offset = offset();
        double least = at.getMinY() + Math.min(at.getHeight(), seen) - seen;
        scrollTo(Math.min(at.getMinY(), Math.max(offset, least)));
    }
}
