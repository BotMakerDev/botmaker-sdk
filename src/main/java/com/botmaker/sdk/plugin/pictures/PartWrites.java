// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Traits;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A screen as an edit of the map made it, written field by field as the bot wrote it (2026-12-13, plan
 * {@code 2026-12-13-plugin-expressions.md} phases 5 and 6): the edit still decides what changes on the {@link MapScreen},
 * and each field it changes is rewritten only in the calls that say what changed — a strip's or an area's members and
 * scroll, a tree's nodes and how it scrolls, whether a part marks its screen, what an input's presses said of it, a
 * button's looks, the fact a readout feeds, the setup's ways, way back, kind, shot, tab and looks — its other calls,
 * constants and comments kept. A new field is declared from its value; a field of another kind is declared again.
 */
public final class PartWrites {

    // Only what javac cannot take inline: a factory's arguments read, and an overloaded record name taken off.
    private static final Ref.Of2<Scroll, List<ImageTemplate>, Strip> STRIP_OF = Strip::of;
    private static final Ref.Of2<Area, Scroll, Scrolling> AREA_OF = Scrolling::of;
    private static final Ref.Of1<List<Node>, Tree> TREE_OF = Tree::of;
    private static final Ref.Of2<Tree, Integer, Tree> WHEEL = Tree::wheel;
    private static final Ref.Of2<ScreenVariant, List<Input>, ScreenVariant> INPUTS = ScreenVariant::inputs;
    private static final Ref.Of2<Button, Params.Of<Object, Object>, Button> SPENDS = Button::spends;
    private static final Ref.Of1<Element, Button> BUTTON_OF = Button::of;
    private static final Ref.Of1<ImageTemplate, Button> PICTURE_BUTTON = Button::of;
    private static final Ref.Of1<Element, Mark> ELEMENT_MARK = Mark::of;
    private static final Ref.Of1<Element, Readout> READOUT_OF = Readout::element;
    private static final Ref.Of2<Readout, ShapeField[], Readout> FIELDS = Readout::fields;

    private PartWrites() {}

    /**
     * {@code constant}, the screen {@code was}, written as {@code now} at once, in no step of its own: for a caller
     * inside its own step, or one that puts the screen back. Empty when written, else why not.
     */
    public static Optional<String> screen(StudioServices services, String constant, MapScreen was, MapScreen now) {
        PluginValues values = services.pluginValues();
        if (values == null) return Optional.of("Studio has no source tree open.");
        ScreenFields fields = new ScreenFields(values, constant);
        Optional<String> refused = written(services, fields, was, now);
        return refused.isPresent() || fields.unchanged() ? refused : fields.write();
    }

    /**
     * {@code fields}, the screen {@code was}, queued to be {@code now}. Empty when queued, else why not: a group's part
     * changed (Groups.java holds it), a field or setup the map does not read, or a change no call can say alone.
     */
    public static Optional<String> written(StudioServices services, ScreenFields fields, MapScreen was, MapScreen now) {
        Optional<PartKey.OfGroup> group = Stream.of(was.groupParts().keySet(), now.groupParts().keySet())
                .flatMap(Set::stream)
                .filter(key -> !Objects.equals(was.groupParts().get(key), now.groupParts().get(key))).findFirst();
        if (group.isPresent()) {
            return Optional.of(group.get() + " is the group's, kept in Groups.java: edit the group, not "
                    + fields.constant() + ".");
        }
        Map<String, ScreenPart> had = was.own().parts();
        Map<String, ScreenPart> want = now.own().parts();
        try {
            for (Map.Entry<String, ScreenPart> e : want.entrySet()) {
                ScreenPart before = had.get(e.getKey());
                ScreenPart part = e.getValue();
                if (Objects.equals(before, part)) continue;
                if (before == null || before.getClass() != part.getClass()) {
                    fields.set(e.getKey(), fresh(services, part));
                    continue;
                }
                Optional<? extends Expr<?>> written = fields.field(e.getKey(), before.getClass());
                if (written.isEmpty()) {
                    return Optional.of("Screens." + fields.constant() + "." + e.getKey() + " is written in a way the "
                            + "map does not read: change it in the Java.");
                }
                fields.set(e.getKey(), edited(services, written.get(), before, part));
            }
            for (String field : had.keySet()) {
                if (!want.containsKey(field)) fields.remove(field);
            }
            Setup from = was.own().setup();
            Setup to = now.own().setup();
            if (!from.equals(to)) {
                Optional<Expr<Setup>> setup = fields.setup();
                if (setup.isEmpty()) {
                    return Optional.of("Screens." + fields.constant() + "'s setup is written by hand: change it in "
                            + "the Java.");
                }
                Expr<Setup> looked = looks(setup.get(), fields.constant(), had, want);
                Expr<Setup> made = setup(services, looked, from, to, fields.constant(), want);
                if (!reads(made, fields.constant(), want, to)) {
                    return Optional.of("Screens." + fields.constant() + "'s setup changes in a way this edit cannot "
                            + "write alone: change it in the Java.");
                }
                if (made != setup.get()) fields.setup(made);
            }
            return Optional.empty();
        } catch (Expr.Refused | IllegalArgumentException refused) {
            return Optional.of(refused.getMessage());
        }
    }

