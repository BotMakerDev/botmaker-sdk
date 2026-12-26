// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.internal.screens.InputStatus;
import com.botmaker.sdk.internal.screens.MapForm;
import com.botmaker.sdk.internal.screens.MapForm.GroupForm;
import com.botmaker.sdk.internal.screens.MapForm.Kind;
import com.botmaker.sdk.internal.screens.MapForm.PartForm;
import com.botmaker.sdk.internal.screens.MapForm.ScreenForm;
import com.botmaker.sdk.internal.screens.MapForm.WayForm;
import com.botmaker.sdk.internal.screens.MapLaws;
import com.botmaker.sdk.internal.mapcheck.MarkerSets;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.PartTraits;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Presence;
import com.botmaker.sdk.internal.screens.ScreenGraph.Shape;
import com.botmaker.sdk.plugin.pictures.MapShape.GroupShape;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.MapShape.WayIn;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/**
 * The map's rules as Studio's cards say them, over the map as the bot wrote it ({@link MapShape}): {@link MapLaws}
 * over the form this reads off the bot's calls, each part held as written and each way as its {@link WayIn}. Nothing
 * here evaluates an input or asks a condition. A way back built in place, which no {@link InputAt} names, is held as written.
 */
public final class MapRules {

    /**
     * A way between two screens, as {@link MapLaws.Edge} says it, its input and its way as written.
     *
     * @param input the part of {@code from} it presses, its own field or a group's; empty for one on its own, or a
     *              way back that is no part of {@code from}
     * @param via   the input it presses, as written; empty for one on its own and the default way back
     * @param back  whether it is a way back
     * @param way   the way in as the setup writes it, with its pick, looks and condition; empty for a way back
     */
    public record Edge(String from, String to, Optional<PartKey> input, Optional<Expr<?>> via, boolean back,
                       Optional<WayIn> way) {

        /** The screen's own field it presses; empty for a group's part, a way back by default, or none. */
        public Optional<String> field() {
            return input.filter(PartKey.Own.class::isInstance).map(PartKey::field);
        }

        /** Whether it is taken by waiting: {@code to} follows {@code from} by itself, nothing pressed. */
        public boolean onItsOwn() {
            return !back && input.isEmpty() && via.isEmpty();
        }

        /** The method answering whether it leads now, as written; empty for always. */
        public Optional<Expr<BooleanSupplier>> when() {
            return way.flatMap(WayIn::when);
        }
    }

    /** Where an input leads, {@code to}, by {@code way}, which writes the copy, the looks and the condition it needs. */
    public record Lead(WayIn way, String to) {}

    private static final Ref.Of1<Key, Hotkey> HOTKEY_OF = Hotkey::of;

    private final MapShape map;
    private final boolean close;
    private final MapLaws<Expr<?>, WayIn> laws;

    private MapRules(MapShape map, boolean close, MapLaws<Expr<?>, WayIn> laws) {
        this.map = map;
        this.close = close;
        this.laws = laws;
    }

    /**
     * The rules of {@code map}; {@code close} says whether the game has a usual close button, which a screen with no
     * way back of its own leaves by.
     */
    public static MapRules of(MapShape map, boolean close) {
        return new MapRules(map, close, MapLaws.of(form(map, close)));
    }

    /**
     * These rules with the screen {@code constant}, when it has only {@code alsoFrom}'s ways in, hung under the one
     * {@link #hungBy} says, as a write that roots it ({@code ScreenEdits.rooted}) would: whether a link of it is its
     * way back is asked so.
     */
    public MapRules rooted(String constant) {
        OptionalInt hung = hungBy(constant);
        return hung.isEmpty() ? this
                : new MapRules(map, close, MapLaws.of(form(map, close, constant, hung.getAsInt())));
    }

    /** The way in, by place, {@code constant} would hang under, the tree giving none ({@link MapLaws#hungBy}). */
    public OptionalInt hungBy(String constant) {
        return laws.hungBy(constant);
    }

    /**
     * Whether a way into {@code to} from {@code from} may be the tree's: not into the map's root, nor up from a screen
     * under it.
     */
    public boolean hangs(String to, String from) {
        return laws.root().filter(to::equals).isEmpty() && !laws.above(from).contains(to);
    }

