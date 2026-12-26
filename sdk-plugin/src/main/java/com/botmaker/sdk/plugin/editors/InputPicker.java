// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.SlotContext;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.plugin.toolkit.Styles;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.assist.ScreenShots;
import com.botmaker.sdk.plugin.pictures.FrameCut;
import com.botmaker.sdk.plugin.pictures.FrameViews;
import com.botmaker.sdk.plugin.pictures.InputWords;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.pictures.TemplateUses;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Popup;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * An input of the bot's map in a block, {@code Navigate.press(Screens.MARKET.beerBuy)} (2026-10-17): the screen
 * picked first, from the map's screens, then one of its inputs, on its shot with each boxed where its picture was cut,
 * or from the list beside it. Only the inputs the slot takes are offered: a {@code Button} slot shows the screen's
 * buttons, a strip's members under it, and no hotkey. The pick is written as the field, {@code Screens.MARKET.beerBuy},
 * never spelled out; nothing is read of the statements before the block, so an empty slot opens on the screen list.
 * Each input is read as the bot wrote it ({@link MapShape}), never evaluated, so one holding a method of the bot is
 * offered like any other.
 */
public final class InputPicker {

    private static final ManagedSet<Screen> SCREENS = ManagedSet.of(SdkValues.SCREEN_MAP);
    /** How wide a screen's shot is drawn in the picker. */
    private static final double SHOT = 480;
    /** The side of a picture's thumbnail in the list. */
    private static final double THUMB = 22;
    /** The button's text while no input is picked. */
    static final String PROMPT = "Pick an input";

    private InputPicker() {}

    /** Whether {@code ctx} is an input in a block: a {@code Button}, {@code Hotkey}, {@code Custom}, {@code Strip} or any input. */
    public static boolean isInput(ValueContext ctx) {
        return kind(ctx) != null && ctx.slot().flatMap(SlotContext::enclosingExecutable).isPresent();
    }

    /** The kind of input {@code ctx} takes; null for none. */
    private static Class<? extends Input> kind(ValueContext ctx) {
        for (Class<? extends Input> kind : List.of(Button.class, Hotkey.class, Custom.class, Strip.class,
                Input.class)) {
            if (ctx.type().is(kind)) return kind;
        }
        return null;
    }

    /** One input the picker offers: its field, the input as written, and the strip it is a member of (null for none). */
    record Choice(String field, Expr<?> input, String strip) {

        /** Whether its input is a {@code kind}. */
        boolean is(Class<?> kind) {
            return input.is(kind);
        }
    }

    /**
     * The fields of {@code screen} a slot taking {@code kind} can name, in the screen's order, each strip's members
     * right after the strip: a strip in a {@code Button} slot is a heading, its members the choices.
     */
    static List<Choice> choices(ScreenShape screen, Class<? extends Input> kind) {
        Map<String, Expr<?>> inputs = new LinkedHashMap<>();
        screen.own().forEach((field, part) -> {
            if (part.is(Input.class)) inputs.put(field, part);
        });
        List<Choice> choices = new ArrayList<>();
        List<String> placed = new ArrayList<>();
        inputs.forEach((field, input) -> {
            if (placed.contains(field)) return;
            if (input.is(Strip.class)) {
                if (input.is(kind) || kind == Button.class) {
                    choices.add(new Choice(field, input, null));
                    placed.add(field);
                }
                List<String> members = cut(input);
                inputs.forEach((member, in) -> {
                    if (in.is(Button.class) && in.is(kind) && members.contains(picture(in))
                            && !placed.contains(member)) {
                        choices.add(new Choice(member, in, field));
                        placed.add(member);
                    }
                });
            } else if (input.is(kind) && !held(inputs, input)) {
                choices.add(new Choice(field, input, null));
                placed.add(field);
            }
        });
        return choices;
    }