    /** {@code written}, the part {@code before}, as {@code part}: only the calls saying what differs rewritten. */
    public static Expr<?> edited(StudioServices services, Expr<?> written, ScreenPart before, ScreenPart part) {
        return switch (part) {
            case Strip s -> written.as(Strip.class).edited(v -> s,
                    x -> traited(services, strip(services, x, (Strip) before, s), Strip.class, (Input) before, s), null);
            case Scrolling a -> written.as(Scrolling.class).edited(v -> a,
                    x -> traited(services, area(services, x, (Scrolling) before, a), Scrolling.class, (Input) before, a),
                    null);
            case Tree t -> written.as(Tree.class).edited(v -> t,
                    x -> traited(services, tree(services, x, (Tree) before, t), Tree.class, (Input) before, t), null);
            case Button b -> written.as(Button.class).edited(v -> b,
                    x -> traited(services, button(services, x, (Button) before, b), Button.class, (Input) before, b),
                    null);
            case Input in -> written.as(Input.class).edited(v -> in,
                    x -> traits(services, x, ((Input) before).traits(), in.traits()), null);
            case Readout r -> written.as(Readout.class).edited(v -> r,
                    x -> readout(services, x, (Readout) before, r), null);
            case Mark m -> written.as(Mark.class)
                    .edited(v -> m, x -> m.isAbsent() ? x.ensure(Mark::absent) : x.remove(Mark::absent), null);
            default -> throw new Expr.Refused("this edit cannot change " + part.getClass().getSimpleName()
                    + " fields: change it in the Java.");
        };
    }

    private static Expr<Mark> marked(Expr<Mark> made, Mark mark) {
        return mark.isAbsent() ? made.ensure(Mark::absent) : made;
    }

    /**
     * {@code part}, new to its screen, as its factory's call and the calls saying the rest ({@code Button.of(Pictures.GO)
     * .tried()}): a value a run built has no Java of its own to write. Else the value itself, for the grammar to write.
     */
    public static Expr<?> fresh(StudioServices services, ScreenPart part) {
        try {
            Expr<?> made = switch (part) {
                case Scrolling a -> {
                    Scrolling bare = Scrolling.of(a.box(), a.scroll());
                    yield edited(services, Expr.call(AREA_OF, Expr.of(a.box()), Expr.of(a.scroll())), bare, a);
                }
                case Strip s -> {
                    Strip bare = Strip.of(s.scroll(), s.members());
                    yield edited(services, Expr.call(STRIP_OF, Expr.of(s.scroll()), pictures(services, s.members())),
                            bare, s);
                }
                case Button b when b.isElement() -> edited(services,
                        Expr.call(BUTTON_OF, SdkExprs.element(services, b.element())), Button.of(b.element()), b);
                case Button b when b.picture() != null && b.beside() == null -> edited(services,
                        Expr.call(PICTURE_BUTTON, SdkExprs.picture(services, b.picture().id())),
                        Button.of(b.picture()), b);
                // An absent mark too: Mark.of(Pictures.ARROW).absent() (GoogleSignIn's two-step list, 2026-12-15).
                case Mark m when m.picture() != null -> marked(
                        Expr.call(SetupExprs.MARK_OF, SdkExprs.picture(services, m.picture().id())), m);
                case Mark m when m.element() != null -> marked(
                        Expr.call(ELEMENT_MARK, SdkExprs.element(services, m.element())), m);
                default -> Expr.of(part);
            };
            // Kept only when it reads as the part: a call it cannot read here may have lost what no call above says.
            return SdkExprs.value(made).filter(part::equals).isPresent() ? made : Expr.of(part);
        } catch (Expr.Refused | IllegalArgumentException notSaid) {
            return Expr.of(part);
        }
    }