    /** Whether {@code way}, one into {@code constant}, comes from a screen under it ({@link MapLaws#leadsUp}). */
    public boolean leadsUp(String constant, WayIn way) {
        return laws.leadsUp(constant, way(way));
    }

    public MapShape map() {
        return map;
    }

    /** The rules themselves, over the form read off the bot's Java. */
    public MapLaws<Expr<?>, WayIn> laws() {
        return laws;
    }

    // ---- the form, read off the bot's calls ----

    /** {@code map} as {@link MapLaws} reads it. */
    static MapForm<Expr<?>, WayIn> form(MapShape map, boolean close) {
        return form(map, close, null, 0);
    }

    /** As {@link #form(MapShape, boolean)}, {@code rooted} (null: none) hung under its way in at {@code hung}. */
    private static MapForm<Expr<?>, WayIn> form(MapShape map, boolean close, String rooted, int hung) {
        Map<String, ScreenForm<Expr<?>, WayIn>> screens = new LinkedHashMap<>();
        map.screens().values().forEach(s -> screens.put(s.constant(),
                screen(s, s.constant().equals(rooted) ? OptionalInt.of(hung) : OptionalInt.empty())));
        Map<String, GroupForm<Expr<?>>> groups = new LinkedHashMap<>();
        map.groups().values().forEach(g -> groups.put(g.constant(), group(g)));
        return new MapForm<>(screens, groups, close);
    }

    private static ScreenForm<Expr<?>, WayIn> screen(ScreenShape s, OptionalInt hung) {
        Map<PartKey, PartForm<Expr<?>>> parts = new LinkedHashMap<>();
        s.parts().forEach((key, part) -> parts.put(key, part(part)));
        List<WayForm<WayIn>> ways = new ArrayList<>(s.ways().stream().map(MapRules::way).toList());
        hung.ifPresent(at -> ways.addFirst(ways.remove(at)));
        // A way back no part names, built in place: a popup's own close.
        Optional<Expr<?>> inPlace = s.back().isPresent() ? Optional.empty()
                : s.setup().flatMap(setup -> setup.arg(SetupExprs.BACK)).map(back -> back);
        Duration loads = s.setup().flatMap(setup -> setup.arg(SetupExprs.LOADS)).flatMap(SdkExprs::value).orElse(null);
        Optional<Duration> takes = s.setup().flatMap(setup -> setup.arg(SetupExprs.TAKES)).flatMap(SdkExprs::value);
        return new ScreenForm<>(s.constant(), s.popup(), s.start(), s.tab(), s.allCut(), parts, s.groups(), ways,
                s.from().isPresent() || hung.isPresent(), s.back(), inPlace, s.backTo(), s.panelOf(), s.selected(),
                loads, takes);
    }

    private static GroupForm<Expr<?>> group(GroupShape g) {
        Map<String, PartForm<Expr<?>>> parts = new LinkedHashMap<>();
        g.parts().forEach((field, part) -> parts.put(field, part(part)));
        return new GroupForm<>(g.constant(), parts, g.back());
    }

    private static WayForm<WayIn> way(WayIn way) {
        Expr<?> written = way.written();
        return new WayForm<>(way.via(), way.after(), written.has(SetupExprs.WAY_WHEN)
                || written.has(SetupExprs.WAY_LOOKS) || written.has(SetupExprs.WAY_PICK), way);
    }

    private static PartForm<Expr<?>> part(Expr<?> part) {
        Kind kind = kind(part);
        if (!kind.input()) return new PartForm<>(part, kind, PartTraits.NONE, List.of(), false);
        PartTraits traits = InputShape.of(part).traits();
        boolean escape = kind == Kind.KEY && part.as(Hotkey.class).arg(HOTKEY_OF).flatMap(SdkExprs::value)
                .filter(Key.ESCAPE::equals).isPresent();
        return new PartForm<>(part, kind, traits, kind.holder() ? InputWords.memberIds(part) : List.of(), escape);
    }

