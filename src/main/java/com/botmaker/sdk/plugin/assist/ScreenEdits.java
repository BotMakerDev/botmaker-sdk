// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Component;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.source.PluginValues.RecordOf;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.plugin.pictures.InputExprs;
import com.botmaker.sdk.plugin.pictures.PartWrites;
import com.botmaker.sdk.plugin.pictures.ScreenFields;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Beside;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Grid;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Node;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Resend;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.signin.Refusal;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Typing;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.RestTime;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The map edited by hand from 🗺 Screens' side panel: what the assistant's tools record by trying, set by the user
 * instead (the user's call, 2026-10-15): an input's result, purpose, never, lock or coming and going, an input removed
 * or made the way back, a screen renamed, made a popup, taken back, deleted or given a new shot, pictures the bot has
 * put on a screen, a marker or a picture it never shows added or taken off, a screen added under another without
 * trying its way in, a way in or a way back taken off, and when a way, an input or a look is there, and where a card
 * sits on the map. An input is named by its field ({@code beerBuy}). The assistant's edit_map does each by the same
 * method ({@link MapEdits}). Each answers in a sentence what it wrote, or why it did not. On the FX thread, except
 * {@link #retakeShot}, which reads the game, and {@link #addMarker} and {@link #removeMarker}, which read every shot.
 */
public final class ScreenEdits {

    /** How an answer begins when nothing was written. */
    public static final String NOT_WRITTEN = "Not written: ";

    /** The longest text a field types: a search, a name, a line of chat. */
    public static final int LONGEST_TEXT = 500;

    /** The longest name a text's constant is given from the text. */
    private static final int TEXT_NAME_LENGTH = 32;

    private static final ManagedSet<Words> TEXTS = ManagedSet.of(SdkValues.TEXTS);

    private static final ManagedSet<DigitSet> DIGITS = ManagedSet.of(SdkValues.DIGITS);

    /** The longest a button or a hotkey is held, as 🗺's spinners offer: past it the game is held, not pressed. */
    public static final Duration LONGEST_HOLD = Duration.ofMinutes(1);

    private ScreenEdits() {}

    /**
     * {@code constant}'s field {@code field} as {@code change} edits it as the bot wrote it (2026-12-13): only the calls
     * it changes are rewritten ({@link InputExprs}). The answer says what was written, or {@link #NOT_WRITTEN} and why.
     */
    public static String editInput(StudioServices services, String constant, String field,
                                   UnaryOperator<Expr<Input>> change) {
        return said(ScreenBook.edit(services, constant, inputOf(constant, field, Input.class, change)),
                "Noted: " + field + ".");
    }

    /**
     * Takes {@code constant}'s field {@code field} off it: a button's picture off its strips (one left empty goes),
     * trees and areas, an area's place for it, and a look naming it, each as the bot wrote them otherwise.
     */
    public static String removeInput(StudioServices services, String constant, String field) {
        return said(editParts(services, constant, s -> s.withoutInput(field)), field + " is off " + constant + ".");
    }

    /** {@code input}, as the bot writes it, declared as {@code constant}'s new field {@code field}. */
    public static String addInput(StudioServices services, String constant, String field, Expr<? extends Input> input) {
        return said(ScreenBook.edit(services, constant, fields -> {
            fields.add(field, input);
            return Optional.empty();
        }), "Noted: " + field + ".");
    }

    /**
     * Makes {@code strip} one of {@code constant}'s strips, as its field {@code field} (null: a new one named from its
     * first member), in place of every strip that holds one of its members; a strip of no members (or 0 notches) takes
     * those strips off, their buttons looked for at their places.
     */
    public static String setStrip(StudioServices services, String constant, String field, Strip strip) {
        boolean off = strip.members().isEmpty() || strip.scroll() == null || !strip.scroll().moves();
        String names = strip.members().stream().map(ImageTemplate::id).collect(Collectors.joining(", "));
        return said(editParts(services, constant, s -> withStrip(s, field, strip, off)),
                off ? "The strip is off " + constant + ": its buttons are looked for at their places."
                        : constant + " has a strip of " + names + ", each found anywhere along it and scrolled to by "
                        + strip.scroll().label() + " over another that shows.");
    }

    /** {@code screen} without any strip holding one of {@code strip}'s members, and {@code strip} last unless {@code off}. */
    static MapScreen withStrip(MapScreen screen, String field, Strip strip, boolean off) {
        MapScreen now = screen;
        Strip had = null;
        String hadField = null;
        for (Map.Entry<String, Strip> held : screen.strips().entrySet()) {
            if (held.getKey().equals(field) || strip.members().stream().anyMatch(held.getValue()::has)) {
                if (had == null) {
                    had = held.getValue();
                    hadField = held.getKey();
                }
                now = now.withoutInput(held.getKey());
            }
        }
        // A button is in one strip or one tree.
        for (Map.Entry<String, Tree> held : screen.trees().entrySet()) {
            if (strip.members().stream().anyMatch(held.getValue()::has)) now = now.withoutInput(held.getKey());
        }
        now = letGo(now, strip.members());
        if (off) return now;
        // The strip it replaces keeps its field and what it says of its members: only its members and scroll change,
        // and a scroll not measured that goes the same way keeps what Discovery measured of the old one.
        Strip made = had == null ? strip : had.members(strip.members()).scroll(kept(had.scroll(), strip.scroll()));
        String name = hadField != null ? hadField : field != null && !now.inputs().containsKey(field) ? field
                : now.fieldFor((strip.members().isEmpty() ? "" : strip.members().getFirst().id()) + " strip");
        return now.withInput(name, made);
    }

    /**
     * Makes {@code area} one of {@code constant}'s areas, holding its members until a survey places them (2026-11-28):
     * as its field {@code field} (null: the area that held one of them already, else one named from its first), in
     * place of every strip or tree holding one of them. Its buttons are looked for by scrolling it.
     */
    public static String setHeld(StudioServices services, String constant, String field, Scrolling area) {
        String names = area.members().stream().map(ImageTemplate::id).collect(Collectors.joining(", "));
        return said(editParts(services, constant, s -> withHeld(s, field, area)),
                constant + " has an area holding " + names + ", each looked for by " + area.scroll().label()
                        + " until survey_area places it in the area's content.");
    }

    /**
     * {@code screen} without any strip or tree holding one of {@code area}'s members, and {@code area} holding them.
     * An area that held one already keeps its field, box and content and holds them now; another lets them go.
     */
    static MapScreen withHeld(MapScreen screen, String field, Scrolling area) {
        // The area that held one of them already, or of that field, before the strips and areas let them go.
        String hadField = screen.areas().entrySet().stream()
                .filter(e -> e.getKey().equals(field) || area.members().stream().anyMatch(e.getValue()::has))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        MapScreen now = withStrip(screen, field, Strip.of(area.scroll(), area.members()), true);
        if (hadField != null) {
            Scrolling had = now.areas().get(hadField);
            // One not surveyed yet scrolls as asked; a surveyed one keeps the way its views or content were taken.
            Scrolling made = AreaPlaces.surveyed(had) ? had :had.scroll(kept(had.scroll(), area.scroll())).axes(area.axes());
            return now.withInput(hadField, made.members(area.members()));
        }
        String name = field != null && !now.inputs().containsKey(field) ? field
                : now.fieldFor((area.members().isEmpty() ? "" : area.members().getFirst().id()) + " area");
        return now.withInput(name, area);
    }

    /** {@code screen} with each area holding one of {@code members} unplaced letting it go: it is grouped elsewhere. */
    static MapScreen letGo(MapScreen screen, List<ImageTemplate> members) {
        MapScreen now = screen;
        for (Map.Entry<String, Scrolling> held : screen.areas().entrySet()) {
            Scrolling area = held.getValue();
            if (members.stream().noneMatch(area::has)) continue;
            now = now.withInput(held.getKey(), area.members(area.members().stream()
                    .filter(m -> members.stream().noneMatch(g -> g.id().equals(m.id()))).toList()));
        }
        return now;
    }

    /** {@code now}, or {@code had} when {@code now} is a scroll not measured yet that goes the way {@code had} goes. */
    private static Scroll kept(Scroll had, Scroll now) {
        boolean unmeasured = now.step() == 0 && now.settle().equals(Scroll.SETTLE) && now.most() == Scroll.MOST;
        boolean same = had != null && had.notches() == now.notches() && had.drag() == now.drag()
                && had.px() == now.px() && had.time().equals(now.time());
        return unmeasured && same ? had : now;
    }

    /**
     * Makes {@code tree} one of {@code constant}'s trees, as its field {@code field} (null: a new one named from its
     * first node), in place of every strip or tree that holds one of its nodes; a tree of no nodes takes those off,
     * their buttons looked for at their places.
     */
    public static String setTree(StudioServices services, String constant, String field, Tree tree) {
        String names = tree.members().stream().map(ImageTemplate::id).collect(Collectors.joining(", "));
        String scrolled = tree.isDragged() ? "dragged" : tree.wheel() != 0 ? "scrolled by the wheel"
                : "fitting on the screen";
        return said(editParts(services, constant, s -> withTree(s, field, tree)),
                tree.nodes().isEmpty() ? "The tree is off " + constant + ": its buttons are looked for at their places."
                        : constant + " has a tree of " + names + ", " + scrolled + ". Link its nodes (edit_map link), "
                        + "then try_input scroll over one of them to measure where each sits.");
    }

    /**
     * {@code screen} without any strip or tree holding one of {@code tree}'s nodes, and {@code tree} last unless it has
     * none. The tree it replaces keeps its field and traits, and each node it had keeps its lines and offsets to nodes
     * still in it; only how it scrolls is {@code tree}'s.
     */
    static MapScreen withTree(MapScreen screen, String field, Tree tree) {
        MapScreen now = screen;
        Tree had = null;
        String hadField = null;
        // Each node any tree it leaves had, with its lines and offsets: the first tree's wins.
        Map<String, Node> kept = new LinkedHashMap<>();
        for (Map.Entry<String, Input> held : screen.inputs().entrySet()) {
            boolean holds = switch (held.getValue()) {
                case Strip s -> tree.members().stream().anyMatch(s::has);
                case Tree t -> held.getKey().equals(field) || tree.members().stream().anyMatch(t::has);
                default -> false;
            };
            if (!holds) continue;
            if (held.getValue() instanceof Tree t) {
                if (had == null) {
                    had = t;
                    hadField = held.getKey();
                }
                for (Node n : t.nodes()) if (n.picture() != null) kept.putIfAbsent(n.picture().id(), n);
            }
            now = now.withoutInput(held.getKey());
        }
        now = letGo(now, tree.members());
        if (tree.nodes().isEmpty()) return now;
        Tree made = tree.nodes(tree.nodes().stream()
                .map(n -> n.picture() == null ? n : kept.getOrDefault(n.picture().id(), n)).toList());
        // What the tree it replaces said of itself stays: its traits, which its field keeps as written.
        if (had != null) made = new Tree(made.nodes(), tree.isDragged(), tree.wheel(), had.traits());
        for (String gone : kept.keySet()) {
            if (made.members().stream().noneMatch(p -> p != null && p.id().equals(gone))) made = made.without(gone);
        }
        String name = hadField != null ? hadField : field != null && !now.inputs().containsKey(field) ? field
                : now.fieldFor((tree.members().isEmpty() ? "" : tree.members().getFirst().id()) + " tree");
        return now.withInput(name, made);
    }

    /**
     * Records that the lines of {@code parents} lead to {@code node}, each a node of the same tree of {@code on}
     * ({@code constant}): they unlock it. No parent clears its lines. By picture id, any case.
     */
    public static String link(StudioServices services, String constant, MapScreen on, String node,
                              List<String> parents) {
        Optional<Map.Entry<String, Tree>> held = on.trees().entrySet().stream()
                .filter(e -> idOf(e.getValue(), node).isPresent()).findFirst();
        if (held.isEmpty()) {
            return NOT_WRITTEN + node + " is no node of a tree of " + on.name() + ": edit_map group it first.";
        }
        Tree tree = held.get().getValue();
        ImageTemplate child = idOf(tree, node).orElseThrow();
        List<ImageTemplate> after = new ArrayList<>();
        for (String parent : parents) {
            Optional<ImageTemplate> found = idOf(tree, parent);
            if (found.isEmpty()) return NOT_WRITTEN + parent + " is no node of " + held.get().getKey() + ".";
            if (found.get().id().equals(child.id())) return NOT_WRITTEN + node + " cannot unlock itself.";
            if (!after.contains(found.get())) after.add(found.get());
        }
        List<Node> nodes = tree.nodes().stream()
                .map(n -> n.picture() != null && n.picture().id().equals(child.id()) ? n.after(after) : n).toList();
        String done = after.isEmpty() ? child.id() + " has no lines leading to it."
                : child.id() + " is unlocked by " + after.stream().map(ImageTemplate::id)
                .collect(Collectors.joining(", ")) + ".";
        return said(editParts(services, constant, s -> s.withInput(held.get().getKey(), tree.nodes(nodes))),
                done);
    }

    /**
     * Writes where {@code node} of {@code constant}'s tree {@code field} sits {@code beside} a node, as try_input writes
     * one it measured: an offset it had from that node is replaced, and one that node had from it is taken off.
     */
    public static String placeNode(StudioServices services, String constant, String field, ImageTemplate node,
                                   Beside beside) {
        return said(editParts(services, constant, s -> s.trees().containsKey(field) ? s.withInput(field,
                        TreeMeasure.with(s.trees().get(field), List.of(new TreeMeasure.Offset(node, beside)))) : s),
                node.id() + " sits " + beside.across() + " of " + beside.other().id() + "'s widths across and "
                        + beside.down() + " of its heights down from it.");
    }

    /** Takes off the offset between {@code node} and {@code other} of {@code constant}'s tree {@code field}, either way. */
    public static String unplaceNode(StudioServices services, String constant, String field, String node,
                                     String other) {
        return said(editParts(services, constant, s -> s.trees().containsKey(field)
                        ? s.withInput(field, apart(s.trees().get(field), node, other)) : s),
                node + " is no longer placed from " + other + ".");
    }

    /** {@code tree} with no offset between the nodes {@code node} and {@code other}, written on either. */
    static Tree apart(Tree tree, String node, String other) {
        return tree.nodes(tree.nodes().stream().map(n -> {
            if (n.picture() == null) return n;
            String id = n.picture().id();
            String gone = id.equals(node) ? other : id.equals(other) ? node : null;
            return gone == null ? n : n.beside(n.beside().stream()
                    .filter(b -> b.other() == null || !b.other().id().equals(gone)).toList());
        }).toList());
    }

    /** The picture of {@code tree}'s node named {@code id}, any case. */
    private static Optional<ImageTemplate> idOf(Tree tree, String id) {
        String typed = id == null ? "" : id.strip();
        return tree.members().stream().filter(p -> p != null && p.id().equalsIgnoreCase(typed)).findFirst();
    }

    /**
     * Makes the field {@code field} {@code constant}'s way back; a way back it had that was no field of its own is an
     * untried input of it again.
     */
    public static String useAsBack(StudioServices services, String constant, String field) {
        return said(ScreenBook.edit(services, constant, fields -> {
                    Optional<Expr<Input>> was = fields.field(field, Input.class);
                    if (was.isEmpty()) return Optional.of(constant + " has no input " + field + " the map reads.");
                    fields.set(field, InputExprs.untried(was.get()));
                    return backAs(services, constant, fields, field);
                }),
                field + " is the way back.");
    }

    /**
     * Makes {@code combo} {@code constant}'s way back, a key field of its own: a walk presses it only when no way
     * without a key leads on (2026-11-28). A way back it had that was no field of its own is an untried input again.
     */
    public static String useKeyAsBack(StudioServices services, String constant, Combo combo) {
        MapScreen screen = ScreenBook.read(services).screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        Optional<String> had = screen.inputs().entrySet().stream().filter(e -> e.getValue() instanceof Hotkey key
                && combo.equals(key.combo())).map(Map.Entry::getKey).findFirst();
        String field = had.orElseGet(() -> screen.fieldFor("key " + combo.caps()));
        return said(ScreenBook.edit(services, constant, fields -> {
            if (had.isEmpty()) {
                fields.add(field, Expr.call(HOTKEY_OF_COMBO, Expr.of(combo)).as(Input.class).add(InputExprs.TRIED));
            }
            return backAs(services, constant, fields, field);
        }), combo.caps() + " is the way back, pressed only when no way without a key leads on.");
    }

    /** A hotkey of a combo, as a key made the way back is written. */
    private static final Ref.Of1<Combo, Hotkey> HOTKEY_OF_COMBO = Hotkey::of;

    /**
     * {@code constant}'s setup in {@code fields} naming its field {@code field} its way back, or none ({@code field}
     * null); a way back it had that was no field of its own kept as an untried input of it. Empty when queued.
     */
    private static Optional<String> backAs(StudioServices services, String constant, ScreenFields fields,
                                           String field) {
        Optional<Expr<Setup>> setup = fields.setup();
        if (setup.isEmpty()) return Optional.of("Screens." + constant + "'s setup is written by hand: change it in the"
                + " Java.");
        MapScreen screen = ScreenBook.read(services).screens().get(constant);
        Input back = screen == null ? null : screen.back();
        if (back != null && BotConstants.inputName(back) == null && screen.fieldOf(back).isEmpty()) {
            Optional<Expr<Input>> own = setup.get().arg(SetupExprs.BACK);
            if (own.isEmpty()) return Optional.of("its way back is written in a way this edit cannot keep: change it"
                    + " in the Java.");
            fields.add(screen.fieldFor(back.label()), InputExprs.untried(own.get()));
        }
        Input now = field == null ? null : BotConstants.input(constant, field);
        try {
            fields.setup(SetupExprs.value(setup.get(), SetupExprs.BACK, s -> s.back(now),
                    now == null ? null : SdkExprs.reference(services, now)));
            return Optional.empty();
        } catch (Expr.Refused refused) {
            return Optional.of(refused.getMessage());
        }
    }

    /**
     * Gives {@code constant} the name the game shows, {@code name}, and the constant and class that name makes, every
     * use of them renamed by binding (2026-10-22: the constant stayed, {@code FAVORED_WAR_MACHINES_2} for a screen
     * called Forge). Its shot stays where its Java names it. One step of Studio's history.
     */
    public static String rename(StudioServices services, String constant, String name) {
        if (name == null || !MapTools.isName(name.strip())) return NOT_WRITTEN + "name it in plain words, on one line.";
        String typed = name.strip();
        ScreenGraph graph = ScreenBook.read(services);
        Optional<String> taken = ScreenBook.find(graph, typed).filter(c -> !c.equals(constant));
        if (taken.isPresent()) return NOT_WRITTEN + "Screens." + taken.get() + " is called " + typed + " already.";
        String renamed = ScreenBook.constantFor(graph, typed, constant);
        Optional<String> failed = ScreenBook.step(services, "Rename " + graph.shown(constant) + " to " + typed,
                () -> editSetup(services, constant, x -> SetupExprs.named(x, typed))
                        .or(() -> renamed.equals(constant) ? Optional.empty()
                                : ScreenBook.renameConstant(services, constant, renamed)));
        return said(failed, "Renamed " + typed + (renamed.equals(constant) ? "." : ", Screens." + renamed + "."));
    }

    /** Makes {@code constant} a popup, or a screen of the tree again ({@code popup} false). */
    public static String setPopup(StudioServices services, String constant, boolean popup) {
        boolean panel = ScreenBook.read(services).screen(constant).filter(MapScreen::isPanel).isPresent();
        return said(editSetup(services, constant, x -> SetupExprs.popup(x, popup)),
                popup ? "A popup now" + (panel ? ", no longer a panel." : ".") : "No longer a popup.");
    }

    /** Makes {@code constant} a screen of the tree: no popup, start screen or panel, whichever marks it had. */
    public static String ofTheTree(StudioServices services, String constant) {
        MapScreen screen = ScreenBook.read(services).screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        if (!screen.isPopup() && !screen.isStart() && !screen.isPanel() && !screen.isTab()) {
            return "A screen of the tree already: nothing to change.";
        }
        return said(editSetup(services, constant, SetupExprs::ofTheTree), "A screen of the tree now.");
    }

    /**
     * Marks {@code constant} as a screen only the user can answer, acting {@code where}, a run showing them
     * {@code says} and the element {@code shows} (the bot's {@code Elements.<name>}), cut off the frame and read when
     * it reaches it and again while it waits; null {@code shows} keeps the element it had, null {@code says} the
     * sentence it had, null {@code where} clears all three and its resend (2026-11-29). {@link NeedsYou#UNKNOWN} is refused: a run
     * would not know where its user acts.
     */
    public static String setNeedsYou(StudioServices services, String constant, NeedsYou where, String says,
                                     String name, Element shows) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        if (where == null) {
            return said(editSetup(services, constant, SetupExprs::answeredByTheBot),
                    graph.shown(constant) + " is answered by the bot now.");
        }
        if (where == NeedsYou.UNKNOWN) return NOT_WRITTEN + "where is on_screen or elsewhere.";
        Element element = shows != null ? shows : screen.setup().shows();
        String sentence = says != null && !says.isBlank() ? says : screen.setup().says();
        Setup told = screen.setup().needsYou(where).says(sentence);
        // The element by the bot's own constant, Elements.<name>; one it showed already stays as written.
        Expr<Element> written = shows == null ? null : SdkExprs.element(services, name).orElse(null);
        if (shows != null && written == null) return NOT_WRITTEN + "the bot has no element Elements." + name + ".";
        return said(editSetup(services, constant, x -> SetupExprs.needsYou(x, where, says != null && !says.isBlank()
                        ? says : null, shows, written)),
                "A run that reaches " + graph.shown(constant) + " waits on its user, " + where.displayName()
                        .toLowerCase(Locale.ROOT) + ", telling them \"" + told.waitWords() + "\""
                        + (element == null ? "" : " with " + (shows != null ? "Elements." + name : "its element")
                        + "'s picture and words") + ".");
    }

    /**
     * Has the wait on {@code constant} press its input {@code field} after {@code seconds} unanswered, at most
     * {@code times} on one arrival ({@code Setup.resends}, 2026-12-06); a null {@code field} clears it. Refused on a
     * screen that waits on no user, and for times below 1.
     */
    public static String setResends(StudioServices services, String constant, String field, int seconds, int times) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        if (field == null) {
            return said(editSetup(services, constant, x -> SetupExprs.resends(x, null, null)),
                    graph.shown(constant) + "'s wait presses nothing now.");
        }
        if (screen.setup().needsYou() == null) {
            return NOT_WRITTEN + graph.shown(constant) + " waits on no user: set_needs_you first.";
        }
        Optional<String> wrong = resendProblem(graph, constant, field, seconds, times);
        if (wrong.isPresent()) return NOT_WRITTEN + wrong.get();
        Button pressed = BotConstants.input(constant, field);
        Resend resend = Resend.of(pressed, Duration.ofSeconds(seconds), times);
        Expr<Resend> written = Expr.call(Resend::of, SdkExprs.reference(services, pressed),
                Expr.of(Duration.ofSeconds(seconds)), Expr.of(times));
        return said(editSetup(services, constant, x -> SetupExprs.resends(x, resend, written)),
                "A run waiting on " + graph.shown(constant) + " presses " + field + " after " + seconds
                        + " s unanswered, at most " + times + (times == 1 ? " time." : " times."));
    }

    /**
     * Why {@code constant}'s input {@code field} cannot be its wait's resend, pressed after {@code seconds} at most
     * {@code times}: a time or count below 1, no such input, or one a walk never presses (never or locked, its own or
     * its strip's or tree's). Empty when it can.
     */
    public static Optional<String> resendProblem(ScreenGraph graph, String constant, String field, int seconds,
                                                 int times) {
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return Optional.of("no screen " + constant + " in the map.");
        if (times < 1 || seconds < 1) return Optional.of("seconds and times are at least 1.");
        Optional<Input> input = screen.effective(field);
        if (input.isEmpty()) {
            return Optional.of(graph.shown(constant) + " has no input " + field + "; its inputs: "
                    + String.join(", ", graph.fields(constant)) + ".");
        }
        if (input.get().never() != null || input.get().locked() != null) {
            return Optional.of(field + " is marked never or locked, and such an input is not pressed: clear it first.");
        }
        return Optional.empty();
    }

    /**
     * Makes {@code constant} a screen that ends the run for {@code refusal}, resting the run's identity {@code hours}
     * (2026-12-06, {@code Setup.rests}); null {@code hours} keeps the rest it had, not positive rests nothing, null
     * {@code refusal} clears both. {@link Refusal#UNKNOWN} is refused: it is only what a newer bot's id reads as.
     */
    public static String setEnd(StudioServices services, String constant, Refusal refusal, Integer hours) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        if (refusal == null) {
            return said(editSetup(services, constant, x -> SetupExprs.ends(x, null, null)),
                    graph.shown(constant) + " ends no run now.");
        }
        if (refusal == Refusal.UNKNOWN) return NOT_WRITTEN + "name the refusal: unknown is no refusal of its own.";
        Duration rests = hours == null ? screen.setup().rests() : hours <= 0 ? null : Duration.ofHours(hours);
        return said(editSetup(services, constant, x -> SetupExprs.ends(x, refusal, rests)),
                "A run that reaches " + graph.shown(constant) + " ends" + (rests == null ? ""
                        : " and rests its account " + RestTime.words(rests)) + ": " + refusal.displayName());
    }

    /**
     * Marks {@code constant} for the game's setup (2026-12-07): {@link MapEdits.SetupRole#READY} the screen where the
     * game is ready to play, taking the mark off the one that had it in the same undo step (a map has one);
     * {@code SETUP_ONLY} a screen only a fresh install shows; {@code NEITHER} (or null) clears both. A popup is never
     * the ready screen: it opens over any screen.
     */
    public static String setSetup(StudioServices services, String constant, MapEdits.SetupRole as) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        String shown = graph.shown(constant);
        return switch (as == null ? MapEdits.SetupRole.NEITHER : as) {
            case NEITHER -> said(editSetup(services, constant, x -> SetupExprs.setupRole(x, false, false)),
                    shown + " plays no part in the game's setup now.");
            case SETUP_ONLY -> said(editSetup(services, constant, x -> SetupExprs.setupRole(x, false, true)),
                    "A run that reaches " + shown + " says the game's setup must be done again.");
            case READY -> {
                if (screen.isPopup()) {
                    yield NOT_WRITTEN + shown + " is a popup, opened over any screen: the game is ready on a screen "
                            + "of the tree.";
                }
                // Every other ready mark goes, popups' and hand-written seconds' too: one ready screen per map.
                List<String> was = graph.screens().entrySet().stream()
                        .filter(e -> e.getValue().setup().isReady() && !e.getKey().equals(constant))
                        .map(Map.Entry::getKey).toList();
                Optional<String> failed = ScreenBook.step(services, "Make " + shown + " the ready screen", () -> {
                    for (String other : was) {
                        Optional<String> refused = editSetup(services, other, SetupExprs::notReady);
                        if (refused.isPresent()) return refused;
                    }
                    return editSetup(services, constant, x -> SetupExprs.setupRole(x, true, false));
                });
                yield said(failed, "The game's setup ends on " + shown + " now" + (was.isEmpty() ? "."
                        : "; " + String.join(", ", was.stream().map(graph::shown).toList())
                        + (was.size() == 1 ? " is" : " are") + " no ready screen any more."));
            }
        };
    }

    /**
     * Makes {@code constant} a tab of the screen its way in is on ({@code tab} true), told by the button its way in
     * presses in that button's Selected look, or a screen told by its own markers again. Refused for a popup, a start
     * screen, and a screen no button of another opens.
     */
    public static String setTab(StudioServices services, String constant, boolean tab) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        if (!tab) return said(editSetup(services, constant, x -> SetupExprs.tab(x, false)),
                "Told by its own markers now.");
        if (screen.isPopup() || screen.isStart()) {
            return NOT_WRITTEN + graph.shown(constant) + " is " + (screen.isPopup() ? "a popup" : "the start screen")
                    + ": a tab is opened by its tab button, on the screen it is in.";
        }
        Optional<String> in = graph.parent(constant).filter(c -> !graph.followsOnItsOwn(constant));
        Optional<Input> button = graph.nameOf(screen.fromInput()).flatMap(graph::input)
                .filter(Button.class::isInstance);
        if (in.isEmpty() || button.isEmpty()) {
            return NOT_WRITTEN + "a tab is opened by its tab button, and no button of another screen opens "
                    + graph.shown(constant) + ": give it a way in first.";
        }
        boolean picked = ((Button) button.get()).looks().stream().anyMatch(l -> l.state() == State.SELECTED);
        return said(editSetup(services, constant, x -> SetupExprs.tab(x, true)), "A tab of "
                + graph.shown(in.get()) + " now" + (picked ? "." : "; its button has no Selected look yet, so nothing "
                + "tells it: add one to " + graph.nameOf(screen.fromInput()).orElseThrow().field() + "."));
    }

    /**
     * Makes {@code constant} the screen the game opens on, its loading screen ({@code start} true), or no start screen
     * any more. The game opens on it, so nothing leads into it: its ways in are taken off the map in the same step
     * (2026-11-25: a launch target that opens on a deeper page, Google's sign-in, made its way in through Settings
     * moot, and no other edit could take a screen's only way off). Another start screen loses its mark in the same
     * step of Studio's undo: the map has one.
     */
    public static String setStart(StudioServices services, String constant, boolean start) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        if (!start) return said(editSetup(services, constant, x -> SetupExprs.start(x, false)),
                "No longer the start screen.");
        if (screen.isPopup()) {
            return NOT_WRITTEN + graph.shown(constant) + " is a popup, opened over any screen: make it a screen of "
                    + "the tree first.";
        }
        if (screen.isPanel()) {
            return NOT_WRITTEN + graph.shown(constant) + " is a panel, shown inside another screen: make it a screen "
                    + "of its own first.";
        }
        List<String> waysOff = screen.ways().stream().map(way -> wayText(graph, way)).toList();
        Optional<String> was = graph.start().filter(c -> !c.equals(constant));
        Optional<String> failed = ScreenBook.step(services, "Make " + graph.shown(constant) + " the start screen",
                () -> was.flatMap(c -> editSetup(services, c, x -> SetupExprs.start(x, false)))
                        .or(() -> editSetup(services, constant, x -> SetupExprs.start(x, true))));
        return said(failed, "The game opens on " + graph.shown(constant) + " now"
                + (waysOff.isEmpty() ? "" : "; its way" + (waysOff.size() == 1 ? "" : "s") + " in "
                        + String.join(", ", waysOff) + (waysOff.size() == 1 ? " is" : " are") + " off the map")
                + was.map(c -> "; " + graph.shown(c) + " is no start screen any more.").orElse(".")
                + " Give the screen after it a way on its own.");
    }

    /** A way in as a sentence says it: from Home by gem, or from Loading on its own. */
    private static String wayText(ScreenGraph graph, Way way) {
        String from = graph.onScreen(way).map(graph::shown).orElse("another screen");
        return "from " + from + (way.isOnItsOwn() ? " on its own"
                : graph.nameOf(way.via()).map(n -> " by " + n.field()).orElse(""));
    }

    /**
     * Makes {@code constant} a panel of the screen its way in is on ({@code panel} true), Upgrade shown inside Home, or
     * a screen of its own again. Refused for a popup, a start screen, and a screen no input of another opens.
     */
    public static String setPanel(StudioServices services, String constant, boolean panel) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        if (!panel) return said(editSetup(services, constant, x -> SetupExprs.panelOf(x, null, null)),
                "A screen of its own now.");
        if (screen.isPopup() || screen.isStart()) {
            return NOT_WRITTEN + graph.shown(constant) + " is " + (screen.isPopup() ? "a popup, opened over any screen"
                    : "the start screen, in no other") + ": a panel is opened by an input of the screen it is in.";
        }
        Optional<String> parent = graph.parent(constant).filter(c -> !graph.followsOnItsOwn(constant));
        if (parent.isEmpty()) {
            return NOT_WRITTEN + "a panel is opened by an input of the screen it is in, and no input opens "
                    + graph.shown(constant) + ": give it a way in first.";
        }
        Screen of = BotConstants.screen(parent.get());
        return said(editSetup(services, constant, x -> SetupExprs.panelOf(x, of, SdkExprs.screen(services, of))),
                "A panel of " + graph.shown(parent.get()) + " now.");
    }

    /**
     * Gives the screen that follows {@code constant} on its own {@code seconds} to show before a walk calls the game
     * stuck loading; 0 for the default, {@link Setup#LOADS}.
     */
    public static String setLoads(StudioServices services, String constant, int seconds) {
        if (seconds < 0 || seconds > 3600) return NOT_WRITTEN + "give it 1 to 3600 seconds, or 0 for the default.";
        Duration loads = seconds == 0 ? null : Duration.ofSeconds(seconds);
        return said(editSetup(services, constant, x -> SetupExprs.value(x, SetupExprs.LOADS, s -> s.loads(loads),
                        SetupExprs.plain(loads))),
                "The screen after it is given " + (loads == null ? Setup.LOADS : loads).toSeconds() + " s to show.");
    }

    /** Adds the screen the game opens on, called {@code name}: a start screen with no way in, owing its marker. */
    public static String newStartScreen(StudioServices services, String name) {
        if (name == null || !MapTools.isName(name.strip())) return NOT_WRITTEN + "name it in plain words, on one line.";
        ScreenGraph graph = ScreenBook.read(services);
        if (ScreenBook.find(graph, name.strip()).isPresent()) {
            return NOT_WRITTEN + "the map has " + name.strip() + " already.";
        }
        Optional<String> was = graph.start();
        if (was.isPresent()) return NOT_WRITTEN + "the game opens on " + graph.shown(was.get()) + " already.";
        String constant = ScreenBook.constantFor(graph, name.strip());
        return said(ScreenBook.add(services, constant, MapScreen.of(Setup.named(name.strip()).start())),
                "Added " + name.strip() + " as Screens." + constant + ", the screen the game opens on: it owes its "
                        + "marker.");
    }

    /**
     * Records that {@code to} follows {@code after} on its own, nothing pressed: Home once the loading screen is done.
     * Its way in, when it has none, else one more.
     */
    public static String addWayOnItsOwn(StudioServices services, String to, String after) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen target = graph.screens().get(to);
        MapScreen before = graph.screens().get(after);
        if (target == null || before == null) {
            return NOT_WRITTEN + "no screen " + (target == null ? to : after) + " in the map.";
        }
        if (to.equals(after)) return NOT_WRITTEN + "a screen does not follow itself.";
        if (target.isPopup() || before.isPopup()) {
            return NOT_WRITTEN + graph.shown(target.isPopup() ? to : after) + " is a popup, opened by the game "
                    + "itself: it is followed by no screen of the tree.";
        }
        if (target.isStart()) return NOT_WRITTEN + graph.shown(to) + " is the start screen: nothing leads into it.";
        if (graph.dependsOn(after).contains(to)) {
            return NOT_WRITTEN + graph.shown(after) + " is reached through " + graph.shown(to) + ".";
        }
        if (target.ways().stream().anyMatch(way -> wayFrom(graph, way, after, (String) null))) {
            return NOT_WRITTEN + graph.shown(to) + " follows " + graph.shown(after) + " on its own already.";
        }
        Way way = Way.onItsOwn(BotConstants.screen(after));
        return said(editSetup(services, to, x -> SetupExprs.ways(services, x, s -> {
                    if (s.from() == null) return s.fromWay(way);
                    List<Way> also = new ArrayList<>(s.alsoFrom());
                    also.add(way);
                    return s.alsoFrom(also);
                })),
                graph.shown(to) + " follows " + graph.shown(after) + " on its own.");
    }

    /** Puts {@code notes} on {@code constant}, over what it had; blank removes them. */
    public static String setNotes(StudioServices services, String constant, String notes) {
        String kept = notes == null || notes.isBlank() ? null : notes.strip();
        return said(editSetup(services, constant, x -> SetupExprs.value(x, SetupExprs.NOTES, s -> s.notes(kept),
                        SetupExprs.plain(kept))),
                notes == null || notes.isBlank() ? "Notes removed." : "Notes saved.");
    }

    /** not_a_screen: {@code constant} off the map, its way in noted on its parent as changing it in place. */
    public static String notAScreen(AgentContext context, String constant) {
        return ScreenDesk.text(MapTools.notAScreen(new MapTools.Mistake(constant), context));
    }

    /** Deletes {@code constant} and its shot; refused while another screen is reached through one of its inputs. */
    public static String delete(StudioServices services, String constant) {
        ScreenGraph graph = ScreenBook.read(services);
        List<String> after = graph.screens().keySet().stream()
                .filter(c -> !c.equals(constant) && (graph.opensFrom(c).contains(constant)
                        || graph.panelOf(c).filter(constant::equals).isPresent())).map(graph::shown).toList();
        if (!after.isEmpty()) {
            return NOT_WRITTEN + String.join(", ", after) + " is reached from it or a panel of it: delete those "
                    + "first.";
        }
        List<String> landing = graph.screens().keySet().stream()
                .filter(c -> graph.backLandsOn(c).filter(constant::equals).isPresent()).map(graph::shown).toList();
        if (!landing.isEmpty()) {
            return NOT_WRITTEN + String.join(", ", landing) + "'s way back lands on it: back_to elsewhere first.";
        }
        Optional<String> failed = ScreenBook.step(services, "Delete " + graph.shown(constant),
                () -> ScreenBook.remove(services, constant));
        if (failed.isEmpty()) ScreenShots.remove(services.resourcesDir(), graph.screens().get(constant));
        return said(failed, "Deleted " + graph.shown(constant) + ".");
    }

    /**
     * {@code constant}'s whole-screen shot taken again from the game now, only while the game shows it: its marker is
     * found. Off the FX thread: it reads the game.
     */
    public static String retakeShot(AgentContext context, String constant) {
        Optional<BufferedImage> frame = Frames.look(context);
        return frame.isEmpty() ? Frames.noScreen() : retakeShot(context, constant, frame.get());
    }

    /** As {@link #retakeShot(AgentContext, String)}, from {@code frame}: the live board's frozen frame. */
    public static String retakeShot(AgentContext context, String constant, BufferedImage frame) {
        Optional<ToolReach> reach = ToolReach.of(context);
        if (reach.isEmpty()) return Frames.noProject();
        ScreenGraph graph;
        try {
            graph = FxCall.call(() -> ScreenBook.read(context.services()));
        } catch (IllegalStateException busy) {
            return "Studio did not hand over the bot's Screens: " + busy.getMessage();
        }
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return "No screen " + constant + " in the map.";
        if (!screen.hasMarker()) {
            return graph.shown(constant) + " has no marker yet, so nothing tells it from the frame: cut its marker, "
                    + "which takes its shot.";
        }
        if (!ScreenFit.shows(reach.get(), graph, constant, frame)) {
            return "The game does not show " + graph.shown(constant) + " now: its markers are not found. The shot was "
                    + "kept; go there first.";
        }
        String look = ScreenFit.lookShown(reach.get(), graph, constant, frame);
        ScreenShots.save(context.services(), graph, constant, look, frame);
        return look == null ? "Shot taken." : "Shot of its look " + look + " taken.";
    }

    /**
     * Takes {@code constant}'s own shot off and deletes its file: one of another device, or one showing what should not
     * be published (2026-12-15). Its markers and inputs stay; a walk that reaches it takes a new one.
     */
    public static String dropShot(StudioServices services, String constant) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null || screen.setup().shot() == null) return NOT_WRITTEN + "it has no shot of its own.";
        Optional<Path> file = ScreenShots.file(services.resourcesDir(), screen);
        Optional<String> failed = editSetup(services, constant,
                x -> SetupExprs.value(x, Setup::shot, s -> s.shot(null), (Expr<String>) null));
        if (failed.isEmpty() && file.isPresent()) {
            try {
                Files.deleteIfExists(file.get());
            } catch (IOException kept) {
                return graph.shown(constant) + " has no shot now, but its file " + screen.setup().shot()
                        + " could not be deleted: " + kept.getMessage();
            }
        }
        return said(failed, graph.shown(constant) + " has no shot now: the next one is taken when the game shows it.");
    }

    /** place_pictures: pictures the bot has, put on {@code screen} as inputs, its marker or its way back. */
    public static String place(AgentContext context, String screen, List<String> pictures, String marker,
                               String back) {
        return ScreenDesk.text(MapTools.placePictures(new MapTools.Places(screen, pictures, marker, back, null, null),
                context));
    }

    /**
     * Adds a screen the game calls {@code name} under {@code parent}, opened by its field {@code viaField}, without
     * trying it; with no field, {@code via} is put on {@code parent} first, a field named from what it acts on.
     */
    public static String newScreen(StudioServices services, String parent, String name, String viaField, Input via) {
        if (name == null || !MapTools.isName(name.strip())) return NOT_WRITTEN + "name it in plain words, on one line.";
        ScreenGraph graph = ScreenBook.read(services);
        if (ScreenBook.find(graph, name.strip()).isPresent()) {
            return NOT_WRITTEN + "the map has " + name.strip() + " already.";
        }
        MapScreen on = graph.screens().get(parent);
        if (on == null) return NOT_WRITTEN + "no screen " + parent + " in the map.";
        if (viaField == null && via == null) return NOT_WRITTEN + "name the input that opens it.";
        String field = viaField != null ? viaField : on.fieldOf(via).orElseGet(() -> on.fieldFor(via.label()));
        if (on.input(field).isEmpty() && via == null) return NOT_WRITTEN + parent + " has no input " + field + ".";
        String constant = ScreenBook.constantFor(graph, name.strip());
        MapScreen made = MapScreen.of(Setup.named(name.strip()).from(BotConstants.input(parent, field)));
        boolean had = on.input(field).isPresent();
        // The entrance on the parent, untried as the bot wrote it, and the new screen: one step of Studio's undo.
        Optional<String> failed = ScreenBook.step(services, "Add " + name.strip(), () -> ScreenBook.edit(services,
                parent, had ? inputOf(parent, field, Input.class, InputExprs::untried) : fields -> {
                    fields.add(field, Expr.of(via.untried()));
                    return Optional.empty();
                })
                .or(() -> ScreenBook.add(services, constant, made)));
        return said(failed, "Added " + name.strip() + " as Screens." + constant + ": it owes its marker.");
    }

    /**
     * Adds a screen the game calls {@code name} that shows by itself after {@code after}, with no input: a page after
     * the user's approval elsewhere, a loading screen.
     */
    public static String newScreenAfter(StudioServices services, String after, String name) {
        if (name == null || !MapTools.isName(name.strip())) return NOT_WRITTEN + "name it in plain words, on one line.";
        ScreenGraph graph = ScreenBook.read(services);
        if (ScreenBook.find(graph, name.strip()).isPresent()) {
            return NOT_WRITTEN + "the map has " + name.strip() + " already.";
        }
        MapScreen before = graph.screens().get(after);
        if (before == null) return NOT_WRITTEN + "no screen " + after + " in the map.";
        if (before.isPopup()) {
            return NOT_WRITTEN + graph.shown(after) + " is a popup, opened by the game itself: it is followed by no "
                    + "screen of the tree.";
        }
        String constant = ScreenBook.constantFor(graph, name.strip());
        MapScreen made = MapScreen.of(Setup.named(name.strip()).after(BotConstants.screen(after)));
        return said(ScreenBook.add(services, constant, made), "Added " + name.strip() + " as Screens." + constant
                + ", shown by itself after " + graph.shown(after) + ": it owes its marker.");
    }

    /**
     * Makes {@code to}'s way in through {@code from}'s field {@code viaField} open only while {@code when} answers
     * true — a method reference, {@code Firestone::eventOn}, or a test of a fact ({@link #condition}) — or always,
     * {@code when} {@code null}.
     */
    public static String setWayWhen(StudioServices services, String to, String from, String viaField,
                                    BooleanSupplier when) {
        return setWayWhen(services, to, from, viaField, new Given(when, null));
    }

    /** {@link #setWayWhen(StudioServices, String, String, String, BooleanSupplier)} by {@code given}'s condition. */
    static String setWayWhen(StudioServices services, String to, String from, String viaField, Given given) {
        ScreenGraph graph = ScreenBook.read(services);
        if (ways(graph.screens().get(to)).stream().noneMatch(way -> wayFrom(graph, way, from, viaField))) {
            return noWay(graph, to, from, viaField);
        }
        // A method whose value cannot be read here: a stand-in holds its place and is written as the method.
        BooleanSupplier when = given.when() != null || given.written() == null ? given.when() : () -> false;
        Map<BooleanSupplier, Expr<? extends BooleanSupplier>> spelled = given.written() == null ? Map.of()
                : Map.of(when, given.written());
        return said(editSetup(services, to, x -> SetupExprs.ways(services, x,
                        s -> withWayWhen(graph, MapScreen.of(s), from, viaField, when).setup(), spelled)),
                when == null ? "That way is always open now." : "That way is open only while " + (given.written() != null
                        ? given.written().label().orElse("its method") : ScreenTypes.sourceOf(when)) + ".");
    }

    /** {@code screen} with its way in through {@code from}'s field {@code viaField} taken only while {@code when}. */
    static MapScreen withWayWhen(ScreenGraph graph, MapScreen screen, String from, String viaField,
                                 BooleanSupplier when) {
        return changingWay(graph, screen, from, viaField, way -> way.when(when));
    }

    /**
     * Makes {@code to}'s way in through {@code from}'s field {@code viaField} go through the copy {@code pick} names of
     * that repeated button; {@code pick} null, or its first copy from the north, for the topmost one.
     */
    public static String setWayPick(StudioServices services, String to, String from, String viaField, Pick pick) {
        ScreenGraph graph = ScreenBook.read(services);
        if (ways(graph.screens().get(to)).stream().noneMatch(way -> wayFrom(graph, way, from, viaField))) {
            return noWay(graph, to, from, viaField);
        }
        Pick kept = pick == null || pick.equals(Pick.first()) ? null : pick;
        if (kept != null && !(graph.input(from, viaField).orElse(null) instanceof Button button && button.repeats())) {
            return NOT_WRITTEN + viaField + " is no button " + graph.shown(from) + " shows more than once: make it "
                    + "repeated first.";
        }
        return said(editWays(services, to, s -> withWayPick(graph, s, from, viaField, kept)),
                "That way goes through " + (kept == null ? Pick.first() : kept).label() + " now.");
    }

    /** {@code screen} with its way in through {@code from}'s field {@code viaField} through the copy {@code pick}. */
    static MapScreen withWayPick(ScreenGraph graph, MapScreen screen, String from, String viaField, Pick pick) {
        return changingWay(graph, screen, from, viaField, way -> way.pick(pick));
    }

    /** {@code screen} with its way in through {@code from}'s field {@code viaField} as {@code change} makes it. */
    private static MapScreen changingWay(ScreenGraph graph, MapScreen screen, String from, String viaField,
                                         UnaryOperator<Way> change) {
        return screen.setup(s -> {
            Setup now = s.from() != null && wayFrom(graph, s.from(), from, viaField) ? s.fromWay(change.apply(s.from()))
                    : s;
            return now.alsoFrom(now.alsoFrom().stream()
                    .map(way -> wayFrom(graph, way, from, viaField) ? change.apply(way) : way).toList());
        });
    }

    /**
     * {@code constant}'s button {@code field} pressed by {@code gesture}, a hold held {@code hold} (null: the default
     * time); a field that is no button is refused.
     */
    public static String setGesture(StudioServices services, String constant, String field, Gesture gesture,
                                    Duration hold) {
        if (gesture == Gesture.UNKNOWN) return NOT_WRITTEN + "no such gesture.";
        if (hold != null && (hold.isNegative() || hold.compareTo(LONGEST_HOLD) > 0)) {
            return NOT_WRITTEN + "a hold lasts 0 to " + LONGEST_HOLD.toMillis() + " ms.";
        }
        ScreenGraph graph = ScreenBook.read(services);
        if (!(graph.input(constant, field).orElse(null) instanceof Button button)) {
            return NOT_WRITTEN + field + " is no button of " + graph.shown(constant) + ": only a button has a gesture.";
        }
        Button now = gesture == Gesture.HOLD && hold != null ? button.hold(hold) : button.gesture(gesture);
        return said(ScreenBook.edit(services, constant, inputOf(constant, field, Input.class,
                        x -> InputExprs.gestured(x, gesture, hold))),
                field + " is pressed by " + (now.gesture() == Gesture.HOLD
                        ? "a hold of " + now.holdTime().toMillis() + " ms" : now.gesture().displayName()) + " now.");
    }

    /**
     * {@code constant}'s button {@code field} as a text field typing {@code typing}'s text, or only clicked when
     * {@code typing} is null. Its text is one of the bot's {@code Texts}: the constant holding it, else a new one
     * named after it, added in the same step; null text is the body's ({@code Navigate.type}). A field that is no
     * button, or a text longer than {@link #LONGEST_TEXT}, is refused.
     */
    public static String setTyping(StudioServices services, String constant, String field, Typing typing) {
        if (typing != null && typing.text() != null && typing.text().text().length() > LONGEST_TEXT) {
            return NOT_WRITTEN + "a field types at most " + LONGEST_TEXT + " characters.";
        }
        ScreenGraph graph = ScreenBook.read(services);
        Input was = graph.input(constant, field).orElse(null);
        if (!(was instanceof Button || was instanceof TextField)) {
            return NOT_WRITTEN + field + " is no button of " + graph.shown(constant) + ": only a button is typed into.";
        }
        Words text = typing == null ? null : typing.text();
        Optional<String> failed = ScreenBook.step(services, "Type in " + field,
                () -> (text == null ? Optional.<String>empty() : keptText(services, text))
                        .or(() -> ScreenBook.edit(services, constant, inputOf(constant, field, Input.class,
                                x -> InputExprs.typing(x, typing, text == null ? null
                                        : SdkExprs.text(services, text))))));
        return said(failed, typedSaid(field, typing));
    }

    /** What {@code field} typing {@code typing} is said to do once written. */
    private static String typedSaid(String field, Typing typing) {
        return typing == null ? field + " is only clicked now."
                : field + " types " + (typing.text() == null ? "the text its body gives (Navigate.type)"
                : "\"" + typing.text().text() + "\"") + (typing.clears() ? ", cleared first" : "")
                + (typing.submits() ? ", then Enter" : "") + ".";
    }

    /**
     * {@code constant}'s button {@code field} dragged onto the bot's picture {@code onto}, or into the area {@code
     * into}, the move taking {@code time} (null: as long as it took, else {@link Button#DRAG_TIME}); neither: pressed
     * by its gesture again. A field that is no button, both drops, a picture the bot lacks, or a time past {@link
     * #LONGEST_HOLD} is refused.
     */
    public static String setDrag(StudioServices services, String constant, String field, String onto, Area into,
                                 Duration time) {
        boolean picture = onto != null && !onto.isBlank();
        boolean area = into != null;
        if (picture && area) return NOT_WRITTEN + "a drag lets go on a picture or in an area, not both.";
        if (time != null && (time.isNegative() || time.isZero() || time.compareTo(LONGEST_HOLD) > 0)) {
            return NOT_WRITTEN + "a drag takes 1 to " + LONGEST_HOLD.toMillis() + " ms.";
        }
        ScreenGraph graph = ScreenBook.read(services);
        if (!(graph.input(constant, field).orElse(null) instanceof Button button)) {
            return NOT_WRITTEN + field + " is no button of " + graph.shown(constant) + ": only a button is dragged.";
        }
        if (!picture && !area) {
            return said(ScreenBook.edit(services, constant, inputOf(constant, field, Input.class,
                            InputExprs::undragged)),
                    field + " is pressed by " + button.gesture().displayName() + " now.");
        }
        if (picture && !pictures(services).contains(onto.strip())) {
            return NOT_WRITTEN + "the bot has no picture " + onto + ".";
        }
        ImageTemplate dropOn = picture ? picture(services, onto.strip()) : null;
        Expr<ImageTemplate> dropWritten = picture ? SdkExprs.picture(services, onto.strip()) : null;
        Button now = picture ? button.dragsOnto(dropOn) : button.dragsInto(into);
        Button timed = time == null ? now : now.dragTime(time);
        return said(ScreenBook.edit(services, constant, inputOf(constant, field, Input.class,
                        x -> InputExprs.dragged(x, dropOn, dropWritten, picture ? null : into, time))),
                field + " is dragged onto " + (picture ? onto.strip() : "area " + into.said()) + " in "
                        + timed.dragTime().toMillis() + " ms now.");
    }

    /** The longest words a text marker or a text button reads: a title or a label, never a paragraph. */
    public static final int LONGEST_WORDS = 60;

    /**
     * {@code text}, read in the area {@code in}, written on {@code constant}: words that tell it when {@code field} is
     * blank, else a new text button clicked on them, its field named from {@code field}. The words are kept in the
     * bot's {@code Texts} in the same step.
     */
    public static String addText(StudioServices services, String constant, Area in, String text, String field) {
        String words = text == null ? "" : text.strip();
        if (words.isEmpty() || words.length() > LONGEST_WORDS || words.contains("\n")) {
            return NOT_WRITTEN + "give the words on one line, as the screen shows them, up to " + LONGEST_WORDS
                    + " letters.";
        }
        if (in == null) return NOT_WRITTEN + "words are read in an area: give its anchor picture and its box.";
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen on = graph.screens().get(constant);
        if (on == null) return NOT_WRITTEN + "no screen " + constant + ".";
        Caption caption = Caption.of(Words.of(words), in);
        if (field == null || field.isBlank()) {
            Markers was = graph.markers(constant);
            // The same words beside the same picture: a second cut measures a hair apart, and is the same caption.
            if (was.texts().stream().anyMatch(t -> t.words().equals(caption.words())
                    && Objects.equals(anchorId(t.in()), anchorId(in)))) {
                return "It is told by " + caption.said() + " already.";
            }
            List<Caption> now = new ArrayList<>(was.texts());
            now.add(caption);
            return said(ScreenBook.step(services, "Tell " + graph.shown(constant) + " by " + caption.said(),
                    () -> keptText(services, caption.words()).or(() -> editParts(services, constant,
                            s -> graph.toldBy(constant, s, was.withTexts(now))))),
                    graph.shown(constant) + " is told by " + caption.said() + " in " + in.said() + " too.");
        }
        String named = on.fieldFor(field);
        return said(ScreenBook.step(services, "Text button " + named,
                () -> keptText(services, caption.words()).or(() -> editParts(services, constant,
                        s -> s.withInput(named, Button.of(caption))))),
                named + " clicks " + caption.said() + " where it is read in " + in.said() + ".");
    }

    /**
     * A text button {@code field} on {@code constant} pressed on the line of the area {@code in} that shows the run's
     * value of {@code parameter} (2026-12-09): the row of a list naming the dealt account. Never a marker, so a field is
     * needed, and words are not given beside it.
     */
    public static String addSaying(StudioServices services, String constant, Area in, String text, String parameter,
                                   String field) {
        if (text != null && !text.isBlank()) {
            return NOT_WRITTEN + "give text or saysParameter, not both.";
        }
        String reference = parameter == null ? "" : parameter.strip();
        if (!ScreenTypes.isMethod(reference)) {
            return NOT_WRITTEN + "saysParameter is a parameter's method reference, Choice::login, not \"" + reference
                    + "\".";
        }
        if (field == null || field.isBlank()) {
            return NOT_WRITTEN + "words saying a parameter change from run to run, so they tell no screen: give field,"
                    + " the button pressed on them.";
        }
        if (in == null) return NOT_WRITTEN + "words are read in an area: give its anchor picture and its box.";
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen on = graph.screens().get(constant);
        if (on == null) return NOT_WRITTEN + "no screen " + constant + ".";
        Optional<Params.Of> says = SdkExprs.referred(services, Params.Of.class, reference);
        if (says.isEmpty()) return NOT_WRITTEN + "the bot has no parameter " + reference + ".";
        Caption caption = Caption.saying(says.get(), in);
        String named = on.fieldFor(field);
        return said(editParts(services, constant, s -> s.withInput(named, Button.of(caption))),
                named + " clicks the line showing " + reference + "'s value where it is read in " + in.said() + ".");
    }

    /**
     * {@code constant} reading the area {@code in} as the readout {@code field}: words by OCR, or a number by the bot's
     * digits {@code digits} when given; the one naming which one the screen shows when {@code subject}. What an area
     * or digits cut "read on this screen" writes.
     */
    public static String addReadout(StudioServices services, String constant, String field, Area in,
                                    String digits, boolean subject) {
        if (in == null) return NOT_WRITTEN + "a readout reads an area: give its anchor picture and its box.";
        PluginValues values = services.pluginValues();
        Optional<DigitSet> set = digits == null || values == null ? Optional.empty()
                : DIGITS.read(values, Member.of(digits.strip()));
        if (digits != null && set.isEmpty()) return NOT_WRITTEN + "the bot has no digits " + digits + " in Digits.";
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen on = graph.screens().get(constant);
        if (on == null) return NOT_WRITTEN + "no screen " + constant + ".";
        Readout made = set.map(s -> Readout.digits(in, s)).orElseGet(() -> Readout.text(in));
        Readout readout = subject ? made.subject() : made;
        String named = on.fieldFor(field);
        return said(editParts(services, constant, s -> s.withReadout(named, readout)),
                named + " reads " + in.said() + set.map(s -> " with Digits." + digits.strip()).orElse("")
                        + " on " + graph.shown(constant) + (subject ? ", naming which one it shows." : "."));
    }

    private static final Pattern SHAPE_NAME = Pattern.compile("[A-Z][A-Za-z0-9]*");
    private static final Pattern COMPONENT_NAME = Pattern.compile("[a-z][A-Za-z0-9]*");

    /**
     * A readout of {@code constant} reading each copy of {@code in}'s anchor picture as one row of the bot's shape
     * {@code shape}, its words in {@code in}, placed on each copy, its {@code component} (2026-12-01): {@code
     * Readout.each(Pictures.ACCOUNT_ROW_ICON).fields(ShapeField.of(Shapes.GoogleAccount::email, Readout.text(…)))}.
     * The user's own rows found by pictures and words, never by the tree, which a way picks by a parameter (way_pick).
     * The record is declared when the bot lacks it; one that lacks the component is refused. On the FX thread.
     */
    public static String addRowReadout(StudioServices services, String constant, String field, Area in, String shape,
                                       String component) {
        if (in == null) return NOT_WRITTEN + "a readout reads an area: give its anchor picture and its box.";
        String record = shape == null ? "" : shape.strip();
        String part = component == null ? "" : component.strip();
        if (!SHAPE_NAME.matcher(record).matches() || !COMPONENT_NAME.matcher(part).matches()) {
            return NOT_WRITTEN + "shape is a record's name (GoogleAccount) and component one of its parts (email).";
        }
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen on = graph.screens().get(constant);
        if (on == null) return NOT_WRITTEN + "no screen " + constant + ".";
        PluginValues values = services.pluginValues();
        Optional<RecordOf> held = values.records(SdkValues.SHAPES).stream()
                .filter(r -> r.name().equals(record)).findFirst();
        Optional<Component> has = held.flatMap(r -> r.components().stream()
                .filter(c -> c.name().equals(part)).findFirst());
        if (held.isPresent() && has.isEmpty()) return NOT_WRITTEN + "Shapes." + record + " has no " + part + ".";
        RecordOf shaped = held.orElse(null);
        Component piece = has.orElse(null);
        if (held.isEmpty()) {
            piece = Component.of(part, String.class);
            List<Component> parts = List.of(piece);
            Optional<String> failed = values.create(SdkValues.SHAPES)
                    .or(() -> values.addRecord(SdkValues.SHAPES, record, parts));
            if (failed.isPresent()) return NOT_WRITTEN + failed.get();
            shaped = RecordOf.of(record, parts);
        }
        // The record's accessor as the host finds it by the record and component it declares.
        Optional<ShapeField.Accessor> accessor = services.component(ShapeField.Accessor.class, SdkValues.SHAPES,
                shaped, piece).flatMap(SdkExprs::value);
        if (accessor.isEmpty()) return NOT_WRITTEN + "BotMaker finds no Shapes." + record + " " + part + " in the bot.";
        Readout readout = Readout.each(in.anchor()).fields(new ShapeField(accessor.get(), Readout.text(in)));
        String named = on.fieldFor(field);
        return said(editParts(services, constant, s -> s.withReadout(named, readout)),
                named + " reads each " + in.anchor().id() + " as a row of Shapes." + record + ", its " + part
                        + " in " + in.said() + " on " + graph.shown(constant)
                        + (held.isEmpty() ? "; declared Shapes." + record + "." : "."));
    }

    /** {@code constant} told by its words {@code text} no more; the {@code Texts} constant stays for its other uses. */
    public static String removeText(StudioServices services, String constant, String text) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen on = graph.screens().get(constant);
        if (on == null) return NOT_WRITTEN + "no screen " + constant + ".";
        String words = text == null ? "" : text.strip();
        Markers was = graph.markers(constant);
        List<Caption> now = was.texts().stream()
                .filter(c -> c.words() == null || !c.words().text().equalsIgnoreCase(words)).toList();
        if (now.size() == was.texts().size()) {
            return NOT_WRITTEN + graph.shown(constant) + " is not told by \"" + words + "\".";
        }
        return said(editParts(services, constant, s -> graph.toldBy(constant, s, was.withTexts(now))),
                graph.shown(constant) + " is told by \"" + words + "\" no more.");
    }

    /** The furthest a spot sits from its anchor, and a grid's step, in the anchor's sizes; the most rows or columns. */
    static final double FURTHEST_SPOT = 40;
    static final int MOST_CELLS = 30;

    /**
     * A new button of {@code constant}, field named from {@code field}, with no picture of its own: pressed {@code
     * across} of the bot's picture {@code anchor}'s widths right of its centre and {@code down} of its heights below;
     * a grid's cells when {@code grid} is given. Offsets past {@link #FURTHEST_SPOT}, more than {@link #MOST_CELLS}
     * rows or columns, or a picture the bot lacks are refused.
     */
    public static String addSpot(StudioServices services, String constant, String field, String anchor, double across,
                                 double down, Grid grid) {
        if (field == null || field.isBlank()) return NOT_WRITTEN + "name the spot: its field.";
        if (Math.abs(across) > FURTHEST_SPOT || Math.abs(down) > FURTHEST_SPOT || grid != null
                && (Math.abs(grid.across()) > FURTHEST_SPOT || Math.abs(grid.down()) > FURTHEST_SPOT)) {
            return NOT_WRITTEN + "a spot sits at most " + (int) FURTHEST_SPOT + " of its anchor's sizes away.";
        }
        if (grid != null && (grid.rows() > MOST_CELLS || grid.columns() > MOST_CELLS)) {
            return NOT_WRITTEN + "a grid has at most " + MOST_CELLS + " rows and columns.";
        }
        if (grid != null && (grid.columns() > 1 && grid.across() == 0 || grid.rows() > 1 && grid.down() == 0)) {
            return NOT_WRITTEN + "a grid's cells are some steps apart: give stepAcross for columns, stepDown for rows.";
        }
        if (anchor == null || !pictures(services).contains(anchor.strip())) {
            return NOT_WRITTEN + "the bot has no picture " + anchor + ": cut the anchor first.";
        }
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen on = graph.screens().get(constant);
        if (on == null) return NOT_WRITTEN + "no screen " + constant + ".";
        String named = on.fieldFor(field);
        Button spot = Button.beside(picture(services, anchor.strip()), across, down).grid(grid);
        return said(editParts(services, constant, s -> s.withInput(named, spot)),
                named + " is pressed " + (grid == null ? "" : "on " + grid.rows() + "×" + grid.columns() + " cells ")
                        + "beside " + anchor.strip() + ", only when it shows.");
    }

    /**
     * {@code constant}'s button {@code field} only ever found {@code side} of the bot's picture {@code anchor} (between
     * it and {@code other}), or of {@code words} read in the area {@code in}; {@link Place.Side#UNKNOWN}: found
     * anywhere again. The words are kept in the bot's {@code Texts} in the same step.
     */
    public static String setPlace(StudioServices services, String constant, String field, Place.Side side,
                                  String anchor, String other, String words, Area in) {
        ScreenGraph graph = ScreenBook.read(services);
        if (!(graph.input(constant, field).orElse(null) instanceof Button button)) {
            return NOT_WRITTEN + field + " is no button of " + graph.shown(constant) + ": only a button is placed.";
        }
        if (side == null || side == Place.Side.UNKNOWN) {
            return said(ScreenBook.edit(services, constant, inputOf(constant, field, Input.class,
                            x -> InputExprs.placed(x, null, null))),
                    field + " is found anywhere on " + graph.shown(constant) + " now.");
        }
        boolean byPicture = anchor != null && !anchor.isBlank();
        boolean byWords = words != null && !words.isBlank();
        if (byPicture == byWords) return NOT_WRITTEN + "a place is from one anchor: a picture or words.";
        Place place;
        if (byPicture) {
            for (String id : side == Place.Side.BETWEEN ? Arrays.asList(anchor, other) : List.of(anchor)) {
                if (id == null || !pictures(services).contains(id.strip())) {
                    return NOT_WRITTEN + "the bot has no picture " + id + (side == Place.Side.BETWEEN
                            ? ": between takes two pictures." : ".");
                }
            }
            ImageTemplate from = picture(services, anchor.strip());
            place = switch (side) {
                case ABOVE -> Place.above(from);
                case BELOW -> Place.below(from);
                case LEFT_OF -> Place.leftOf(from);
                case RIGHT_OF -> Place.rightOf(from);
                case NEAREST -> Place.nearest(from);
                case BETWEEN -> Place.between(from, picture(services, other.strip()));
                case UNKNOWN -> null;
            };
        } else {
            String said = words.strip();
            if (side == Place.Side.BETWEEN) return NOT_WRITTEN + "between takes two pictures.";
            if (said.length() > LONGEST_WORDS || said.contains("\n")) {
                return NOT_WRITTEN + "give the words on one line, up to " + LONGEST_WORDS + " letters.";
            }
            if (in == null) return NOT_WRITTEN + "words are read in an area: give its anchor picture and its box.";
            Caption caption = Caption.of(Words.of(said), in);
            place = switch (side) {
                case ABOVE -> Place.above(caption);
                case BELOW -> Place.below(caption);
                case LEFT_OF -> Place.leftOf(caption);
                case RIGHT_OF -> Place.rightOf(caption);
                case NEAREST -> Place.nearest(caption);
                case BETWEEN, UNKNOWN -> null;
            };
        }
        Place at = place;
        Expr<ImageTemplate> from = byPicture ? SdkExprs.picture(services, anchor.strip()) : null;
        Expr<ImageTemplate> to = byPicture && side == Place.Side.BETWEEN ? SdkExprs.picture(services, other.strip())
                : null;
        String done = field + " is found " + at.label() + " now.";
        Supplier<Optional<String>> write = () -> ScreenBook.edit(services, constant, inputOf(constant, field,
                Input.class, x -> InputExprs.placed(x, at, InputExprs.place(at, from, to))));
        if (at.words() == null) return said(write.get(), done);
        return said(ScreenBook.step(services, "Place " + field, () -> keptText(services, at.words().words())
                .or(write)), done);
    }

    /**
     * The area {@code box} of {@code frame} makes beside the bot's picture {@code anchor}, measured from where the
     * picture is found on that frame (2026-11-09): what a tool writes from two cuts, the anchor's and the box's. Empty
     * when the bot has no such picture, the frame does not show it, or the box has no size or leaves the frame.
     */
    public static Optional<Area> areaBeside(StudioServices services, String anchor, Rect box, BufferedImage frame) {
        if (anchor == null || box == null || frame == null
                || Frames.within(frame, box.x(), box.y(), box.width(), box.height()).isEmpty()
                || !pictures(services).contains(anchor.strip())) {
            return Optional.empty();
        }
        ImageTemplate picture = picture(services, anchor.strip());
        return Frames.found(services.resourcesDir(), Frames.confidence(services), picture, frame)
                .map(found -> Area.between(picture, found, box));
    }

    /** Why {@link #areaBeside} gave no area for {@code anchor}. */
    public static String noArea(String anchor) {
        return NOT_WRITTEN + "an area is measured from a picture the frame shows, its box inside the frame: "
                + (anchor == null || anchor.isBlank() ? "name its anchor picture"
                : "the bot has no picture " + anchor.strip() + ", this frame does not show it, or the box leaves the"
                + " frame; cut the anchor first")
                + ".";
    }

    /** {@code words} as a constant of the bot's {@code Texts}: the one holding it already, else a new one. */
    public static Optional<String> keptText(StudioServices services, Words words) {
        PluginValues values = services.pluginValues();
        List<Member> members = TEXTS.members(values);
        if (members.stream().anyMatch(m -> TEXTS.read(values, m).filter(words::equals).isPresent())) {
            return Optional.empty();
        }
        Optional<String> missing = values.create(TEXTS.value());
        if (missing.isPresent()) return missing;
        Set<String> taken = new HashSet<>();
        members.forEach(m -> taken.add(m.name()));
        return TEXTS.add(values, Member.of(textName(words.text(), taken)), words);
    }

    /** A constant's name for {@code text}, none of {@code taken}: {@code "Dragons guild"} is {@code DRAGONS_GUILD}. */
    static String textName(String text, Set<String> taken) {
        String base = text.strip().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (base.length() > TEXT_NAME_LENGTH) base = base.substring(0, TEXT_NAME_LENGTH).replaceAll("_+$", "");
        if (base.isEmpty()) base = "TEXT";
        else if (Character.isDigit(base.charAt(0))) base = "TEXT_" + base;
        String name = base;
        for (int i = 2; taken.contains(name); i++) name = base + "_" + i;
        return name;
    }

    /**
     * Records that {@code from}'s field {@code viaField} leads to {@code to}, a screen mapped already: one more way into
     * it, the input untried again so its result is the screen it opens — what try_input writes for an input that led
     * to one mapped already, done by hand.
     */
    public static String addWay(StudioServices services, String to, String from, String viaField) {
        return addWay(services, to, from, PartKey.own(viaField));
    }

    /**
     * {@link #addWay(StudioServices, String, String, String)} through {@code from}'s part {@code part}: a group's
     * writes the group's reference ({@code Groups.NAV_BAR.portal}), and leaves the group's part as it is.
     */
    public static String addWay(StudioServices services, String to, String from, PartKey part) {
        ScreenGraph graph = ScreenBook.read(services);
        Optional<String> refused = wayRefused(graph, to, from, part);
        if (refused.isPresent()) return NOT_WRITTEN + refused.get();
        Optional<String> failed = ScreenBook.step(services, "Add a way into " + graph.shown(to),
                () -> (part instanceof PartKey.Own own
                        ? ScreenBook.edit(services, from, inputOf(from, own.field(), Input.class, InputExprs::untried))
                        : Optional.<String>empty())
                        .or(() -> editWays(services, to, s -> withWay(s, from, part))));
        return said(failed, graph.shown(from) + "'s " + part + " leads to " + graph.shown(to) + ".");
    }

    /** Why {@code from}'s {@code viaField} may not be made a way into {@code to}; empty when it may. */
    public static Optional<String> wayRefused(ScreenGraph graph, String to, String from, String viaField) {
        return wayRefused(graph, to, from, PartKey.own(viaField));
    }

    /** Why {@code from}'s part {@code part}, its own field or a group's, may not be made a way into {@code to}. */
    public static Optional<String> wayRefused(ScreenGraph graph, String to, String from, PartKey part) {
        MapScreen target = graph.screens().get(to);
        MapScreen on = graph.screens().get(from);
        if (target == null || on == null) {
            return Optional.of("no screen " + (target == null ? to : from) + " in the map.");
        }
        String viaField = part.toString();
        if (on.input(part).isEmpty()) return Optional.of(graph.shown(from) + " has no input " + viaField + ".");
        if (to.equals(from)) {
            return Optional.of("an input that stays on its own screen changes it in place: set it tried, opening "
                    + "nothing.");
        }
        if (target.isPopup()) {
            return Optional.of(graph.shown(to) + " is a popup, opened by the game itself: no way leads into it.");
        }
        if (target.isStart()) {
            return Optional.of(graph.shown(to) + " is the screen the game opens on: no way leads into it.");
        }
        if (!on.isPopup() && MapTools.goesBack(graph, from, to)) {
            return Optional.of(graph.shown(to) + " is the screen above it: use " + viaField + " as its way back.");
        }
        if (graph.above(from).contains(to)) {
            return Optional.of(graph.shown(from) + " is reached through " + graph.shown(to) + ": set " + viaField
                    + " as leaving for a screen reached otherwise.");
        }
        if (target.ways().stream().anyMatch(way -> wayFrom(graph, way, from, part))) {
            return Optional.of(viaField + " leads to " + graph.shown(to) + " already.");
        }
        return Optional.empty();
    }

    /** {@code screen} with one more way in, through {@code from}'s field {@code viaField}. */
    static MapScreen withWay(MapScreen screen, String from, String viaField) {
        return withWay(screen, from, PartKey.own(viaField));
    }

    /** {@code screen} with one more way in, through {@code from}'s part {@code part}, by the part's reference. */
    static MapScreen withWay(MapScreen screen, String from, PartKey part) {
        Way way = Way.of(part.reference(from));
        // A screen no way reached yet (a page Discover settled off the tree) hangs under the first one.
        if (screen.from() == null && screen.setup().alsoFrom().isEmpty()) return screen.setup(s -> s.fromWay(way));
        return rooted(screen).setup(s -> {
            List<Way> ways = new ArrayList<>(s.alsoFrom());
            ways.add(way);
            return s.alsoFrom(ways);
        });
    }

    /**
     * {@code screen} with its first other way in as its tree's when it has none there, as a map made before
     * {@link #withWay} did so has it: the screen it opens from is then its parent, a link back to it its way back.
     */
    static MapScreen rooted(MapScreen screen) {
        List<Way> also = screen.setup().alsoFrom();
        if (screen.from() != null || also.isEmpty()) return screen;
        return screen.setup(s -> s.fromWay(also.getFirst()).alsoFrom(also.subList(1, also.size())));
    }

    /**
     * Takes {@code to}'s way in through {@code from}'s field {@code viaField} off the map: its next way in becomes the
     * tree's when it was the tree's. Refused for a screen's only way in through an input: the screen is deleted
     * instead. A way on its own ({@code viaField} null) may go last: the screen is the first one again.
     */
    public static String removeWay(StudioServices services, String to, String from, String viaField) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(to);
        if (ways(screen).stream().noneMatch(way -> wayFrom(graph, way, from, viaField))) {
            return noWay(graph, to, from, viaField);
        }
        if (viaField != null && screen.from() != null && withoutWay(graph, screen, from, viaField).ways().isEmpty()) {
            return NOT_WRITTEN + "that is " + graph.shown(to) + "'s only way in: delete " + graph.shown(to)
                    + " instead, or take it for a change of " + graph.shown(from) + " in place (not a screen).";
        }
        return said(editWays(services, to, s -> withoutWay(graph, s, from, viaField)),
                "Took " + graph.shown(to) + "'s way in from " + graph.shown(from)
                        + (viaField == null ? " on its own" : " by " + viaField) + " off the map.");
    }

    /** {@code screen} without its ways in through {@code from}'s {@code viaField}; the tree's is its next one. */
    private static MapScreen withoutWay(ScreenGraph graph, MapScreen screen, String from, String viaField) {
        return screen.setup(s -> {
            List<Way> also = s.alsoFrom().stream().filter(way -> !wayFrom(graph, way, from, viaField)).toList();
            if (s.from() == null || !wayFrom(graph, s.from(), from, viaField)) return s.alsoFrom(also);
            return also.isEmpty() ? s.fromWay(null).alsoFrom(also)
                    : s.fromWay(also.getFirst()).alsoFrom(also.subList(1, also.size()));
        });
    }

    /** {@code screen}'s ways in, the tree's first; none for no screen. */
    private static List<Way> ways(MapScreen screen) {
        return screen == null ? List.of() : screen.ways();
    }

    private static String noWay(ScreenGraph graph, String to, String from, String viaField) {
        return NOT_WRITTEN + graph.shown(to) + " has no way in from " + graph.shown(from)
                + (viaField == null ? " on its own." : " by " + viaField + ".");
    }

    /** Whether {@code way} leaves {@code from} by its field {@code viaField}, or on its own ({@code viaField} null). */
    private static boolean wayFrom(ScreenGraph graph, Way way, String from, String viaField) {
        if (viaField == null) return way.isOnItsOwn() && graph.onScreen(way).filter(from::equals).isPresent();
        return wayFrom(graph, way, from, PartKey.own(viaField));
    }

    /** Whether {@code way} leaves {@code from} by its part {@code via}, its own field or a group's. */
    private static boolean wayFrom(ScreenGraph graph, Way way, String from, PartKey via) {
        return graph.keyOn(from, way.via()).filter(via::equals).isPresent();
    }

    /**
     * Takes {@code constant}'s own way back off, a walk then closing it by the usual close button: the input
     * it was stays an input of the screen, untried again.
     */
    public static String removeBack(StudioServices services, String constant) {
        ScreenGraph graph = ScreenBook.read(services);
        MapScreen screen = graph.screens().get(constant);
        if (screen == null || screen.back() == null) return NOT_WRITTEN + "it has no way back of its own.";
        Optional<String> field = graph.nameOf(screen.back()).filter(n -> n.screen().equals(constant))
                .map(InputName::field);
        String was = field.orElse(screen.back().label());
        return said(ScreenBook.edit(services, constant, fields -> {
                    field.flatMap(f -> fields.field(f, Input.class))
                            .ifPresent(input -> fields.set(field.get(), InputExprs.untried(input)));
                    return backAs(services, constant, fields, null);
                }),
                "No way back of its own: a walk closes it by the usual close button, never a key. " + was
                        + " is untried on it again.");
    }

    /**
     * Where {@code constant}'s way back lands when that is not the screen that opened it ({@code Setup.backTo}): the
     * screen {@code typed} names, or its opener again when blank.
     */
    public static String backTo(StudioServices services, String constant, String typed) {
        ScreenGraph graph = ScreenBook.read(services);
        if (typed == null || typed.isBlank()) {
            return said(editSetup(services, constant, x -> SetupExprs.value(x, SetupExprs.BACK_TO,
                            s -> s.backTo(null), null)),
                    graph.shown(constant) + "'s way back lands on the screen that opened it again.");
        }
        Optional<String> to = ScreenBook.find(graph, typed);
        if (to.isEmpty()) return NOT_WRITTEN + "no screen " + typed.strip() + " in the map.";
        if (to.get().equals(constant)) return NOT_WRITTEN + "a way back lands on another screen than its own.";
        Screen landing = BotConstants.screen(to.get());
        return said(editSetup(services, constant, x -> SetupExprs.value(x, SetupExprs.BACK_TO,
                        s -> s.backTo(landing), SdkExprs.screen(services, landing))),
                graph.shown(constant) + "'s way back lands on " + graph.shown(to.get()) + ".");
    }

    /**
     * Adds {@code picture} to what tells {@code constant} apart: one more marker, all of which show, or one it never
     * shows ({@code absent}). Refused when another screen's shot shows the set too: a run would take that one for it.
     * Off the FX thread, unlike the other edits: it matches the set over every other screen's shot.
     */
    public static String addMarker(StudioServices services, String constant, ImageTemplate picture, boolean absent) {
        MapScreen screen = FxCall.call(() -> ScreenBook.read(services)).screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        String id = picture.id();
        Optional<String> scrolls = inArea(constant, screen, part -> part instanceof Button button
                && button.picture() != null && button.picture().id().equals(id));
        if (scrolls.isPresent()) return scrollsAway(id, scrolls.get());
        Markers was = Markers.of(screen);
        if (holds(absent ? was.shown() : was.absent(), id)) {
            return NOT_WRITTEN + id + " is " + (absent ? "one of its markers" : "a picture it never shows")
                    + ": remove it from there first.";
        }
        if (holds(absent ? was.absent() : was.shown(), id)) return "It is told by " + toldSaid(screen, was) + " already.";
        Markers now = absent ? was.withPictures(was.shown(), plus(was.absent(), picture))
                : was.withPictures(plus(was.shown(), picture), was.absent());
        return toldBy(services, constant, now);
    }

    /**
     * Adds {@code element}, the bot's {@code Elements.<name>}, to what tells {@code constant} apart: one more element
     * its tree holds, or one it never holds ({@code absent}). An app's screen told so survives a density change, which
     * loses a picture (2026-11-27). Refused as {@link #addMarker} is. Off the FX thread.
     */
    public static String addElementMarker(StudioServices services, String constant, String name, Element element,
                                          boolean absent) {
        MapScreen screen = FxCall.call(() -> ScreenBook.read(services)).screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        Optional<String> scrolls = inArea(constant, screen, part -> element.equals(elementOf(part)));
        if (scrolls.isPresent()) return scrollsAway("Elements." + name, scrolls.get());
        Marked marked = withElement(Markers.of(screen), name, element, absent);
        return marked.now() == null ? marked.said() : toldBy(services, constant, marked.now());
    }

    /**
     * The area field of the first part of {@code screen}, the screen {@code constant}, that {@code is} and that sits in
     * one of its scrolling areas (2026-11-28); empty when none does.
     */
    static Optional<String> inArea(String constant, MapScreen screen, Predicate<ScreenPart> is) {
        if (screen.areas().isEmpty()) return Optional.empty();
        return Stream.concat(screen.inputs().values().stream(), screen.readouts().values().stream())
                .map(ScreenPart.class::cast).filter(is).map(screen::areaFieldOf)
                .flatMap(Optional::stream)
                .findFirst();
    }

    /** The id of the picture {@code area} is measured from; null for a box of the frame. */
    private static String anchorId(Area area) {
        return area.isOfFrame() ? null : area.anchor().id();
    }

    /** The element a part is found by in a tree; null for one found by its picture or words. */
    private static Element elementOf(ScreenPart part) {
        return switch (part) {
            case Button button -> button.element();
            case Readout readout -> readout.element();
            default -> null;
        };
    }

    /** Why a marker of a part inside an area is not written: shown or never shown, it scrolls in and out. */
    static String scrollsAway(String part, String area) {
        return NOT_WRITTEN + part + " sits in the scrolling area " + area + ", so it scrolls in and out and tells "
                + "nothing of the screen: mark a picture of the part that stays instead.";
    }

    /** A set with an element added, or, {@code now} null, why it is not: refused, or held already. */
    record Marked(Markers now, String said) {}

    /** {@code was} with {@code element} (the bot's {@code Elements.<name>}) held, or never held when {@code absent}. */
    static Marked withElement(Markers was, String name, Element element, boolean absent) {
        if ((absent ? was.elements() : was.absentElements()).contains(element)) {
            return new Marked(null, NOT_WRITTEN + "Elements." + name + " is " + (absent ? "one of its markers"
                    : "an element it never holds") + ": remove it from there first.");
        }
        if ((absent ? was.absentElements() : was.elements()).contains(element)) {
            return new Marked(null, "It is told by " + was.said() + " already.");
        }
        List<Element> more = new ArrayList<>(absent ? was.absentElements() : was.elements());
        more.add(element);
        return new Marked(absent ? was.withElements(was.elements(), more) : was.withElements(more,
                was.absentElements()), null);
    }

    /**
     * Takes {@code picture} off what tells {@code constant} apart, its markers or the pictures it never shows. Refused
     * for its last marker, and when another screen's shot shows what is left. Off the FX thread, as {@link #addMarker}.
     */
    public static String removeMarker(StudioServices services, String constant, String picture) {
        MapScreen screen = FxCall.call(() -> ScreenBook.read(services)).screens().get(constant);
        if (screen == null) return NOT_WRITTEN + "no screen " + constant + " in the map.";
        Markers was = Markers.of(screen);
        String id = picture == null ? "" : picture.strip();
        // An element marker is named as said() names it (its shot's name), a picture by its id (2026-11-28: one of
        // several element markers could not be taken off).
        boolean element = was.elements().stream().anyMatch(e -> named(e, id))
                || was.absentElements().stream().anyMatch(e -> named(e, id));
        Markers.Selection selection = Markers.Selection.of(screen);
        if (holds(selection.shown(), id) || holds(selection.absent(), id)) {
            return NOT_WRITTEN + id + " is a look of a tab of its group, which its selected tab tells it by: its "
                    + "setup's selected names that tab.";
        }
        if (!holds(was.shown(), id) && !holds(was.absent(), id) && !element) {
            return NOT_WRITTEN + "it is told by " + toldSaid(screen, was) + ", not " + id + ".";
        }
        Markers now = was.withPictures(minus(was.shown(), id), minus(was.absent(), id))
                .withElements(was.elements().stream().filter(e -> !named(e, id)).toList(),
                        was.absentElements().stream().filter(e -> !named(e, id)).toList());
        if (!now.any()) return NOT_WRITTEN + id + " is its last marker: add another first.";
        return toldBy(services, constant, now);
    }

    /**
     * {@code markers} without the looks {@code screen}'s selected tab adds ({@code Markers.Selection}): what an edit of
     * its markers can change, as the tab's looks are the tab's.
     */
    static Markers ownMarkers(MapScreen screen, Markers markers) {
        Markers.Selection selection = Markers.Selection.of(screen);
        if (selection.tab() == null) return markers;
        // A look the screen tells by itself as well stays its own.
        Markers untabbed = Markers.of(screen.setup(s -> s.selected(null)));
        Set<String> mine = Stream.concat(untabbed.shown().stream(), untabbed.absent().stream())
                .map(ImageTemplate::id).collect(Collectors.toSet());
        Set<String> tab = Stream.concat(selection.shown().stream(), selection.absent().stream())
                .map(ImageTemplate::id).filter(id -> !mine.contains(id)).collect(Collectors.toSet());
        return markers.withPictures(markers.shown().stream().filter(p -> !tab.contains(p.id())).toList(),
                markers.absent().stream().filter(p -> !tab.contains(p.id())).toList());
    }

    /** {@code markers} of {@code screen} said with its selected tab named, not each look of its group. */
    static String toldSaid(MapScreen screen, Markers markers) {
        Optional<PartKey> tab = Markers.Selection.of(screen).tab() == null ? Optional.empty()
                : screen.keyOf(screen.setup().selected());
        if (tab.isEmpty()) return markers.said();
        Markers own = ownMarkers(screen, markers);
        return (own.any() ? own.said() + " and " : "") + "its selected tab " + tab.get();
    }

    /** {@code constant} told by {@code now}, unless another screen's shot shows it too. */
    private static String toldBy(StudioServices services, String constant, Markers now) {
        ScreenGraph graph = FxCall.call(() -> ScreenBook.read(services));
        Optional<MapAudit.Clash> clash = MapAudit.clash(services.resourcesDir(), MapAudit.confidence(services),
                MapAudit.cuts(services, graph), graph, constant, now);
        if (clash.isPresent()) return NOT_WRITTEN + MapTools.clashSaid(graph, constant, now, clash.get());
        return said(FxCall.call(() -> editParts(services, constant, s -> graph.toldBy(constant, s, now))),
                "Told by " + toldSaid(graph.screens().get(constant), now) + ".");
    }

    private static boolean named(Element element, String id) {
        return ElementMatch.named(element).equalsIgnoreCase(id);
    }

    private static boolean holds(List<ImageTemplate> pictures, String id) {
        return pictures.stream().anyMatch(p -> p.id().equalsIgnoreCase(id));
    }

    private static List<ImageTemplate> plus(List<ImageTemplate> pictures, ImageTemplate picture) {
        List<ImageTemplate> more = new ArrayList<>(pictures);
        more.add(picture);
        return more;
    }

    private static List<ImageTemplate> minus(List<ImageTemplate> pictures, String id) {
        return pictures.stream().filter(p -> !p.id().equalsIgnoreCase(id)).toList();
    }

    /** {@code constant}'s look {@code look} shown only while {@code when} answers true; {@code null}: nothing says. */
    public static String setLookWhen(StudioServices services, String constant, String look, BooleanSupplier when) {
        return setLookWhen(services, constant, look, new Given(when, null));
    }

    /** {@code constant}'s look {@code look} shown only while {@code given}'s condition answers true. */
    static String setLookWhen(StudioServices services, String constant, String look, Given given) {
        BooleanSupplier when = given.when();
        Expr<? extends BooleanSupplier> written = given.written() != null ? given.written() : SetupExprs.plain(when);
        return withLook(services, constant, look, had -> had.when(when),
                x -> x.setOrRemove(SetupExprs.VARIANT_WHEN, written), name -> written == null
                ? "No method says when " + name + " shows." : name + " shows only while " + (given.written() != null
                ? given.written().label().orElse("its method") : ScreenTypes.sourceOf(when)) + ".");
    }

    /**
     * {@code constant}'s look {@code look}, its markers telling the screen alone when {@code standalone}: the page
     * another device draws otherwise (2026-12-05, the user's call).
     */
    public static String setLookStandalone(StudioServices services, String constant, String look, boolean standalone) {
        return withLook(services, constant, look, had -> standalone ? had.standalone()
                        : new ScreenVariant(had.name(), had.markers(), had.absent(), had.inputs(), had.when(), had.shot(),
                        false),
                x -> standalone ? x.remove(SetupExprs.STANDALONE).add(SetupExprs.STANDALONE)
                        : x.remove(SetupExprs.STANDALONE),
                name -> standalone ? name + "'s markers tell the screen alone" + (looksMarked(services, constant, look)
                        ? "." : ", once it has one: cut it with screenLook " + name + " and marker.")
                        : name + "'s markers tell it apart only once the screen's own showed.");
    }

    private static boolean looksMarked(StudioServices services, String constant, String look) {
        MapScreen screen = ScreenBook.read(services).screens().get(constant);
        return screen != null && screen.variants().stream()
                .anyMatch(v -> v.name().equalsIgnoreCase(look.strip()) && v.hasMarker());
    }

    /** {@code constant}'s look {@code look} as {@code change} makes it, {@code done} saying so; why not otherwise. */
    private static String withLook(StudioServices services, String constant, String look,
                                   UnaryOperator<ScreenVariant> change, UnaryOperator<Expr<ScreenVariant>> written,
                                   Function<String, String> done) {
        MapScreen screen = ScreenBook.read(services).screens().get(constant);
        Optional<ScreenVariant> had = screen == null || look == null ? Optional.empty() : screen.variants().stream()
                .filter(v -> v.name().equalsIgnoreCase(look.strip())).findFirst();
        if (had.isEmpty()) {
            return NOT_WRITTEN + "no look " + look + " of it" + (screen == null || screen.variants().isEmpty() ? ""
                    : ": its looks are " + String.join(", ", screen.variants().stream().map(ScreenVariant::name)
                    .toList())) + ".";
        }
        String name = had.get().name();
        return said(editSetup(services, constant, x -> SetupExprs.variant(x, name, written, change)),
                done.apply(had.get().name()));
    }

    /** {@code constant}'s field {@code field} there only while {@code when} answers true; {@code null}: nothing says. */
    public static String setInputWhen(StudioServices services, String constant, String field, BooleanSupplier when) {
        return setInputWhen(services, constant, field, new Given(when, null));
    }

    /** {@code constant}'s field {@code field} there only while {@code given}'s condition answers true. */
    static String setInputWhen(StudioServices services, String constant, String field, Given given) {
        BooleanSupplier when = given.when();
        Expr<? extends BooleanSupplier> written = given.written() != null ? given.written()
                : when == null ? null : Expr.of(when);
        return said(ScreenBook.edit(services, constant, inputOf(constant, field, Input.class,
                        x -> InputExprs.when(x, when, written))),
                written == null ? "No method says when " + field + " is there."
                        : field + " is there only while " + (given.written() != null
                        ? given.written().label().orElse("its method") : ScreenTypes.sourceOf(when)) + ".");
    }

    /**
     * Puts each screen {@code corners} names at its card's corner on 🗺 Screens' map; a screen already there is not
     * written. Nothing a run reads changes.
     */
    public static String move(StudioServices services, Map<String, Point> corners) {
        ScreenGraph graph = ScreenBook.read(services);
        Map<String, Point> moving = new LinkedHashMap<>();
        corners.forEach((constant, corner) -> {
            MapScreen screen = graph.screens().get(constant);
            if (screen != null && !Objects.equals(screen.at(), corner)) moving.put(constant, corner);
        });
        if (moving.isEmpty()) return "Nothing moved.";
        // One step of Studio's undo for the whole drag, however many cards it pinned.
        String label = moving.size() == 1 ? "Move " + graph.shown(moving.keySet().iterator().next())
                : "Move " + moving.size() + " cards";
        // The map read once for every card: one read per card took Tidy half a minute on 63 screens (2026-11-21).
        Map<String, Function<ScreenFields, Optional<String>>> changes = new LinkedHashMap<>();
        moving.forEach((constant, corner) -> changes.put(constant, setupOf(constant,
                x -> SetupExprs.value(x, SetupExprs.AT, s -> s.at(corner), SetupExprs.plain(corner)))));
        return said(ScreenBook.editAll(services, label, changes),
                moving.size() == 1 ? "Moved 1 screen." : "Moved " + moving.size() + " screens.");
    }

    /** Puts every card of 🗺 Screens' map back where the layout puts it: no screen keeps a corner of its own. */
    public static String tidy(StudioServices services) {
        ScreenGraph graph = ScreenBook.read(services);
        Map<String, Function<ScreenFields, Optional<String>>> changes = new LinkedHashMap<>();
        graph.screens().forEach((constant, screen) -> {
            if (screen.at() != null) {
                changes.put(constant, setupOf(constant, x -> SetupExprs.value(x, SetupExprs.AT, s -> s.at(null), null)));
            }
        });
        if (changes.isEmpty()) return "Every card is where the layout puts it.";
        return said(ScreenBook.editAll(services, "Tidy the map", changes), "Every card is where the layout puts it.");
    }

    /** The bot's picture {@code name}, as its constant holds it. */
    public static ImageTemplate picture(StudioServices services, String name) {
        return ScreenBook.picture(services, name);
    }

    /** Every picture the bot has, by name. */
    public static List<String> pictures(StudioServices services) {
        Path resources = services.resourcesDir();
        if (resources == null) return List.of();
        List<String> names = new ArrayList<>();
        for (Path file : TemplateLibrary.list(resources)) {
            if (!TemplateLibrary.isUnmodifiedDefaultTemplate(file)) names.add(TemplateLibrary.baseName(file));
        }
        names.sort(String::compareTo);
        return names;
    }

    /** Why {@code method} may not be written as a condition: it is no method reference. Empty when it is, or is blank. */
    static Optional<String> notMethod(String method) {
        return method == null || method.isBlank() || ScreenTypes.isMethod(method) ? Optional.empty()
                : Optional.of("\"" + method.strip() + "\" is no method reference (Firestone::eventOn).");
    }

    /**
     * A condition an edit was given, or why it may not be written.
     *
     * @param when    the condition; {@code null} for none (always), or for a method whose value cannot be read here
     * @param written the bot's method as the host names it ({@code Bot::eventOn}); {@code null} for a fact's test
     * @param refused why not; {@code null} when it may
     */
    record Given(BooleanSupplier when, Expr<? extends BooleanSupplier> written, String refused) {

        Given(BooleanSupplier when, String refused) {
            this(when, null, refused);
        }

        static Given refused(String why) {
            return new Given(null, why);
        }
    }

    /**
     * The condition {@code method} names, {@code Firestone::eventOn}, or a test of the during-a-run fact {@code fact}
     * ({@code Progress::gold}) by {@code test} against {@code value}, read as the fact's type: {@code int},
     * {@code boolean} or {@code String}. Neither: none. A fact of another type, a constant of the bot's own, is tested
     * in the bot's Java, never here.
     */
    static Given condition(StudioServices services, String method, String fact, ParamCheck.Test test, String value) {
        boolean tested = fact != null && !fact.isBlank();
        if (tested && method != null && !method.isBlank()) return Given.refused("Give a method or a fact, not both.");
        if (!tested && (test != null || value != null && !value.isBlank())) {
            return Given.refused("Give the fact the test is of (fact Progress::gold).");
        }
        if (!tested) {
            Optional<String> notMethod = notMethod(method);
            if (notMethod.isPresent() || method == null || method.isBlank()) {
                return notMethod.map(Given::refused).orElseGet(() -> new Given(null, null));
            }
            return SdkExprs.reference(services, Condition.class, method)
                    .map(found -> new Given(SdkExprs.value(found).orElse(null), found, null))
                    .orElseGet(() -> Given.refused("The bot has no method " + method.strip()
                            + " answering true or false."));
        }
        if (!ScreenTypes.isMethod(fact)) return Given.refused("\"" + fact.strip() + "\" is no fact (Progress::gold).");
        if (test == null) {
            return Given.refused("Give the fact's test: at_least, at_most, is, is_true, is_set, is_unset or same_as.");
        }
        if (test == ParamCheck.Test.HAS) return Given.refused("A row test (has) is not written here yet.");
        String named = fact.strip();
        Optional<SdkExprs.Fact> found = SdkExprs.fact(services, named);
        if (found.isEmpty() || found.get().held() == null) {
            return Given.refused("No fact " + named + "; add it first (add_fact).");
        }
        Params.Of<?, ?> checked = found.get().held();
        String type = found.get().type();
        String wanted = switch (test) {
            case AT_LEAST, AT_MOST -> "int";
            case IS_TRUE -> "boolean";
            case IS, IS_SET, IS_UNSET, SAME_AS, HAS -> type;
        };
        if (!wanted.equals(type)) return Given.refused(named + " is a " + type + "; that test needs a " + wanted + ".");
        if (test == ParamCheck.Test.IS_TRUE || test == ParamCheck.Test.IS_SET || test == ParamCheck.Test.IS_UNSET) {
            return new Given(ScreenTypes.test(checked, test, null), null);
        }
        if (test == ParamCheck.Test.SAME_AS) {
            Other other = otherFact(services, found.get(), named, value);
            if (other.refused() != null) return Given.refused(other.refused());
            if (other.fact().held() == null) return Given.refused("No fact " + value.strip() + "; add it first (add_fact).");
            return new Given(ScreenTypes.sameAsTest(checked, other.fact().held()), null);
        }
        if (value == null) return Given.refused("Give the value " + named + " is tested against.");
        Object read = switch (type) {
            case "int" -> integer(value.strip());
            case "boolean" -> value.strip().equals("true") || value.strip().equals("false")
                    ? Boolean.valueOf(value.strip()) : null;
            case "String" -> value;
            default -> null;
        };
        if (read == null) {
            return Given.refused(List.of("int", "boolean", "String").contains(type)
                    ? "\"" + value + "\" is no " + type + "."
                    : named + " is a " + type + ", a type of the bot's: test it in the bot's Java.");
        }
        return new Given(ScreenTypes.test(checked, test, read), null);
    }

    /** The fact a {@code same_as} test compares with, or why it cannot be ({@link #otherFact}). */
    public record Other(SdkExprs.Fact fact, String refused) {}

    /**
     * The fact {@code other} names, which a {@code same_as} test compares {@code tested} ({@code named} as typed) with,
     * or why it cannot be: no fact of the bot's, the same one, or one of another type (2026-12-09).
     */
    public static Other otherFact(StudioServices services, SdkExprs.Fact tested, String named, String other) {
        if (other == null || other.isBlank()) {
            return new Other(null, "same_as compares with another fact: give it as a method reference "
                    + "(Progress::boundGameId).");
        }
        Optional<SdkExprs.Fact> found = SdkExprs.fact(services, other);
        if (found.isEmpty()) return new Other(null, "No fact " + other.strip() + "; add it first (add_fact).");
        if (found.get().same(tested)) {
            return new Other(null, named + " is always the same as itself: name another fact.");
        }
        if (!found.get().type().equals(tested.type())) {
            return new Other(null, other.strip() + " is a " + found.get().type() + " and " + named + " a "
                    + tested.type() + ": same_as compares facts of one type.");
        }
        return new Other(found.get(), null);
    }

    private static Integer integer(String text) {
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException notOne) {
            return null;
        }
    }

    /**
     * Runs {@code write} as one step of Studio's history named {@code label}, the map read again after it: for a
     * window of another package that writes the bot's Java, as the 🎯 Goals window does. Empty when written, else why
     * not.
     */
    public static Optional<String> historyStep(StudioServices services, String label,
                                               Supplier<Optional<String>> write) {
        return ScreenBook.step(services, label, write);
    }

    /**
     * {@code constant}'s setup as {@code change} writes it, as the bot wrote it: its calls by method reference, every
     * other call, constant and comment kept (plan {@code 2026-12-13-plugin-expressions.md} phase 5). Empty when written,
     * else why not.
     */
    static Optional<String> editSetup(StudioServices services, String constant, UnaryOperator<Expr<Setup>> change) {
        return ScreenBook.edit(services, constant, setupOf(constant, change));
    }

    /**
     * Each screen's setup of {@code changes} as its change writes it, in one step named {@code label}; each the host
     * takes is written even when another is refused. Empty when all were written, else why one was not.
     */
    static Optional<String> editSetupEach(StudioServices services, String label,
                                          Map<String, UnaryOperator<Expr<Setup>>> changes) {
        Map<String, Function<ScreenFields, Optional<String>>> edits = new LinkedHashMap<>();
        changes.forEach((constant, change) -> edits.put(constant, setupOf(constant, change)));
        return ScreenBook.editEach(services, label, edits);
    }

    /** The edit of a screen's fields that writes {@code constant}'s setup as {@code change} does. */
    static Function<ScreenFields, Optional<String>> setupOf(String constant, UnaryOperator<Expr<Setup>> change) {
        return fields -> {
            Optional<Expr<Setup>> was = fields.setup();
            if (was.isEmpty()) return Optional.of("Screens." + constant + "'s setup is written by hand: change it in "
                    + "the Java.");
            try {
                fields.setup(change.apply(was.get()));
                return Optional.empty();
            } catch (Expr.Refused refused) {
                return Optional.of(refused.getMessage());
            } catch (IllegalArgumentException wrong) {
                return Optional.of(wrong.getMessage());
            }
        };
    }

    /**
     * The edit of a screen's fields that writes {@code constant}'s field {@code field}, a {@code type}, as {@code
     * change} does; refused when it has none the map reads.
     */
    static <T extends ScreenPart> Function<ScreenFields, Optional<String>> inputOf(String constant, String field,
                                                                                   Class<T> type,
                                                                                   UnaryOperator<Expr<T>> change) {
        return fields -> {
            Optional<Expr<T>> was = fields.field(field, type);
            if (was.isEmpty()) {
                return Optional.of(constant + " has no " + type.getSimpleName().toLowerCase(Locale.ROOT) + " " + field
                        + " the map reads.");
            }
            try {
                fields.set(field, change.apply(was.get()));
                return Optional.empty();
            } catch (Expr.Refused refused) {
                return Optional.of(refused.getMessage());
            } catch (IllegalArgumentException wrong) {
                return Optional.of(wrong.getMessage());
            }
        };
    }

    /**
     * The edit writing each of {@code parts} as {@code constant}'s field of its name, that field alone: one it has of
     * that kind edited only in the calls saying what differs, else declared anew by its factory and calls; null takes
     * the field off. Refused when a field it has is written in a way the map does not read.
     */
    static Function<ScreenFields, Optional<String>> partsOf(StudioServices services, String constant,
                                                           Map<String, ? extends ScreenPart> parts) {
        return fields -> {
            try {
                for (Map.Entry<String, ? extends ScreenPart> e : parts.entrySet()) {
                    String field = e.getKey();
                    ScreenPart now = e.getValue();
                    if (now == null) {
                        fields.remove(field);
                        continue;
                    }
                    Optional<? extends Expr<? extends ScreenPart>> written = fields.field(field, now.getClass());
                    if (written.isEmpty() && fields.unread(field)) {
                        return Optional.of("Screens." + constant + "." + field + " is written in a way the map does "
                                + "not read: change it in the Java.");
                    }
                    if (written.isEmpty()) {
                        fields.set(field, PartWrites.fresh(services, now));
                        continue;
                    }
                    Optional<? extends ScreenPart> before = SdkExprs.value(written.get());
                    if (before.isEmpty()) {
                        return Optional.of("Screens." + constant + "." + field + " is written in a way the map does "
                                + "not read: change it in the Java.");
                    }
                    if (!before.get().equals(now)) {
                        fields.set(field, PartWrites.edited(services, written.get(), before.get(), now));
                    }
                }
                return Optional.empty();
            } catch (Expr.Refused refused) {
                return Optional.of(refused.getMessage());
            } catch (IllegalArgumentException wrong) {
                return Optional.of(wrong.getMessage());
            }
        };
    }

    /** {@code constant}'s fields {@code parts} written alone, as {@link #partsOf} does. Empty when written, else why not. */
    static Optional<String> writeParts(StudioServices services, String constant, Map<String, ? extends ScreenPart> parts) {
        return ScreenBook.edit(services, constant, partsOf(services, constant, parts));
    }

    /**
     * The screen's own fields {@code now} holds otherwise than {@code was}, each its new part, null for one it lost:
     * for an edit whose rule moves parts between fields it cannot name first (a place moved from one area to another).
     * Its setup and its groups' parts are never among them.
     */
    static Map<String, ScreenPart> partsChanged(MapScreen was, MapScreen now) {
        Map<String, ScreenPart> had = was.own().parts();
        Map<String, ScreenPart> changed = new LinkedHashMap<>();
        now.own().parts().forEach((field, part) -> {
            if (!part.equals(had.get(field))) changed.put(field, part);
        });
        had.keySet().stream().filter(field -> !now.own().parts().containsKey(field))
                .forEach(field -> changed.put(field, null));
        return changed;
    }

    /**
     * {@code constant}'s own fields as {@code change} makes them, each it changes written alone ({@link #partsOf}), a
     * look naming a field it takes off unnamed: for an edit whose rule spans fields (a strip taking buttons' places, a
     * place moved between areas). Refused when it changes a group's part or the setup otherwise, which their own
     * edits write.
     */
    static Optional<String> editParts(StudioServices services, String constant, UnaryOperator<MapScreen> change) {
        return ScreenBook.edit(services, constant, fields -> {
            MapScreen was = ScreenBook.read(services).screens().get(constant);
            if (was == null) return Optional.of("Screens." + constant + " is gone, so it is left as it is.");
            MapScreen now = change.apply(was);
            if (!was.groupParts().equals(now.groupParts())) {
                return Optional.of("a group's part is kept in Groups.java: edit the group, not " + constant + ".");
            }
            Map<String, ScreenPart> changed = partsChanged(was, now);
            Optional<String> refused = partsOf(services, constant, changed).apply(fields);
            Setup from = was.own().setup();
            Setup to = now.own().setup();
            if (refused.isPresent() || from.equals(to)) return refused;
            List<String> gone = changed.entrySet().stream().filter(e -> e.getValue() == null).map(Map.Entry::getKey)
                    .toList();
            // Only its way back, whether it is a popup, and its looks' names of a field gone are this edit's to write.
            Setup said = (to.isPopup() ? from.popup() : from.notPopup()).back(to.back());
            if (!(gone.isEmpty() ? said : said.variants(to.variants())).equals(to)) {
                return Optional.of("this edit changes Screens." + constant + "'s setup, which it cannot write alone: "
                        + "change it in the Java.");
            }
            return setupOf(constant, x -> {
                Expr<Setup> made = x;
                for (String field : gone) made = SetupExprs.unnamed(made, constant, field);
                if (from.isPopup() != to.isPopup()) made = SetupExprs.popup(made, to.isPopup());
                if (!Objects.equals(from.back(), to.back())) {
                    made = SetupExprs.value(made, SetupExprs.BACK, s -> s.back(to.back()),
                            to.back() == null ? null : SdkExprs.reference(services, to.back()));
                }
                return made;
            }).apply(fields);
        });
    }

    /** {@code constant}'s field {@code field} written as {@code now} alone, as {@link #partsOf} does. */
    static Optional<String> writePart(StudioServices services, String constant, String field, ScreenPart now) {
        return writeParts(services, constant, Map.of(field, now));
    }

    /**
     * {@code constant}'s field {@code field} as {@code change} edits it as the bot wrote it, the text {@code typing}
     * types kept in the bot's {@code Texts} in the same step: what the assistant's set_input writes.
     */
    static String editTyped(StudioServices services, String constant, String field,
                            UnaryOperator<Expr<Input>> change, Typing typing) {
        Words text = typing == null ? null : typing.text();
        Optional<String> failed = ScreenBook.step(services, "Type in " + field,
                () -> (text == null ? Optional.<String>empty() : keptText(services, text))
                        .or(() -> ScreenBook.edit(services, constant, inputOf(constant, field, Input.class, change))));
        return said(failed, typing == null ? "Noted: " + field + "." : typedSaid(field, typing));
    }

    /** {@code constant}'s ways in as {@code change} makes them, written by {@link SetupExprs#ways}. */
    private static Optional<String> editWays(StudioServices services, String constant,
                                             UnaryOperator<MapScreen> change) {
        return editSetup(services, constant,
                x -> SetupExprs.ways(services, x, s -> change.apply(MapScreen.of(s)).setup()));
    }

    private static String said(Optional<String> failed, String done) {
        return failed.map(why -> NOT_WRITTEN + why).orElse(done);
    }
}