    /** Whether {@code input}'s picture is a member of a strip, or an area, of {@code inputs}: it is offered under it. */
    private static boolean held(Map<String, Expr<?>> inputs, Expr<?> input) {
        if (!input.is(Button.class) || picture(input) == null) return false;
        return inputs.values().stream().anyMatch(holder -> (holder.is(Strip.class) || holder.is(Scrolling.class))
                && cut(holder).contains(picture(input)));
    }

    /**
     * The id of {@code input}'s own picture, {@code Button.of(Pictures.OK)}'s; a button found by words has none, and
     * another input's is its first. Null when it names none with a value here.
     */
    private static String picture(Expr<?> input) {
        Optional<Expr<?>> own = input.arg(SetupExprs.BUTTON_OF);
        if (own.isEmpty() && input.is(Button.class)) return null;
        return MapShape.pictures(own.orElse(input)).stream().findFirst().flatMap(MapShape::id).orElse(null);
    }

    /**
     * The ids of the pictures {@code input} is cut as: a strip's members, a scrolling area's anchor, a button's own
     * picture; not its looks, look-alikes or proofs, cut elsewhere on the frame.
     */
    private static List<String> cut(Expr<?> input) {
        if (input.is(Strip.class)) {
            List<Expr<?>> args = input.args(SetupExprs.STRIP_OF);
            if (args.size() == 2) return ids(args.get(1));
        }
        if (input.is(Scrolling.class)) {
            return input.arg(SetupExprs.SCROLLING_OF).map(box -> ids(box).stream().limit(1).toList())
                    .orElse(List.of());
        }
        String picture = picture(input);
        return picture == null ? List.of() : List.of(picture);
    }

    /** The ids of every picture {@code part} names. */
    private static List<String> ids(Expr<?> part) {
        return MapShape.pictures(part).stream().flatMap(picture -> MapShape.id(picture).stream()).toList();
    }

    /** Whether {@code choice} can be written into a slot taking {@code kind}: a strip heading in a button slot is not. */
    static boolean pickable(Choice choice, Class<? extends Input> kind) {
        return choice.is(kind);
    }

    /** The picker. The map is read again each time it opens: a screen or an input mapped since then is offered. */
    public static Node input(ValueContext ctx) {
        StudioServices services = ctx.services();
        Class<? extends Input> kind = kind(ctx);
        javafx.scene.control.Button button = Styles.on(new javafx.scene.control.Button(), Styles.INSET_FIELD_FLAT);
        Optional<Member> current = SCREENS.picked(ctx).filter(Member::grouped);
        button.setText(current.map(m -> label(map(services), m) + "  ▾").orElse(PROMPT));
        button.setOnAction(e -> {
            MapShape map = map(services);
            // Read again: a pick made since the picker was drawn opens on its screen.
            Optional<String> on = SCREENS.picked(ctx).filter(Member::grouped).map(Member::group)
                    .filter(map.screens()::containsKey);
            if (on.isPresent()) showScreen(ctx, kind, map, on.get(), button);
            else screenMenu(ctx, kind, map, button);
        });
        return button;
    }

    /** {@code member} as the button shows it: the screen's name and the field. */
    private static String label(MapShape map, Member member) {
        return map.shown(member.group()) + " › " + member.name();
    }

    /**
     * The screens of {@code map} with an input to offer a slot taking {@code kind}. Nothing walks to a window that
     * opens by itself: its inputs are offered only where any input is taken (a way out).
     */
    static List<ScreenShape> offered(MapShape map, Class<? extends Input> kind) {
        MapRules rules = MapRules.of(map, true);
        return map.screens().values().stream()
                .filter(screen -> choices(screen, kind).stream().anyMatch(c -> pickable(c, kind)))
                .filter(screen -> kind == Input.class || !rules.laws().onlyByItself(screen.constant())).toList();
    }

