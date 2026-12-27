// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.plugin.map.ButtonList.Group;
import com.botmaker.sdk.plugin.map.NamesAround.Block;
import com.botmaker.sdk.plugin.map.NamesAround.Form;
import com.botmaker.sdk.plugin.map.NamesAround.Heading;
import com.botmaker.sdk.plugin.map.NamesAround.Placed;
import com.botmaker.sdk.plugin.map.ScreenCanvas.Pickable;
import com.botmaker.sdk.plugin.map.ScreenParts.Frame;
import com.botmaker.sdk.plugin.map.ScreenParts.Part;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * One screen with most of the window to itself: its picture big, and around it each of its buttons by name with the
 * screen it opens, where {@link NamesAround} places them. A button picked, on the picture or by its name, shows its
 * settings in the names' place, and the picture stays where it is. Pointing at a button lights the part it is in.
 */
final class WideScreen {

    /** The heading of the buttons the picture does not show. */
    static final String AWAY = "Not on this picture";
    /** Its heading while the picture is still searched for them. */
    static final String LOOKING = "Not found yet, still looking on the picture";
    private static final String POINTED = "wide-pointed";
    /** How long the window must keep its size before all is placed again for it. */
    private static final Duration STILL = Duration.millis(80);
    /** The widest settings are: in a wider place their lines would be too long to read. */
    private static final double WIDEST_SETTINGS = 560;
    /** What an inner scroller's bar takes of the width. */
    private static final double BAR = 16;

    /** One button's name: its line, its part (null: not on the picture), and its node. */
    private record Name(ButtonList.Line line, Part part, Region node, Rect place, int number) {
        String field() {
            return line.key().toString();
        }
    }

    private final ScreenView.Host host;
    private final Function<String, Optional<Node>> small;
    private final BorderPane root = new BorderPane();
    private final HBox head = new HBox(12);
    /** Where the picture and the names are placed. */
    private final Pane room = new Pane();
    /** What scrolls: the names, and in {@link Form#ALONG} the picture with them. */
    private final Pane plane = new Pane();
    private final ScrollPane scroll = new ScrollPane(plane);
    /** The lines from the names to their buttons, or the buttons' numbers, over the picture. */
    private final Pane marks = new Pane();
    private final VBox pictured = new VBox(4);
    private final VBox settings = new VBox(12);
    private final ScrollPane settingsScroll = new ScrollPane();
    private final PauseTransition still = new PauseTransition(STILL);

    private ScreenView.Shown shown;
    /** Where the buttons in an area's views are, each in its own view, on the picture. */
    private Map<PartKey, Rect> inViews = Map.of();
    private PartKey picked;
    private Placed placed;
    private List<Name> names = List.of();
    /** The room all was last placed for. */
    private Size laidFor = new Size();
    private boolean noButton;
    private boolean looking;
    /** How tall what goes under the picture was at its tallest: an area's views are read after it is drawn. */
    private int under;
    private Part lit;
    private String pointed;

    /** @param small the small picture of a screen, by its constant */
    WideScreen(ScreenView.Host host, Function<String, Optional<Node>> small) {
        this.host = host;
        this.small = small;
        root.getStyleClass().addAll("screen-map", "screen-one", "screen-wide");
        root.getStylesheets().add(ScreenCanvas.SHEET);
        head.getStyleClass().add("wide-head");
        head.setPadding(new Insets(8, 12, 8, 12));
        root.setTop(head);
        root.setCenter(room);
        room.setMinSize(0, 0);
        room.setPrefSize(0, 0);
        marks.setMouseTransparent(true);
        marks.setManaged(false);
        for (ScrollPane each : List.of(scroll, settingsScroll)) {
            each.getStyleClass().add("screen-one-page");
            each.setFitToWidth(true);
            each.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        }
        still.setOnFinished(e -> lay());
        // Once an area's views are read, their strip is taller: the picture leaves it the room.
        pictured.heightProperty().addListener(o -> {
            if (placed != null && !shown.shot().isEmpty() && underPicture() > under) still.playFromStart();
        });
        room.widthProperty().addListener(o -> resized());
        room.heightProperty().addListener(o -> resized());
        room.addEventFilter(MouseEvent.MOUSE_MOVED, e -> point(e.getTarget() instanceof Node at ? at : null));
        room.addEventFilter(MouseEvent.MOUSE_EXITED_TARGET, e -> {
            if (e.getTarget() == room) point(null);
        });
        // A scrolling area turned by the wheel takes its buttons away from their lines.
        pictured.addEventFilter(ScrollEvent.SCROLL, e -> markLater());
    }