    /**
     * {@code to}, the setup of {@code constant}, new to the map with its fields {@code parts}, as {@code Setup.named(…)}
     * and the calls saying the rest ({@code .start()}, its ways in, its back). Else the value itself.
     */
    public static Expr<Setup> fresh(StudioServices services, String constant, Setup to,
                                    Map<String, ? extends ScreenPart> parts) {
        try {
            Setup bare = Setup.named(to.name());
            Expr<Setup> x = Expr.call(SetupExprs.NAMED, Expr.of(to.name()));
            if (to.isStart()) {
                x = SetupExprs.start(x, true);
                bare = bare.start();
            }
            Map<String, ScreenPart> want = Map.copyOf(parts);
            x = setup(services, x, bare, to, constant, want);
            Setup read = followed(x, constant, want);
            if (to.equals(read)) return x;
        } catch (Expr.Refused | IllegalArgumentException notSaid) {
            // Said by its value below.
        }
        return Expr.of(to);
    }

    /** A strip's members and scroll, both its factory's arguments: made again, its scroll kept as written if it stays. */
    private static Expr<Strip> strip(StudioServices services, Expr<Strip> x, Strip before, Strip now) {
        if (before.members().equals(now.members()) && Objects.equals(before.scroll(), now.scroll())) return x;
        List<Expr<?>> args = x.args(STRIP_OF);
        Expr<Scroll> scroll = args.size() == 2 && Objects.equals(before.scroll(), now.scroll())
                ? args.getFirst().as(Scroll.class) : Expr.of(now.scroll());
        return x.made(Strip::of, scroll, pictures(services, now.members()));
    }

    /** An area's members, places, scroll and axes, each written only when it changed. */
    private static Expr<Scrolling> area(StudioServices services, Expr<Scrolling> x, Scrolling before, Scrolling now) {
        Expr<Scrolling> made = x;
        if (!before.members().equals(now.members())) {
            made = made.setOrRemove(Scrolling::members, now.members().isEmpty() ? null
                    : pictures(services, now.members()));
        }
        if (!before.places().equals(now.places())) {
            made = made.setOrRemove(Scrolling::places, now.places().isEmpty() ? null
                    : Expr.list(now.places().stream().map(Expr::of).toList()));
        }
        if (!Objects.equals(before.scroll(), now.scroll()) || !Objects.equals(before.box(), now.box())) {
            List<Expr<?>> args = made.args(AREA_OF);
            if (args.size() != 2) throw new Expr.Refused("its area is made in a way this edit cannot move or scroll "
                    + "otherwise: change it in the Java.");
            made = made.made(Scrolling::of,
                    Objects.equals(before.box(), now.box()) ? args.getFirst().as(Area.class) : Expr.of(now.box()),
                    Objects.equals(before.scroll(), now.scroll()) ? args.get(1).as(Scroll.class)
                            : Expr.of(now.scroll()));
        }
        if (!Objects.equals(before.axes(), now.axes())) {
            made = made.setOrRemove(Scrolling::axes, now.axes() == null ? null : Expr.of(now.axes()));
        }
        // What a survey measures: its content or views, the grid of them, and whether it ends.
        if (!Objects.equals(before.content(), now.content())) {
            made = made.setOrRemove(Scrolling::content, now.content() == null ? null : Expr.of(now.content()));
        }
        if (before.wide() != now.wide()) {
            made = made.setOrRemove(Scrolling::wide, now.wide() == 1 ? null : Expr.of(now.wide()));
        }
        if (before.tall() != now.tall()) {
            made = made.setOrRemove(Scrolling::tall, now.tall() == 1 ? null : Expr.of(now.tall()));
        }
        if (before.isEndless() != now.isEndless()) {
            made = now.isEndless() ? made.ensure(Scrolling::endless) : made.remove(Scrolling::endless);
        }
        if (!Objects.equals(before.views(), now.views())) {
            made = made.setOrRemove(Scrolling::views, now.views() == null ? null : Expr.of(now.views()));
        }
        if (before.columns() != now.columns()) {
            made = made.setOrRemove(Scrolling::columns, now.columns() == 1 ? null : Expr.of(now.columns()));
        }
        if (before.rows() != now.rows()) {
            made = made.setOrRemove(Scrolling::rows, now.rows() == 1 ? null : Expr.of(now.rows()));
        }
        return made;
    }