    /** Step 1: the map's screens holding an input the slot takes. */
    private static void screenMenu(ValueContext ctx, Class<? extends Input> kind, MapShape map,
                                   javafx.scene.control.Button button) {
        ContextMenu menu = new ContextMenu();
        for (ScreenShape screen : offered(map, kind)) {
            MenuItem item = new MenuItem(screen.shown(),
                    thumb(ctx.services(), map.markerId(screen.constant()).orElse(null)));
            item.setOnAction(a -> showScreen(ctx, kind, map, screen.constant(), button));
            menu.getItems().add(item);
        }
        if (menu.getItems().isEmpty()) {
            MenuItem none = new MenuItem(ScreenEditors.NO_MAP);
            none.setDisable(true);
            menu.getItems().add(none);
        }
        menu.show(button, Side.BOTTOM, 0, 0);
    }

    /** Step 2: {@code constant}'s shot with its inputs boxed, and the list of them; a pick writes the field. */
    private static void showScreen(ValueContext ctx, Class<? extends Input> kind, MapShape map, String constant,
                                   javafx.scene.control.Button button) {
        StudioServices services = ctx.services();
        Path resources = services.resourcesDir();
        ScreenShape screen = map.screens().get(constant);
        List<Choice> choices = choices(screen, kind);
        Popup popup = new Popup();
        popup.setAutoHide(true);

        javafx.scene.control.Button screens = new javafx.scene.control.Button("‹ Screens");
        screens.setOnAction(e -> {
            popup.hide();
            screenMenu(ctx, kind, map, button);
        });
        Label title = new Label(screen.shown() + ": pick its " + kind.getSimpleName().toLowerCase(Locale.ROOT));
        title.setStyle("-fx-font-weight: bold;");
        HBox head = new HBox(8, screens, title);
        head.setAlignment(Pos.CENTER_LEFT);

        VBox list = new VBox(2);
        for (Choice choice : choices) {
            boolean pickable = pickable(choice, kind);
            javafx.scene.control.Button row = new javafx.scene.control.Button(rowText(choice, pickable),
                    choice.is(Button.class) ? thumb(services, picture(choice.input())) : null);
            row.setMaxWidth(Double.MAX_VALUE);
            row.setAlignment(Pos.CENTER_LEFT);
            if (choice.strip() != null) VBox.setMargin(row, new Insets(0, 0, 0, 16));
            row.setDisable(!pickable);
            row.setOnAction(e -> pick(ctx, constant, choice.field(), popup, button, map));
            list.getChildren().add(row);
        }

        VBox body = new VBox(6, head);
        Path shot = screen.shot().flatMap(path -> ScreenShots.inResources(resources, path)).orElse(null);
        shot(shot, services.pluginValues(), choices, kind,
                choice -> pick(ctx, constant, choice.field(), popup, button, map)).ifPresent(body.getChildren()::add);
        ScrollPane rows = new ScrollPane(list);
        rows.setFitToWidth(true);
        rows.setMaxHeight(240);
        body.getChildren().add(rows);
        body.setPadding(new Insets(8));
        body.setStyle("-fx-background-color: -fx-background; -fx-border-color: -fx-box-border;");
        body.setPrefWidth(SHOT + 16);
        popup.getContent().add(body);
        Bounds at = button.localToScreen(button.getBoundsInLocal());
        if (at != null) popup.show(button, at.getMinX(), at.getMaxY());
    }

    /** A row's text: the field and what kind of input it is, a strip's or a tree's count of members. */
    static String rowText(Choice choice, boolean pickable) {
        String what = !pickable && choice.is(Strip.class) ? "strip:" : !pickable && choice.is(Tree.class) ? "tree:"
                : InputWords.row(choice.input());
        return choice.field() + "  —  " + what + (info(choice.input()) ? ", info" : "");
    }

    /** Whether {@code input} calls {@code info()}: it only tells, nothing is pressed. */
    private static boolean info(Expr<?> input) {
        return input.as(Input.class).has(Input::info);
    }