    private static Kind kind(Expr<?> part) {
        if (part.is(Button.class)) return Kind.BUTTON;
        if (part.is(TextField.class)) return Kind.FIELD;
        if (part.is(Strip.class)) return Kind.STRIP;
        if (part.is(Tree.class)) return Kind.TREE;
        if (part.is(Scrolling.class)) return Kind.AREA;
        if (part.is(Custom.class)) return Kind.CUSTOM;
        if (part.is(Hotkey.class)) return Kind.KEY;
        return part.is(Input.class) ? Kind.INPUT : Kind.OTHER;
    }

    // ---- the rules, by MapLaws ----

    /** {@code constant}'s own inputs, in order: its fields that are inputs, its groups' parts aside. */
    public List<String> fields(String constant) {
        return laws.fields(constant);
    }

    /** Whether {@code constant} shows the part {@code key}: a field of its own, or of one of its groups. */
    public boolean shows(String constant, PartKey key) {
        return laws.shows(constant, key);
    }

    /** The part {@code key} of {@code constant} as written; empty for one it does not show. */
    public Optional<Expr<?>> part(String constant, PartKey key) {
        return laws.part(constant, key).map(PartForm::held);
    }

    /** What the input {@code key} of {@code constant} says of itself, its holder's say put on it ({@link MapLaws#input}). */
    public Optional<PartTraits> input(String constant, PartKey key) {
        return laws.input(constant, key);
    }

    /** {@link #input(String, PartKey)} of {@code constant}'s own field {@code field}. */
    public Optional<PartTraits> input(String constant, String field) {
        return laws.input(constant, field);
    }

    /** The part of {@code constant} {@code at} names: its own field, or a part of one of its groups; else empty. */
    public Optional<PartKey> keyOn(String constant, InputAt at) {
        return laws.keyOn(constant, at);
    }

    /** Whether {@code constant}'s selected tab is its part {@code key}. */
    public boolean selects(String constant, PartKey key) {
        return laws.selects(constant, key);
    }

    /** The screen {@code way} is on ({@link MapLaws#onScreen}). */
    public Optional<String> onScreen(WayIn way) {
        return way == null ? Optional.empty() : laws.onScreen(way(way));
    }

    /** Every screen {@code constant} is opened from ({@link ScreenGraph#opensFrom}), in declared order. */
    public Set<String> opensFrom(String constant) {
        return laws.opensFrom(constant);
    }

    /** Every screen {@code constant} is reached through ({@link MapLaws#dependsOn}). */
    public Set<String> dependsOn(String constant) {
        return laws.dependsOn(constant);
    }

    /** The screen {@code constant} was made known from ({@link MapLaws#parent}). */
    public Optional<String> parent(String constant) {
        return laws.parent(constant);
    }

    /** The screens above {@code constant} in the tree ({@link MapLaws#above}). */
    public Set<String> above(String constant) {
        return laws.above(constant);
    }

    /** The screen {@code constant} is a panel of; empty for a screen of its own. */
    public Optional<String> panelOf(String constant) {
        return laws.panelOf(constant);
    }

    /** The screen {@code constant} is a tab of: the one its way in is on; empty for none. */
    public Optional<String> tabParent(String constant) {
        return laws.tabParent(constant);
    }

    /** Whether {@code constant} follows the screen it was made known from on its own. */
    public boolean followsOnItsOwn(String constant) {
        return laws.followsOnItsOwn(constant);
    }

    /** The screen the game opens on, its loading screen: the first declared so, popups aside. */
    public Optional<String> start() {
        return laws.start();
    }

    /** The map's root ({@link MapLaws#root}). */
    public Optional<String> root() {
        return laws.root();
    }

    /** The screen the part {@code key} of {@code constant} opens, by any screen's way in. */
    public Optional<String> opens(String constant, PartKey key) {
        return laws.opens(constant, key);
    }

    /** Every screen the part {@code key} of {@code constant} opens, each with its way, in declared order. */
    public List<Lead> leads(String constant, PartKey key) {
        return laws.leads(constant, key).stream().map(lead -> new Lead(lead.way().held(), lead.to())).toList();
    }