    /** A tree's nodes, each node it kept as written, and how it scrolls, each written only when it changed. */
    private static Expr<Tree> tree(StudioServices services, Expr<Tree> x, Tree before, Tree now) {
        Expr<Tree> made = x;
        if (!before.nodes().equals(now.nodes())) {
            List<Expr<?>> args = x.args(TREE_OF);
            List<Expr<?>> had = args.size() == 1 ? args.getFirst().elements() : List.of();
            made = made.made(Tree::of, Expr.list(now.nodes().stream().map(n -> node(services, had, n)).toList()));
        }
        if (before.isDragged() != now.isDragged()) {
            made = now.isDragged() ? made.ensure(Tree::dragged) : made.remove(Tree::dragged);
        }
        if (before.wheel() != now.wheel()) {
            made = now.wheel() == 0 ? made.remove(WHEEL) : made.set(Tree::wheel, Expr.of(now.wheel()));
        }
        return made;
    }

    /** {@code node} as the bot wrote the node of its picture in {@code had}, its lines and offsets rewritten; else new. */
    private static Expr<Node> node(StudioServices services, List<Expr<?>> had, Node node) {
        if (node.picture() == null) return Expr.of(node);
        for (Expr<?> element : had) {
            Node was = readable(element, Node.class);
            if (was == null || was.picture() == null || !was.picture().id().equals(node.picture().id())) continue;
            Expr<Node> written = element.as(Node.class);
            return was.equals(node) ? written : written.edited(v -> node, x -> steps(services, x, was, node), null);
        }
        return steps(services, Expr.call(Node::of, SdkExprs.picture(services, node.picture().id())),
                Node.of(node.picture()), node);
    }

    /** {@code x}, the node {@code was}, with {@code now}'s lines and offsets. */
    private static Expr<Node> steps(StudioServices services, Expr<Node> x, Node was, Node now) {
        Expr<Node> made = x;
        if (!was.after().equals(now.after())) {
            made = made.setOrRemove(Node::after, now.after().isEmpty() ? null : pictures(services, now.after()));
        }
        if (!was.beside().equals(now.beside())) {
            made = made.setOrRemove(Node::beside, now.beside().isEmpty() ? null
                    : Expr.list(now.beside().stream().map(Expr::of).toList()));
        }
        return made;
    }