    Node node() {
        return root;
    }

    /**
     * Shows {@code now} with {@code key} picked (null: none), {@code head} and {@code actions} above it and
     * {@code status} under it. The same screen drawn again stays scrolled where it was.
     *
     * @param inViews where each button in an area's views is, in its own view
     */
    void show(ScreenView.Shown now, Map<PartKey, Rect> inViews, PartKey key, List<Node> head, FlowPane actions,
              Node status) {
        boolean same = shown != null && shown.constant().equals(now.constant());
        shown = now;
        this.inViews = inViews;
        picked = key;
        ScreenView.holdFocus(root);
        VBox said = new VBox(2);
        said.getChildren().addAll(head);
        said.setMinWidth(0);
        HBox.setHgrow(said, Priority.ALWAYS);
        actions.setAlignment(Pos.TOP_RIGHT);
        actions.setPrefWrapLength(620);
        this.head.getChildren().setAll(said, actions);
        // The narrow view may have taken it since, unknown to this pane: set anew.
        root.setBottom(null);
        root.setBottom(status);
        if (!same) {
            scroll.setVvalue(0);
            under = 0;
        }
        lay();
    }

    /** Whether the picture shown next is still searched: a button it has no place for may yet be on it. */
    void looking(boolean now) {
        looking = now;
    }

    /** The search of the picture has ended and found nothing new. */
    void looked() {
        if (!looking) return;
        looking = false;
        lay();
    }

    /** Picks {@code key} (null: none): the picture stays, and settings take the names' place or give it back. */
    void pick(PartKey key) {
        if (Objects.equals(key, picked)) return;
        picked = key;
        // No size yet: drawn with it picked once there is one.
        if (placed == null) return;
        String field = key == null ? null : key.toString();
        ScreenCanvas.repick(pictured, field);
        ScreenCanvas.repick(plane, field);
        fill();
        markLater();
    }

    /** An area shows another of its views: its buttons are other ones. */
    void viewChanged() {
        markLater();
    }

    /** How wide a button's settings are drawn. */
    double settingsWidth() {
        return placed == null ? WIDEST_SETTINGS
                : Math.max(200, Math.min(WIDEST_SETTINGS, placed.side().width() - BAR));
    }

    private void resized() {
        if (shown == null || room.getWidth() <= 0 || room.getHeight() <= 0) return;
        // The first size is drawn at once; while the window is being sized, once it stays.
        under = 0;
        if (laidFor.empty()) Platform.runLater(() -> {
            if (laidFor.empty()) lay();
        });
        else still.playFromStart();
    }

    // --- placing ---