    /** Whether the part {@code key} of {@code constant} was tried: settled, its way back, or it opened a screen. */
    public boolean tried(String constant, PartKey key) {
        return laws.tried(constant, key);
    }

    /** The way back a walk takes from {@code constant} ({@link MapLaws#wayBack}). */
    public Optional<InputAt> wayBack(String constant) {
        return laws.wayBack(constant);
    }

    /** Whether the part {@code key} of {@code constant}, its own field or a group's, is its way back. */
    public boolean isBack(String constant, PartKey key) {
        return laws.isBack(constant, key);
    }

    /** Whether {@code way} goes through a way back ({@link MapLaws#throughBack}). */
    public boolean throughBack(WayIn way) {
        return laws.throughBack(way(way));
    }

    /** Where the field {@code field} of {@code constant} stands for exploring. */
    public InputStatus status(String constant, String field) {
        return laws.status(constant, field);
    }

    /** Whether the field {@code field} of {@code constant} only tells. */
    public boolean isInfo(String constant, String field) {
        return laws.isInfo(constant, field);
    }

    /** {@code constant}'s fields still to try, those that come and go aside, its information last. */
    public List<String> untried(String constant) {
        return laws.untried(constant);
    }

    /** {@code constant}'s fields that come and go and were never seen to try. */
    public List<String> unseen(String constant) {
        return laws.unseen(constant);
    }

    /** {@code constant}'s fields still to press, untried or failed, its information last. */
    public List<String> left(String constant) {
        return laws.left(constant);
    }

    /** Whether {@code constant} is done ({@link MapLaws#done}). */
    public boolean done(String constant) {
        return laws.done(constant);
    }

    /** Whether {@code constant} has nothing cut on it ({@link MapLaws#noneCut}). */
    public boolean noneCut(String constant) {
        return laws.noneCut(constant);
    }

    /**
     * What Discovery still owes, one line each as {@code Campaign: untried claim}, as {@link ScreenGraph#owed} says it:
     * a marker, the inputs left to try, a screen with none cut, the ones that come and go never seen, and what each
     * screen's {@code .owes(…)} says. A marker the screen says why it has none ({@code marker — <why>}) is owed no more.
     */
    public List<String> owed() {
        List<String> owed = new ArrayList<>();
        for (ScreenShape screen : map.screens().values()) {
            String c = screen.constant();
            String name = screen.shown();
            if (owesMarker(screen)) owed.add(name + ": marker");
            List<String> untried = untried(c).stream().filter(f -> status(c, f) != InputStatus.FAILED).toList();
            if (!untried.isEmpty()) owed.add(name + ": untried " + String.join(", ", untried));
            else if (noneCut(c)) owed.add(name + ": no input cut yet");
            else if (left(c).isEmpty() && !done(c)) owed.add(name + ": not all cut (cut what is left, then allCut)");
            List<String> failed = fields(c).stream().filter(f -> status(c, f) == InputStatus.FAILED).toList();
            if (!failed.isEmpty()) owed.add(name + ": failed " + String.join(", ", failed));
            List<String> unseen = unseen(c);
            if (!unseen.isEmpty()) {
                owed.add(name + ": never seen to try " + String.join(", ", unseen) + " (comes and goes)");
            }
            for (String what : owes(screen)) if (!ScreenGraph.markerWithReason(what)) owed.add(name + ": " + what);
        }
        return owed;
    }

    /** The first screen, popups included, that nothing tells and that does not say why: the marker {@link #owed} lists first. */
    public Optional<String> owingMarker() {
        return map.screens().values().stream().filter(this::owesMarker).map(ScreenShape::constant).findFirst();
    }

    /** Whether nothing tells {@code screen}, a tab by its button picked aside, and its owes give no reason why. */
    private boolean owesMarker(ScreenShape screen) {
        return !screen.tab() && !markers(screen.constant()).any()
                && owes(screen).stream().noneMatch(ScreenGraph::markerWithReason);
    }

    private static List<String> owes(ScreenShape screen) {
        return screen.said(SetupExprs.OWES).orElse(List.of());
    }

    /** A finished screen's shape ({@link MapLaws#shape}). */
    public Optional<Shape> shape(String constant) {
        return laws.shape(constant);
    }