    /** A button's marking, its looks (each new one put in place of its picture's or added last), copies, look-alikes. */
    private static Expr<Button> button(StudioServices services, Expr<Button> x, Button before, Button now) {
        Expr<Button> made = x;
        // A row button moved onto a shape's new row element.
        if (before.isElement() && now.isElement() && !before.element().equals(now.element()) && made.has(BUTTON_OF)) {
            made = made.made(BUTTON_OF, SdkExprs.element(services, now.element()));
        }
        if (before.isMarking() != now.isMarking() || before.isAbsent() != now.isAbsent()) {
            Expr<Button> told = made.remove(Button::marking).remove(Button::absent).remove(Button::unmarked);
            made = now.isMarking() ? told.add(Button::marking) : now.isAbsent() ? told.add(Button::absent) : told;
        }
        if (!before.looks().equals(now.looks())) made = looks(services, made, before.looks(), now.looks());
        // Its cost said by .free() or .spends(…): taken off, so the verdict written after it is the only one.
        if (!before.traits().verdict().equals(now.traits().verdict())) made = made.remove(Button::free).remove(SPENDS);
        if (before.repeats() != now.repeats()) {
            made = now.repeats() ? made.ensure(Button::repeated) : made.remove(Button::repeated);
        }
        if (!before.unlike().equals(now.unlike())) {
            made = made.setOrRemove(Button::unlike, now.unlike().isEmpty() ? null : pictures(services, now.unlike()));
        }
        return made;
    }

    /**
     * {@code x}'s looks, {@code was}, as {@code now}: each new one put in place of its picture's or added last, when
     * that makes them; else the list written again, each look it kept as the bot wrote it.
     */
    private static Expr<Button> looks(StudioServices services, Expr<Button> x, List<Look> was, List<Look> now) {
        List<Look> added = new ArrayList<>(was);
        Expr<Button> made = x;
        for (Look look : now) {
            if (was.contains(look)) continue;
            made = InputExprs.withLook(made, look(services, look));
            int at = added.stream().map(l -> l.picture().id()).toList().indexOf(look.picture().id());
            if (at >= 0) added.set(at, look);
            else added.add(look);
        }
        if (added.equals(now)) return made;
        List<Expr<?>> had = x.arg(InputExprs.LOOKS).map(Expr::elements).orElse(List.of());
        if (had.size() != was.size()) {
            throw new Expr.Refused("its looks are not written in a List.of(…) of its looks: change them in the Java.");
        }
        List<Expr<Look>> list = now.stream()
                .map(l -> was.contains(l) ? had.get(was.indexOf(l)).as(Look.class) : look(services, l)).toList();
        return x.setOrRemove(InputExprs.LOOKS, list.isEmpty() ? null : Expr.list(list));
    }

    /** {@code look} as its factory call, its picture as the bot names it: {@code Look.of(Pictures.OK, State.DISABLED)}. */
    private static Expr<Look> look(StudioServices services, Look look) {
        return Expr.call(Look::of, SdkExprs.picture(services, look.picture().id()), Expr.of(look.state()));
    }

    /** A readout's marking and the fact it feeds, how long a reading of it holds. */
    private static Expr<Readout> readout(StudioServices services, Expr<Readout> x, Readout before, Readout now) {
        Expr<Readout> made = x;
        // A shape saved again: its rows' element and the fields read on each, the readout's other calls kept.
        if (!Objects.equals(before.element(), now.element())) {
            // Read off another kind of thing (a picture's copies, or none): the shape saved again replaces it whole.
            if (before.element() == null || now.element() == null || !made.has(READOUT_OF)) return Expr.of(now);
            made = made.made(READOUT_OF, SdkExprs.element(services, now.element()));
        }
        if (!before.fields().equals(now.fields())) {
            made = made.remove(FIELDS);
            if (!now.fields().isEmpty()) made = made.add(FIELDS, now.fields().stream().map(Expr::of).toList());
        }
        if (before.isMarking() != now.isMarking() || before.isAbsent() != now.isAbsent()) {
            Expr<Readout> told = made.remove(Readout::marking).remove(Readout::absent).remove(Readout::unmarked);
            made = now.isMarking() ? told.add(Readout::marking) : now.isAbsent() ? told.add(Readout::absent) : told;
        }
        if (!Objects.equals(before.fact(), now.fact())) {
            made = made.setOrRemove(Readout::into, now.fact() == null ? null : fact(now.fact()));
        }
        if (!Objects.equals(before.staleAfter(), now.staleAfter())) {
            made = made.setOrRemove(Readout::staleAfter, SetupExprs.plain(now.staleAfter()));
        }
        return made;
    }