    private void lay() {
        Size size = new Size((int) room.getWidth(), (int) room.getHeight());
        if (shown == null || size.empty()) return;
        still.stop();
        laidFor = size;
        ScreenView.holdFocus(root);
        double at = scroll.getVvalue();
        List<ButtonList.Line> lines = new ArrayList<>();
        List<ButtonList.Line> away = new ArrayList<>();
        List<Part> blockParts = new ArrayList<>();
        List<Part> parts = new ArrayList<>();
        List<Block> blocks = new ArrayList<>();
        Size picture = shown.shot().orElse(new Size());
        for (Group group : ButtonList.of(shown.graph(), shown.constant(), shown.parts())) {
            List<Rect> boxes = new ArrayList<>();
            List<ButtonList.Line> its = new ArrayList<>(group.lines());
            // An area without a button is named itself: nothing else would lead to its settings.
            if (its.isEmpty()) group.part().area().ifPresent(area -> its.add(new ButtonList.Line(area,
                    group.part().name(), Optional.empty(), ButtonList.Mark.WORKS)));
            for (ButtonList.Line line : its) {
                // Without a picture none is on it or off it: only their parts are told apart.
                Rect box = picture.empty() ? new Rect(0, 0, 0, 0)
                        : inViews.getOrDefault(line.key(), shown.boxes().get(line.key()));
                if (box == null) {
                    away.add(line);
                    continue;
                }
                boxes.add(box);
                lines.add(line);
                parts.add(group.part());
            }
            blocks.add(new Block(boxes));
            blockParts.add(group.part());
        }
        lines.addAll(away);
        noButton = lines.isEmpty();
        placed = NamesAround.of(size, picture, blocks, away.size(), 0, shown.page());
        room.getChildren().setAll(scroll, pictured);
        draw();
        // The strip of an area's views is under the picture: how tall it is is known once it is drawn.
        room.applyCss();
        under = Math.max(under, underPicture());
        if (!picture.empty() && under > 0) {
            int width = placed.picture().width();
            placed = NamesAround.of(size, picture, blocks, away.size(), Math.min(under, size.height() / 3), shown.page());
            if (placed.picture().width() != width) draw();
        }

        List<Integer> read = IntStream.range(0, lines.size()).boxed().sorted(Comparator
                .<Integer>comparingInt(i -> placed.names().get(i).x())
                .thenComparingInt(i -> placed.names().get(i).y())).toList();
        List<Name> all = new ArrayList<>();
        plane.getChildren().clear();
        for (Heading heading : placed.headings()) {
            Part part = heading.block() < blockParts.size() ? blockParts.get(heading.block()) : null;
            put(heading(part), heading.place());
        }
        for (int i = 0; i < lines.size(); i++) {
            Part part = i < parts.size() ? parts.get(i) : null;
            int number = placed.numbered() && part != null && !picture.empty() ? read.indexOf(i) + 1 : 0;
            Rect place = placed.names().get(i);
            Region node = name(lines.get(i), part, number, place.height() == NamesAround.NAME_ON_TWO);
            put(node, place);
            all.add(new Name(lines.get(i), part, node, place, number));
        }
        names = List.copyOf(all);

        boolean along = placed.form() == Form.ALONG;
        pictured.relocate(placed.picture().x(), placed.picture().y());
        // A page scrolls with its names; any other picture stays while its names do.
        room.getChildren().setAll(scroll);
        (along ? plane : room).getChildren().addAll(pictured, marks);
        Rect seen = placed.seen();
        plane.setMinHeight(placed.tall());
        scroll.setVbarPolicy(placed.tall() > seen.height() ? ScrollPane.ScrollBarPolicy.ALWAYS
                : ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefSize(seen.width(), seen.height());
        scroll.relocate(seen.x(), seen.y());
        lit = null;
        pointed = null;
        fill();
        laidOut();
        scroll.setVvalue(at);
        mark();
    }

    private int underPicture() {
        return (int) Math.ceil(pictured.prefHeight(placed.picture().width())) - placed.picture().height();
    }

    private void put(Region node, Rect place) {
        node.setMinSize(place.width(), place.height());
        node.setPrefSize(place.width(), place.height());
        node.setMaxSize(place.width(), place.height());
        node.relocate(place.x(), place.y());
        plane.getChildren().add(node);
    }

    /** The picture at the width it is placed at, or the words said in its place. */
    private void draw() {
        double width = placed.picture().width();
        Optional<Node> drawn = shown.shot().isEmpty() ? Optional.empty() : host.picture(width, shown.parts());
        pictured.getChildren().setAll(drawn.orElseGet(() -> ScreenView.small(ScreenView.NO_PICTURE)));
        pictured.setPrefWidth(width);
        pictured.setMaxWidth(width);
        if (drawn.isPresent() && shown.parts().stream().map(Part::frame).flatMap(Optional::stream)
                .anyMatch(Frame::guessed)) {
            pictured.getChildren().add(ScreenView.small(ScreenView.GUESSED));
        }
        if (noButton) pictured.getChildren().add(ScreenView.small(ScreenView.NO_BUTTON));
    }

    /** The names, or the picked button's settings in their place. */
    private void fill() {
        ScreenView.holdFocus(root);
        (placed.form() == Form.ALONG ? plane : room).getChildren().removeAll(settings, settingsScroll);
        settingsScroll.setContent(null);
        settings.getChildren().clear();
        boolean set = picked != null;
        Rect side = placed.side();
        // At a tall picture's sides, the names of the other side stay.
        int from = placed.form() == Form.SIDES ? side.x() : 0;
        for (Node each : plane.getChildren()) {
            if (each != pictured && each != marks) each.setVisible(!set || each.getLayoutX() < from);
        }
        scroll.setVisible(!set || placed.form() != Form.BELOW);
        if (!set) return;
        Hyperlink back = new Hyperlink(ScreenView.ALL_BUTTONS);
        back.getStyleClass().add("screen-one-link");
        back.setOnAction(e -> host.pick(null));
        settings.getChildren().add(back);
        settings.getChildren().addAll(host.settings(picked));
        double width = settingsWidth();
        settings.setPrefWidth(width);
        settings.setMaxWidth(width);
        if (placed.form() == Form.ALONG) {
            // At its button's height, scrolling with the page.
            int y = names.stream().filter(name -> name.line().key().equals(picked)).map(name -> name.place().y())
                    .findFirst().orElse(side.y());
            settings.relocate(side.x(), y);
            plane.getChildren().add(settings);
            return;
        }
        settings.relocate(0, 0);
        settingsScroll.setContent(settings);
        settingsScroll.setVvalue(0);
        settingsScroll.setPrefSize(side.width(), side.height());
        settingsScroll.relocate(side.x(), side.y());
        room.getChildren().add(settingsScroll);
    }

    // --- the names ---

    private Region heading(Part part) {
        Label name = new Label(part != null ? part.name() : looking ? LOOKING : AWAY);
        name.getStyleClass().add("screen-one-heading");
        name.setMinWidth(0);
        HBox line = new HBox(8, name);
        line.setAlignment(Pos.CENTER_LEFT);
        if (part == null) return line;
        Rectangle colour = new Rectangle(10, 10);
        colour.getStyleClass().addAll("screen-part-swatch", ScreenParts.style(part.kind()));
        line.getChildren().addFirst(colour);
        name.setTooltip(new Tooltip(String.join("\n", Stream.of(part.name(), ScreenView.about(part, shown))
                .filter(s -> !s.isEmpty()).toList())));
        part.area().ifPresent(area -> {
            Hyperlink set = new Hyperlink("settings");
            set.getStyleClass().add("screen-one-link");
            set.setMinWidth(Region.USE_PREF_SIZE);
            set.setOnAction(e -> host.pick(area));
            line.getChildren().add(set);
        });
        ScreenParts.onPart(line, part);
        return line;
    }

    /** {@code line}'s name, the screen it opens and how it stands, on one line or on {@code two}. */
    private Region name(ButtonList.Line line, Part part, int number, boolean two) {
        Label name = new Label(line.name());
        name.getStyleClass().add("wide-name-label");
        name.setMinWidth(0);
        HBox row = new HBox(6);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("wide-name");
        if (part != null) row.getStyleClass().add(ScreenParts.style(part.kind()));
        if (number > 0) row.getChildren().add(number(number, part));
        List<Node> more = new ArrayList<>();
        line.opens().ifPresent(to -> more.add(ScreenView.opens(line, to, shown, host)));
        if (!line.mark().words().isEmpty() && (line.opens().isEmpty() || line.mark() != ButtonList.Mark.UNTRIED)) {
            Label mark = new Label(line.mark().words());
            mark.getStyleClass().add(line.mark().asks() ? "screen-one-asks" : "screen-row-kind");
            mark.setMinWidth(Region.USE_PREF_SIZE);
            more.add(mark);
        }
        if (two) {
            line.opens().flatMap(small).ifPresent(row.getChildren()::add);
            HBox under = new HBox(8);
            under.setAlignment(Pos.CENTER_LEFT);
            under.getChildren().addAll(more);
            VBox words = new VBox(name);
            if (!more.isEmpty()) words.getChildren().add(under);
            words.setAlignment(Pos.CENTER_LEFT);
            words.setMinWidth(0);
            HBox.setHgrow(words, Priority.ALWAYS);
            row.getChildren().add(words);
        } else {
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            row.getChildren().add(name);
            row.getChildren().addAll(more);
        }
        String about = host.about(line.key());
        Tooltip.install(row, new Tooltip(line.name() + (about.isEmpty() ? "" : " · " + about)
                + ": click for its settings"));
        row.setOnMouseClicked(e -> {
            if (!ScreenView.onAControl(e, row)) host.pick(line.key());
        });
        ScreenCanvas.pickable(row, line.key().toString(), "wide-name-picked",
                picked == null ? null : picked.toString());
        if (part != null) ScreenParts.onPart(row, part);
        return row;
    }

    private static Label number(int number, Part part) {
        Label label = new Label(String.valueOf(number));
        label.getStyleClass().addAll("wide-number", ScreenParts.style(part.kind()));
        label.setMinWidth(Region.USE_PREF_SIZE);
        return label;
    }

    // --- what ties a name to its button ---

    private void markLater() {
        Platform.runLater(() -> {
            if (placed == null || root.getScene() == null) return;
            laidOut();
            mark();
        });
    }

    /**
     * Draws the line or the number of each button as it is seen now: one scrolled out of its area, or in a view not
     * shown, has none.
     */
    private void mark() {
        marks.getChildren().clear();
        String field = picked == null ? null : picked.toString();
        for (Name name : names) {
            if (name.part() == null) continue;
            Bounds box = seen(pictured, name.field()).map(node -> marks.sceneToLocal(node.localToScene(
                    node.getLayoutBounds()))).orElse(null);
            if (box == null) continue;
            if (placed.numbered()) {
                Label number = number(name.number(), name.part());
                number.relocate(box.getMinX(), box.getMinY());
                marks.getChildren().add(ScreenParts.onPart(number, name.part()));
                continue;
            }
            if (!name.node().isVisible()) continue;
            Bounds at = marks.sceneToLocal(name.node().localToScene(name.node().getLayoutBounds()));
            boolean left = at.getMaxX() <= box.getMinX();
            Line line = new Line(left ? at.getMaxX() : at.getMinX(),
                    at.getCenterY(), left ? box.getMinX() : box.getMaxX(), box.getCenterY());
            line.getStyleClass().addAll("wide-line", ScreenParts.style(name.part().kind()));
            ScreenCanvas.pickable(line, name.field(), "wide-line-picked", field);
            // Lit and faded by what holds it: its own opacity is its style's, faint until pointed at.
            marks.getChildren().add(ScreenParts.onPart(new Pane(line), name.part()));
        }
        // Labels in an unmanaged pane are sized by nobody else.
        marks.applyCss();
        marks.getChildren().forEach(Node::autosize);
        ScreenView.light(marks, lit);
        restyle(marks, pointed);
    }

    /** The box of {@code field} drawn in {@code node} and to be seen there. */
    private static Optional<Node> seen(Node node, String field) {
        if (node.getProperties().get(Pickable.class) instanceof Pickable its && its.field().equals(field)) {
            return Optional.of(node);
        }
        if (!(node instanceof Parent parent)) return Optional.empty();
        Optional<Node> found = parent.getChildrenUnmodifiable().stream().map(child -> seen(child, field))
                .flatMap(Optional::stream).findFirst();
        if (node.getClip() == null) return found;
        return found.filter(box -> {
            Bounds at = node.sceneToLocal(box.localToScene(box.getLayoutBounds()));
            return node.getClip().getBoundsInParent().contains(at.getCenterX(), at.getCenterY());
        });
    }

    // --- pointing ---

    /** Lights the part {@code at} is of and brings out the button it is of, on the picture and among the names. */
    private void point(Node at) {
        Part part = at == null ? null : ScreenParts.partAt(at).orElse(null);
        if (!Objects.equals(part, lit)) {
            lit = part;
            ScreenView.light(room, part);
        }
        String field = null;
        for (Node each = at; each != null && each != room && field == null; each = each.getParent()) {
            if (each.getProperties().get(Pickable.class) instanceof Pickable its) field = its.field();
        }
        if (Objects.equals(field, pointed)) return;
        pointed = field;
        restyle(room, field);
    }

    private static void restyle(Node node, String field) {
        if (node.getProperties().get(Pickable.class) instanceof Pickable its) {
            node.getStyleClass().remove(POINTED);
            if (its.field().equals(field)) node.getStyleClass().add(POINTED);
        }
        if (node instanceof ScrollPane scroll) {
            if (scroll.getContent() != null) restyle(scroll.getContent(), field);
        } else if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> restyle(child, field));
        }
    }

    private void laidOut() {
        if (root.getScene() == null) return;
        root.applyCss();
        root.layout();
    }
}