    private static void pick(ValueContext ctx, String constant, String field, Popup popup,
                             javafx.scene.control.Button button, MapShape map) {
        Member member = Member.of(constant, field);
        Optional<String> refused = SCREENS.pick(ctx, member);
        refused.ifPresent(ctx.services()::status);
        if (refused.isEmpty()) button.setText(label(map, member) + "  ▾");
        popup.hide();
    }

    /** The screen's shot, each choice with a place boxed on it, a click on a box picking it; empty with no shot. */
    private static Optional<Node> shot(Path file, PluginValues values, List<Choice> choices,
                                       Class<? extends Input> kind, Consumer<Choice> onPick) {
        if (file == null || !Files.isRegularFile(file)) return Optional.empty();
        Size size = ScreenShots.size(file);
        ImageView view = new ImageView(new Image(file.toUri().toString(), SHOT * 2, 0, true, true));
        view.setFitWidth(SHOT);
        view.setPreserveRatio(true);
        Pane pane = new Pane(view);
        Map<String, FrameCut> cuts = values == null ? Map.of() : TemplateUses.cuts(values);
        Map<Choice, Cut> boxes = new LinkedHashMap<>();
        for (Choice choice : choices) {
            if (pickable(choice, kind)) place(choice.input(), cuts, size).ifPresent(c -> boxes.put(choice, c));
        }
        boxes.forEach((choice, cut) -> {
            double scale = SHOT / cut.frameWidth();
            Rect r = cut.place();
            Rectangle box = new Rectangle(r.x() * scale, r.y() * scale, r.width() * scale, r.height() * scale);
            box.setStyle("-fx-fill: transparent; -fx-stroke: -fx-accent; -fx-stroke-width: 2; -fx-cursor: hand;");
            Tooltip.install(box, new Tooltip(choice.field()));
            box.setOnMouseClicked(e -> onPick.accept(choice));
            pane.getChildren().add(box);
        });
        return Optional.of(pane);
    }

    /** Where an input was cut, on a frame {@code frameWidth} wide: what scales its box onto the shot. */
    record Cut(Rect place, int frameWidth) {}

    /**
     * Where {@code input} was cut: the band its pictures' places span, a button's one picture, a strip's members, an
     * area's anchor; empty for a hotkey, for pictures cut nowhere known, and for pictures cut on frames of other
     * widths, whose places do not add up. A cut that names no frame is taken on the shot's.
     */
    static Optional<Cut> place(Expr<?> input, Map<String, FrameCut> cuts, Size shot) {
        Rect band = null;
        int frameWidth = 0;
        for (String id : cut(input)) {
            FrameCut cut = cuts.get(id);
            if (cut == null || cut.place() == null) continue;
            int width = cut.frame() != null ? cut.frame().width() : shot == null ? 0 : shot.width();
            if (band != null && width != frameWidth) return Optional.empty();
            frameWidth = width;
            band = band == null ? cut.place() : span(band, cut.place());
        }
        return band == null || frameWidth <= 0 ? Optional.empty() : Optional.of(new Cut(band, frameWidth));
    }

    private static Rect span(Rect a, Rect b) {
        int x = Math.min(a.x(), b.x());
        int y = Math.min(a.y(), b.y());
        return new Rect(x, y, Math.max(a.x() + a.width(), b.x() + b.width()) - x,
                Math.max(a.y() + a.height(), b.y() + b.height()) - y);
    }

    private static MapShape map(StudioServices services) {
        return ScreenMapRead.shape(services);
    }

    /** The picture {@code id} as a small image; null when its file is missing. */
    private static Node thumb(StudioServices services, String id) {
        Path resources = services.resourcesDir();
        if (resources == null || id == null) return null;
        Path file = TemplateLibrary.fileForName(resources, id);
        if (!Files.isRegularFile(file)) return null;
        int frames = FrameViews.frames(services, id);
        ImageView view = FrameViews.firstFrame(new ImageView(FrameViews.load(file, THUMB, THUMB, frames, true)),
                frames);
        view.setPreserveRatio(true);
        return view;
    }
}