    /** {@code fact}, a method reference of a {@code @Facts} group, as {@code Readout.into} takes it. */
    @SuppressWarnings("unchecked")
    private static Expr<Params.Of<Object, Object>> fact(Params.Of<?, ?> fact) {
        return (Expr<Params.Of<Object, Object>>) (Expr<?>) Expr.of(fact);
    }

    /** {@code x}, a {@code type}, with what {@code now}'s presses said of it in place of what {@code before}'s did. */
    private static <T extends Input> Expr<T> traited(StudioServices services, Expr<T> x, Class<T> type, Input before,
                                                     Input now) {
        return before.traits().equals(now.traits()) ? x
                : traits(services, x.as(Input.class), before.traits(), now.traits()).as(type);
    }

    /**
     * {@code x} saying {@code now} of itself rather than {@code was}: what a press settled (tried, leaving, failed,
     * never, locked) written again from untried, a verdict, only telling, coming and going, each only when it changed.
     */
    private static Expr<Input> traits(StudioServices services, Expr<Input> x, Traits was, Traits now) {
        Expr<Input> made = x;
        String never = never(now);
        if (was.isTried() != now.isTried() || was.isLeaving() != now.isLeaving()
                || !Objects.equals(was.failed(), now.failed()) || !Objects.equals(never(was), never)
                || !Objects.equals(was.locked(), now.locked())) {
            made = InputExprs.untried(made);
            if (now.isTried()) made = made.add(InputExprs.TRIED);
            if (now.isLeaving()) made = made.add(InputExprs.LEAVING);
            if (now.failed() != null) made = made.add(InputExprs.FAILED, Expr.of(now.failed()));
            if (never != null) made = made.add(InputExprs.NEVER, Expr.of(never));
            if (now.locked() != null) {
                made = made.add(InputExprs.LOCKED, SdkExprs.picture(services, now.locked().id()));
            }
        }
        if (!(now.verdict() instanceof Verdict.Never) && !Objects.equals(was.verdict(), now.verdict())) {
            made = made.setOrRemove(InputExprs.VERDICT, now.verdict() == Verdict.NONE ? null : Expr.of(now.verdict()));
        }
        if (was.isInfo() != now.isInfo()) made = InputExprs.info(made, now.isInfo());
        if (!Objects.equals(was.when(), now.when())) made = InputExprs.when(made, now.when());
        // A when taken off may leave it at times all the same; sometimes says that alone, when none is left.
        if (now.when() == null && (was.isOccasional() != now.isOccasional() || was.when() != null)) {
            made = InputExprs.sometimes(made, now.isOccasional());
        }
        return made;
    }

    private static String never(Traits traits) {
        return traits.verdict() instanceof Verdict.Never(String why) ? why : null;
    }