    /** Whether {@code constant} can be reached now ({@link MapLaws#presence}). */
    public Presence presence(String constant) {
        return laws.presence(constant);
    }

    /** Every screen's ways in as edges, in declared order. */
    public List<Edge> ways() {
        return laws.ways().stream().map(MapRules::edge).toList();
    }

    /** Every edge: each way in, then each way back, then each tab's copy of its screen's ways out. */
    public List<Edge> edges() {
        return laws.edges().stream().map(MapRules::edge).toList();
    }

    private static Edge edge(MapLaws.Edge<Expr<?>, WayIn> e) {
        return new Edge(e.from(), e.to(), e.input(), e.via(), e.back(), e.way().map(WayForm::held));
    }

    /** The screen {@code constant}'s {@code backTo} names; empty when its way back lands on its opener. */
    public Optional<String> backLandsOn(String constant) {
        return laws.backLandsOn(constant);
    }

    /** The input {@code constant}'s way out presses, as written: a popup's close; empty for the default one. */
    public Optional<Expr<?>> wayOut(String constant) {
        return laws.wayOut(constant);
    }

    // ---- the graph: home, traps, costs, what to explore next ----

    /** The game's home ({@link MapLaws#home}): the root, or the screen a start screen's loading ends on. */
    public Optional<String> home() {
        return laws.home();
    }

    /** The screens a run reaches from the {@link #home} and cannot come back from. */
    public List<String> traps() {
        return laws.traps();
    }

    /** What the quickest path from {@code from} costs to each screen it reaches, in ms; itself at 0. */
    public Map<String, Long> costsFrom(String from) {
        return laws.costsFrom(from);
    }

    /** How long the screen after {@code constant} may take to show when it follows on its own, in ms. */
    public long loadMs(String constant) {
        return laws.loadMs(constant);
    }

    /** The screens that follow {@code constant} on its own, one step on, in the order declared. */
    public List<String> results(String constant) {
        return laws.results(constant);
    }

    /** The screens made known from {@code constant}, in declared order. */
    public List<String> children(String constant) {
        return laws.children(constant);
    }

    /** How many {@code from} steps lead from the first screen to {@code constant}; empty for a popup or a loop. */
    public OptionalInt depth(String constant) {
        return laws.depth(constant);
    }

    /** The nearest screen from {@code at} with work left ({@link MapLaws#nextToExplore(Optional)}). */
    public Optional<String> nextToExplore(Optional<String> at) {
        return laws.nextToExplore(at);
    }

    /** The screen exploring works on next from {@code live}, the screen a live run stands on ({@link MapLaws#nextWork}). */
    public Optional<String> nextWork(Optional<String> live) {
        return laws.nextWork(live);
    }

    /** {@link #nextWork} in words, each screen by its shown name; empty when nothing is left. */
    public String nextWorkSaid(Optional<String> live) {
        return laws.nextWorkSaid(live, map::shown);
    }

    /** The ways {@code constant} says it is reached through a way back, which open nothing. */
    public List<InputAt> backWaysInto(String constant) {
        return laws.backWaysInto(constant);
    }

    /** Every input with no verdict a run exploring alone could judge it by, a group's once. */
    public List<InputAt> untagged() {
        return laws.untagged();
    }

    // ---- what tells a screen ----

    /** What tells {@code constant} ({@link ShapeChecks#markers}), read off its parts as written. */
    public Markers markers(String constant) {
        return ShapeChecks.markers(map, constant);
    }

    /** The pairs of screens whose sets cannot tell them apart ({@link MarkerSets}), {@code only} alone when not null. */
    public List<String> markerProblems(String only) {
        Map<String, Markers> sets = new LinkedHashMap<>();
        map.screens().keySet().forEach(c -> sets.put(c, markers(c)));
        // A screen's pictures as a run's map lists them: what tells it first.
        return MarkerSets.problems(laws, sets, map::shown, c -> Stream.concat(sets.get(c).pictures().stream()
                .map(ImageTemplate::id), map.screen(c).map(ScreenShape::pictures).orElse(List.of()).stream())
                .distinct().toList(), only);
    }
}
