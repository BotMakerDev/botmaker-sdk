// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.plugin.pictures.ScreenFields;
import com.botmaker.sdk.plugin.pictures.SdkExprs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A screen as an edit of the map made it, written field by field as the bot wrote it (2026-12-13, plan
 * {@code 2026-12-13-plugin-expressions.md} phase 5): the edit still decides what changes on the {@link MapScreen}, and
 * each field it changes is rewritten only in the calls that say what changed — a strip's or an area's members and scroll,
 * a tree's nodes and how it scrolls, whether a part marks its screen — its other calls, constants and comments kept. A new
 * field is declared from its value; a field of another kind is declared again.
 */
final class PartWrites {

    // Only what javac cannot take inline: a factory's arguments read, and an overloaded record name taken off.
    private static final Ref.Of2<Scroll, List<ImageTemplate>, Strip> STRIP_OF = Strip::of;
    private static final Ref.Of2<Area, Scroll, Scrolling> AREA_OF = Scrolling::of;
    private static final Ref.Of1<List<Node>, Tree> TREE_OF = Tree::of;
    private static final Ref.Of2<Tree, Integer, Tree> WHEEL = Tree::wheel;
    private static final Ref.Of2<ScreenVariant, List<Input>, ScreenVariant> INPUTS = ScreenVariant::inputs;

    private PartWrites() {}

    /**
     * {@code fields}, the screen {@code was}, queued to be {@code now}. Empty when queued, else why not: a group's part
     * changed (Groups.java holds it), a field or setup the map does not read, or a change no call can say alone.
     */
    static Optional<String> written(StudioServices services, ScreenFields fields, MapScreen was, MapScreen now) {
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
                    fields.set(e.getKey(), Expr.of(part));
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
            Setup to = now.own().setup();
            if (!was.own().setup().equals(to)) {
                Optional<Expr<Setup>> setup = fields.setup();
                if (setup.isEmpty()) {
                    return Optional.of("Screens." + fields.constant() + "'s setup is written by hand: change it in "
                            + "the Java.");
                }
                Expr<Setup> looked = looks(setup.get(), fields.constant(), had, want);
                Setup reads = followed(looked, fields.constant(), want);
                if (reads != null && !reads.equals(to)) {
                    return Optional.of("Screens." + fields.constant() + "'s setup changes in a way this edit cannot "
                            + "write alone: change it in the Java.");
                }
                if (looked != setup.get()) fields.setup(looked);
            }
            return Optional.empty();
        } catch (Expr.Refused | IllegalArgumentException refused) {
            return Optional.of(refused.getMessage());
        }
    }

    /** {@code written}, the part {@code before}, as {@code part}: only the calls saying what differs rewritten. */
    static Expr<?> edited(StudioServices services, Expr<?> written, ScreenPart before, ScreenPart part) {
        return switch (part) {
            case Strip s -> written.as(Strip.class).edited(v -> s, x -> strip(services, x, (Strip) before, s), null);
            case Scrolling a -> written.as(Scrolling.class)
                    .edited(v -> a, x -> area(services, x, (Scrolling) before, a), null);
            case Tree t -> written.as(Tree.class).edited(v -> t, x -> tree(services, x, (Tree) before, t), null);
            case Button b -> written.as(Button.class).edited(v -> b, x -> {
                Expr<Button> told = x.remove(Button::marking).remove(Button::absent).remove(Button::unmarked);
                return b.isMarking() ? told.add(Button::marking) : b.isAbsent() ? told.add(Button::absent) : told;
            }, null);
            case Readout r -> written.as(Readout.class).edited(v -> r, x -> {
                Expr<Readout> told = x.remove(Readout::marking).remove(Readout::absent).remove(Readout::unmarked);
                return r.isMarking() ? told.add(Readout::marking) : r.isAbsent() ? told.add(Readout::absent) : told;
            }, null);
            case Mark m -> written.as(Mark.class)
                    .edited(v -> m, x -> m.isAbsent() ? x.ensure(Mark::absent) : x.remove(Mark::absent), null);
            default -> throw new Expr.Refused("this edit cannot change " + part.getClass().getSimpleName()
                    + " fields: change it in the Java.");
        };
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
        if (!Objects.equals(before.scroll(), now.scroll())) {
            List<Expr<?>> args = made.args(AREA_OF);
            if (args.size() != 2) throw new Expr.Refused("its area is made in a way this edit cannot scroll otherwise: "
                    + "change it in the Java.");
            made = made.made(Scrolling::of, args.getFirst().as(Area.class), Expr.of(now.scroll()));
        }
        if (!Objects.equals(before.axes(), now.axes())) {
            made = made.setOrRemove(Scrolling::axes, now.axes() == null ? null : Expr.of(now.axes()));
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