    /**
     * The setup {@code x}, read as {@code was}, written as {@code to}: its ways in, way back, popup, load time, shot,
     * selected tab and looks, each only when it changed. What else differs is left for {@link #reads} to refuse.
     */
    private static Expr<Setup> setup(StudioServices services, Expr<Setup> x, Setup was, Setup to, String constant,
                                     Map<String, ScreenPart> want) {
        Expr<Setup> made = x;
        if (!Objects.equals(was.from(), to.from()) || !was.alsoFrom().equals(to.alsoFrom())) {
            made = SetupExprs.ways(services, made, s -> s.fromWay(to.from()).alsoFrom(to.alsoFrom()));
        }
        if (!Objects.equals(was.back(), to.back())) {
            made = SetupExprs.value(made, SetupExprs.BACK, s -> s.back(to.back()),
                    to.back() == null ? null : SdkExprs.reference(services, to.back()));
        }
        if (!Objects.equals(was.backTo(), to.backTo())) {
            made = SetupExprs.value(made, SetupExprs.BACK_TO, s -> s.backTo(to.backTo()),
                    to.backTo() == null ? null : SdkExprs.screen(services, to.backTo()));
        }
        if (was.isPopup() != to.isPopup()) made = SetupExprs.popup(made, to.isPopup());
        if (!Objects.equals(was.takes(), to.takes())) {
            made = SetupExprs.value(made, Setup::takes, s -> s.takes(to.takes()), SetupExprs.plain(to.takes()));
        }
        if (!Objects.equals(was.shot(), to.shot())) {
            made = SetupExprs.value(made, Setup::shot, s -> s.shot(to.shot()), SetupExprs.plain(to.shot()));
        }
        if (!was.groups().equals(to.groups())) {
            made = SetupExprs.value(made, Setup::has, s -> s.has(to.groups()), to.groups().isEmpty() ? null
                    : Expr.list(to.groups().stream().map(g -> SdkExprs.group(services, g)).toList()));
        }
        if (!Objects.equals(was.selected(), to.selected())) {
            made = SetupExprs.value(made, Setup::selected, s -> s.selected(to.selected()),
                    to.selected() == null ? null : SdkExprs.reference(services, to.selected()));
        }
        // Read with its references following the new fields, as reads checks it: a look naming a changed field is kept.
        Setup at = followed(made, constant, want);
        if (at != null && !at.variants().equals(to.variants())) made = variants(made, at.variants(), to.variants());
        return made;
    }

    /**
     * The setup {@code x}'s looks, read as {@code was}, as {@code to}: each look kept as written, a changed or new one
     * written from its value.
     *
     * @throws Expr.Refused when its looks are not written as a list of looks
     */
    private static Expr<Setup> variants(Expr<Setup> x, List<ScreenVariant> was, List<ScreenVariant> to) {
        List<Expr<?>> had = x.arg(SetupExprs.VARIANTS).map(Expr::elements).orElse(List.of());
        if (had.size() != was.size()) {
            throw new Expr.Refused("its looks are not written in a List.of(…) of its looks: change them in the Java.");
        }
        List<Expr<ScreenVariant>> now = new ArrayList<>();
        for (ScreenVariant variant : to) {
            int at = was.indexOf(variant);
            now.add(at >= 0 ? had.get(at).as(ScreenVariant.class) : shot(had, was, variant));
        }
        return x.setOrRemove(SetupExprs.VARIANTS, now.isEmpty() ? null : Expr.list(now));
    }

    /**
     * {@code variant} as the look of its name in {@code had} (read as {@code was}) wrote it, when only its shot differs:
     * that call rewritten alone. Else written from its value.
     */
    private static Expr<ScreenVariant> shot(List<Expr<?>> had, List<ScreenVariant> was, ScreenVariant variant) {
        for (int i = 0; i < was.size(); i++) {
            if (!was.get(i).name().equals(variant.name())) continue;
            if (!was.get(i).shot(variant.shot()).equals(variant)) break;
            try {
                return had.get(i).as(ScreenVariant.class).edited(v -> variant,
                        x -> x.setOrRemove(ScreenVariant::shot, SetupExprs.plain(variant.shot())), null);
            } catch (Expr.Refused refused) {
                break;
            }
        }
        return Expr.of(variant);
    }

    /**
     * Whether the setup {@code x} reads as {@code to}: as it evaluates, or with its references to {@code constant}'s
     * fields reading their new values. True when it cannot be read here, so nothing checks it.
     */
    private static boolean reads(Expr<Setup> x, String constant, Map<String, ScreenPart> want, Setup to) {
        try {
            if (to.equals(x.value())) return true;
        } catch (Expr.Unreadable unread) {
            return true;
        }
        Setup followed = followed(x, constant, want);
        return followed == null || followed.equals(to);
    }

    /**
     * The setup {@code x} with its looks' inputs following the fields as {@code MapScreen.looksSwapping} does: a look's
     * reference to a field stays while the field does (it reads the field's new value by itself) and goes with it; an
     * input written inline that equals a field's old value becomes its new one, or goes with it.
     */
    private static Expr<Setup> looks(Expr<Setup> x, String constant, Map<String, ScreenPart> had,
                                     Map<String, ScreenPart> want) {
        Optional<Expr<List<ScreenVariant>>> variants = x.arg(SetupExprs.VARIANTS);
        if (variants.isEmpty()) return x;
        List<Expr<ScreenVariant>> kept = new ArrayList<>();
        boolean changed = false;
        for (Expr<?> element : variants.get().elements()) {
            Expr<ScreenVariant> variant = element.as(ScreenVariant.class);
            List<Expr<?>> inputs = variant.arg(INPUTS).map(Expr::elements).orElse(List.of());
            List<Expr<Input>> left = new ArrayList<>();
            boolean moved = false;
            for (Expr<?> input : inputs) {
                Optional<String> field = field(input, constant);
                if (field.isPresent()) {
                    if (want.containsKey(field.get())) left.add(input.as(Input.class));
                    else moved = true;
                    continue;
                }
                Input value = readable(input, Input.class);
                Optional<String> swapped = value == null ? Optional.empty() : had.entrySet().stream()
                        .filter(e -> value.equals(e.getValue()) && !value.equals(want.get(e.getKey())))
                        .map(Map.Entry::getKey).findFirst();
                if (swapped.isEmpty()) {
                    left.add(input.as(Input.class));
                } else {
                    moved = true;
                    if (want.get(swapped.get()) instanceof Input now) left.add(Expr.of(now));
                }
            }
            changed |= moved;
            kept.add(moved ? variant.set(ScreenVariant::inputs, Expr.list(left)) : variant);
        }
        return changed ? x.set(SetupExprs.VARIANTS, Expr.list(kept)) : x;
    }

    /**
     * What the setup {@code x} reads as once the fields are {@code want}: its references to {@code constant}'s fields
     * read their new values. Null when it cannot be read here, so nothing checks it.
     */
    private static Setup followed(Expr<Setup> x, String constant, Map<String, ScreenPart> want) {
        try {
            Setup setup = x.value();
            Optional<Expr<List<ScreenVariant>>> variants = x.arg(SetupExprs.VARIANTS);
            if (variants.isEmpty()) return setup;
            List<ScreenVariant> looks = new ArrayList<>();
            for (Expr<?> element : variants.get().elements()) {
                Expr<ScreenVariant> variant = element.as(ScreenVariant.class);
                List<Input> inputs = new ArrayList<>();
                for (Expr<?> input : variant.arg(INPUTS).map(Expr::elements).orElse(List.of())) {
                    Optional<String> field = field(input, constant);
                    inputs.add(field.isPresent() && want.get(field.get()) instanceof Input now ? now
                            : (Input) input.value());
                }
                looks.add(variant.value().inputs(inputs));
            }
            return setup.variants(looks);
        } catch (Expr.Unreadable unread) {
            return null;
        }
    }

    /** The field of {@code constant} {@code input} names, {@code Screens.HOME.buy} or {@code HOME.buy}: buy. */
    private static Optional<String> field(Expr<?> input, String constant) {
        return input.label().flatMap(l -> Stream.of("Screens." + constant + ".", constant + ".")
                .filter(p -> l.startsWith(p) && l.indexOf('.', p.length()) < 0)
                .map(p -> l.substring(p.length())).findFirst());
    }

    /** {@code pictures} as the bot names them, {@code List.of(Pictures.TAVERN, Pictures.ARENA)}. */
    private static Expr<List<ImageTemplate>> pictures(StudioServices services, List<ImageTemplate> pictures) {
        return Expr.list(pictures.stream().map(p -> SdkExprs.picture(services, p.id())).toList());
    }

    /** What {@code x} evaluates to as a {@code type}; null when it is another or cannot be read here. */
    private static <E> E readable(Expr<?> x, Class<E> type) {
        try {
            Object value = x.value();
            return type.isInstance(value) ? type.cast(value) : null;
        } catch (Expr.Unreadable unread) {
            return null;
        }
    }
}
