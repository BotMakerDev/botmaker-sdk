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
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.internal.screens.InputStatus;
import com.botmaker.sdk.internal.screens.MapWays;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Presence;
import com.botmaker.sdk.internal.screens.ScreenGraph.Shape;
import com.botmaker.sdk.plugin.pictures.MapShape.GroupShape;
import com.botmaker.sdk.plugin.pictures.MapShape.InputAt;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.MapShape.WayIn;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/**
 * The map's rules as Studio's cards say them, over the map as the bot wrote it ({@link MapShape}): where each screen
 * was made known from, what each input opens, what is tried, left and done, how present a screen is and how a walk
 * leaves it. {@link ScreenGraph} says the same of evaluated screens for a run; nothing here evaluates an input or asks
 * a condition. A way back built in place, which no {@link InputAt} names, is none here.
 */
public final class MapRules {

    /**
     * A way between two screens: a way in, a way back to the screen a screen closes to, or a tab's copy of its
     * screen's way out.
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
    private Map<String, Presence> presences;

    private MapRules(MapShape map, boolean close) {
        this.map = map;
        this.close = close;
    }

    /**
     * The rules of {@code map}; {@code close} says whether the game has a usual close button, which a screen with no
     * way back of its own leaves by.
     */
    public static MapRules of(MapShape map, boolean close) {
        return new MapRules(map, close);
    }

    public MapShape map() {
        return map;
    }

    private Optional<ScreenShape> screen(String constant) {
        return constant == null ? Optional.empty() : map.screen(constant);
    }

    private boolean popup(String constant) {
        return screen(constant).filter(ScreenShape::popup).isPresent();
    }

    /** {@code constant}'s own inputs, in order: its fields that are inputs, its groups' parts aside. */
    public List<String> fields(String constant) {
        return screen(constant).map(s -> s.own().entrySet().stream().filter(e -> e.getValue().is(Input.class))
                .map(Map.Entry::getKey).toList()).orElse(List.of());
    }

    /** Whether {@code constant} shows the part {@code key}: a field of its own, or of one of its groups. */
    public boolean shows(String constant, PartKey key) {
        return key != null && screen(constant).filter(s -> s.parts().containsKey(key)).isPresent();
    }

    /** The part {@code key} of {@code constant} as written; empty for one it does not show. */
    public Optional<Expr<?>> part(String constant, PartKey key) {
        return screen(constant).map(s -> s.parts().get(key));
    }

    /**
     * What the part {@code key} of {@code constant} says of itself, with what its strip, its area or its tree says of
     * its members put on it ({@link InputShape#within}); a group's as the group writes it. Empty for no such input.
     */
    public Optional<InputShape> input(String constant, PartKey key) {
        Optional<Expr<?>> part = part(constant, key).filter(p -> p.is(Input.class));
        if (part.isEmpty()) return Optional.empty();
        InputShape own = InputShape.of(part.get());
        if (!(key instanceof PartKey.Own) || !part.get().is(Button.class) || own.picture().isEmpty()) {
            return Optional.of(own);
        }
        String picture = own.picture().get();
        Map<String, Expr<?>> fields = screen(constant).orElseThrow().own();
        Optional<Expr<?>> holder = holder(fields, picture, Strip.class, Scrolling.class)
                .or(() -> holder(fields, picture, Tree.class));
        return Optional.of(holder.map(h -> own.within(InputShape.of(h))).orElse(own));
    }

    /** {@link #input(String, PartKey)} of {@code constant}'s own field {@code field}. */
    public Optional<InputShape> input(String constant, String field) {
        return input(constant, PartKey.own(field));
    }

    /** The first of {@code fields} of one of {@code kinds} that holds {@code picture} among its members. */
    private static Optional<Expr<?>> holder(Map<String, Expr<?>> fields, String picture, Class<?>... kinds) {
        return fields.values().stream().filter(f -> Stream.of(kinds).anyMatch(f::is))
                .filter(f -> members(f).contains(picture)).findFirst();
    }

    /** The ids of the pictures a strip, an area or a tree holds: every one it names but an area's anchor. */
    private static List<String> members(Expr<?> holder) {
        Optional<String> anchor = holder.is(Scrolling.class) ? InputShape.of(holder).picture() : Optional.empty();
        return MapShape.pictures(holder).stream().flatMap(p -> MapShape.id(p).stream())
                .filter(id -> anchor.filter(id::equals).isEmpty()).toList();
    }

    /** The part of {@code constant} {@code at} names: its own field, or a part of one of its groups; else empty. */
    public Optional<PartKey> keyOn(String constant, InputAt at) {
        if (at == null || screen(constant).isEmpty()) return Optional.empty();
        if (at.screen().isPresent()) return at.screen().filter(constant::equals).map(s -> at.part());
        return Optional.of(at.part()).filter(key -> shows(constant, key));
    }

    /** Whether {@code constant}'s selected tab is its part {@code key}. */
    public boolean selects(String constant, PartKey key) {
        return key != null && screen(constant).flatMap(ScreenShape::selected).flatMap(tab -> keyOn(constant, tab))
                .filter(key::equals).isPresent();
    }

    /** The group part {@code at} is; empty for a screen's own field. */
    private static Optional<PartKey> groupKey(InputAt at) {
        return at != null && at.screen().isEmpty() ? Optional.of(at.part()) : Optional.empty();
    }

    /**
     * The screen {@code way} is on: the one its input is a field of, or the one it follows on its own; for a group's
     * input, the first screen showing the group that does not select it.
     */
    public Optional<String> onScreen(WayIn way) {
        if (way == null) return Optional.empty();
        if (way.onItsOwn()) return way.after().filter(map.screens()::containsKey);
        Optional<PartKey> group = way.via().flatMap(MapRules::groupKey);
        if (group.isPresent()) {
            return map.screens().keySet().stream().filter(c -> shows(c, group.get()) && !selects(c, group.get()))
                    .findFirst();
        }
        return way.via().flatMap(InputAt::screen);
    }

    /**
     * The screen {@code constant} was made known from: the screen its {@code from} is an input of, or the one it
     * follows on its own. A {@code from} through a way back is none: its next way in is.
     */
    public Optional<String> parent(String constant) {
        Optional<WayIn> from = screen(constant).flatMap(s -> s.from().isEmpty() || !throughBack(s.from().get())
                ? s.from() : waysIn(constant).stream().findFirst());
        Optional<String> on = from.flatMap(this::onScreen);
        if (on.filter(constant::equals).isEmpty()) return on;
        // A screen opened by its own group's input (Home by the bar's home): the next screen with the group.
        Optional<PartKey> key = from.flatMap(WayIn::via).flatMap(MapRules::groupKey);
        if (key.isEmpty() || !shows(constant, key.get())) return on;
        return map.screens().keySet().stream()
                .filter(c -> !c.equals(constant) && shows(c, key.get()) && !selects(c, key.get())).findFirst();
    }

    /** The screen {@code constant} is a panel of; empty for a screen of its own. */
    public Optional<String> panelOf(String constant) {
        return screen(constant).flatMap(ScreenShape::panelOf).filter(map.screens()::containsKey)
                .filter(c -> !c.equals(constant));
    }

    /** The screen {@code constant} is a tab of: the one its way in is on; empty for none. */
    public Optional<String> tabParent(String constant) {
        return screen(constant).filter(ScreenShape::tab).flatMap(ScreenShape::from).flatMap(this::onScreen)
                .filter(c -> !c.equals(constant));
    }

    /** Whether {@code constant} follows the screen it was made known from on its own: Home after the loading screen. */
    public boolean followsOnItsOwn(String constant) {
        return screen(constant).flatMap(ScreenShape::from).filter(WayIn::onItsOwn).isPresent();
    }

    /** The screen the game opens on, its loading screen: the first declared so, popups aside. */
    public Optional<String> start() {
        return map.screens().values().stream().filter(s -> s.start() && !s.popup()).map(ScreenShape::constant)
                .findFirst();
    }

    /** The map's root: its {@link #start} screen, else the first screen made known from none that is no popup. */
    public Optional<String> root() {
        return start().or(() -> map.screens().values().stream().filter(s -> s.from().isEmpty() && !s.popup())
                .map(ScreenShape::constant).findFirst());
    }

    /** The screen the part {@code key} of {@code constant} opens, by any screen's way in. */
    public Optional<String> opens(String constant, PartKey key) {
        return leads(constant, key).stream().map(Lead::to).findFirst();
    }

    /**
     * Every screen the part {@code key} of {@code constant} opens, each with its way, in declared order: one for most
     * inputs, one per copy or per look for a button that leads where its copy or its look says.
     */
    public List<Lead> leads(String constant, PartKey key) {
        List<Lead> leads = new ArrayList<>();
        boolean group = key instanceof PartKey.OfGroup;
        for (String c : map.screens().keySet()) {
            // A group's input opens nothing from the screen it opens, nor from one whose selected tab it is.
            if (group && (c.equals(constant) || selects(constant, key))) continue;
            for (WayIn way : waysIn(c)) {
                if (way.via().flatMap(at -> keyOn(constant, at)).filter(key::equals).isPresent()) {
                    leads.add(new Lead(way, c));
                }
            }
        }
        return leads;
    }

    /** Whether the part {@code key} of {@code constant} was tried: settled, its way back, or it opened a screen. */
    public boolean tried(String constant, PartKey key) {
        return input(constant, key).filter(InputShape::settled).isPresent() || isBack(constant, key)
                || opens(constant, key).isPresent();
    }

    /**
     * The way back a walk takes from {@code constant}: its own {@code back}, else the first of its groups' backs that
     * it shows; empty for none.
     */
    public Optional<InputAt> wayBack(String constant) {
        Optional<ScreenShape> screen = screen(constant);
        if (screen.isEmpty()) return Optional.empty();
        if (screen.get().back().isPresent()) return screen.get().back();
        return screen.get().groups().stream().map(map.groups()::get).filter(g -> g != null && g.back().isPresent())
                .map(g -> InputAt.ofGroup(g.constant(), g.back().get()))
                .filter(at -> shows(constant, at.part())).findFirst();
    }

    /** Whether the part {@code key} of {@code constant}, its own field or a group's, is its way back. */
    public boolean isBack(String constant, PartKey key) {
        return wayBack(constant).flatMap(back -> keyOn(constant, back)).filter(key::equals).isPresent();
    }

    /**
     * Whether {@code way} goes through a way back, its screen's own or its group's. A popup's or a tab's is not: its
     * close may open another page.
     */
    public boolean throughBack(WayIn way) {
        if (way.onItsOwn() || way.via().isEmpty()) return false;
        InputAt via = way.via().get();
        Optional<PartKey> group = groupKey(via);
        if (group.isPresent()) {
            return group.get().group().map(map.groups()::get).flatMap(GroupShape::back)
                    .filter(group.get().field()::equals).isPresent();
        }
        String on = via.screen().orElseThrow();
        return isBack(on, via.part()) && !popup(on) && tabParent(on).isEmpty();
    }

    /** {@code constant}'s ways in, those through a way back left out. */
    private List<WayIn> waysIn(String constant) {
        return screen(constant).map(s -> s.ways().stream().filter(way -> !throughBack(way)).toList())
                .orElse(List.of());
    }

    /**
     * Where the field {@code field} of {@code constant} stands for exploring, as {@link ScreenGraph#status} says it of
     * the evaluated screen.
     */
    public InputStatus status(String constant, String field) {
        PartKey key = PartKey.own(field);
        Optional<InputShape> input = input(constant, key);
        if (isBack(constant, key) || opens(constant, key).isPresent() || input.filter(InputShape::leaving).isPresent()) {
            return InputStatus.LINKED;
        }
        if (input.isEmpty()) return InputStatus.UNTRIED;
        InputShape it = input.get();
        if (it.never().isPresent() || it.spends() || it.locked()) return InputStatus.NOT_PRESSED;
        if (it.failed().isPresent()) return InputStatus.FAILED;
        return it.tried() ? InputStatus.STAYS : InputStatus.UNTRIED;
    }

    /** Whether the field {@code field} of {@code constant} only tells, as {@link ScreenGraph#isInfo} says. */
    public boolean isInfo(String constant, String field) {
        Optional<InputShape> input = input(constant, PartKey.own(field));
        Optional<String> picture = part(constant, PartKey.own(field)).filter(p -> p.is(Button.class))
                .flatMap(p -> input.flatMap(InputShape::picture));
        return input.filter(InputShape::info).isPresent() || ScreenGraph.isInfo(field, picture);
    }

    private boolean comesAndGoes(String constant, String field) {
        return input(constant, field).filter(InputShape::occasional).isPresent();
    }

    /** {@code constant}'s fields still to try, those that come and go aside, its information last. */
    public List<String> untried(String constant) {
        return fields(constant).stream()
                .filter(f -> !comesAndGoes(constant, f) && !tried(constant, PartKey.own(f)))
                .sorted(Comparator.comparing(f -> isInfo(constant, f))).toList();
    }

    /** {@code constant}'s fields that come and go and were never seen to try. */
    public List<String> unseen(String constant) {
        return fields(constant).stream().filter(f -> comesAndGoes(constant, f) && !tried(constant, PartKey.own(f)))
                .toList();
    }

    /** {@code constant}'s fields still to press, untried or failed, its information last; those that come and go aside. */
    public List<String> left(String constant) {
        return fields(constant).stream().filter(f -> !comesAndGoes(constant, f) && status(constant, f).counts())
                .sorted(Comparator.comparing(f -> isInfo(constant, f))).toList();
    }

    /**
     * Whether {@code constant} is done: every input it shows is in the map (said, or a popup or a start screen), and
     * none is {@link #left}. A screen nothing is cut on is never done, nor one the map does not hold.
     */
    public boolean done(String constant) {
        Optional<ScreenShape> screen = screen(constant);
        if (screen.isEmpty() || noneCut(constant)) return false;
        ScreenShape s = screen.get();
        return (s.allCut() || s.popup() || s.start()) && left(constant).isEmpty();
    }

    /**
     * Whether {@code constant} has nothing cut on it: no input and no way back; never a popup, a start screen, a screen
     * showing a group's parts, nor a band said all cut that the next screen follows on its own.
     */
    public boolean noneCut(String constant) {
        if (!fields(constant).isEmpty()) return false;
        Optional<ScreenShape> screen = screen(constant);
        if (screen.isEmpty()) return true;
        ScreenShape s = screen.get();
        return wayBack(constant).isEmpty() && !s.popup() && !s.start() && s.groups().isEmpty()
                && !(s.allCut() && followed(constant));
    }

    /** Whether another screen follows {@code constant} on its own. */
    private boolean followed(String constant) {
        return map.screens().values().stream().anyMatch(s -> !s.constant().equals(constant) && s.ways().stream()
                .anyMatch(way -> way.onItsOwn() && way.after().filter(constant::equals).isPresent()));
    }

    /**
     * A finished screen's shape: a menu when every input tried opened a screen, never-done ones, strips, the bot's own
     * code no screen is opened by and its way back aside; an activity when one stayed.
     */
    public Optional<Shape> shape(String constant) {
        boolean opened = false;
        for (String field : fields(constant)) {
            PartKey key = PartKey.own(field);
            Expr<?> part = part(constant, key).orElseThrow();
            InputShape input = input(constant, key).orElseThrow();
            boolean opens = opens(constant, key).isPresent();
            if (input.never().isPresent() || input.locked() || part.is(Strip.class) || part.is(Tree.class)
                    || part.is(Scrolling.class) || part.is(Custom.class) && !opens || isBack(constant, key)
                    || input.leaving() || !tried(constant, key)) {
                continue;
            }
            if (!opens) return Optional.of(Shape.ACTIVITY);
            opened = true;
        }
        return opened ? Optional.of(Shape.MENU) : Optional.empty();
    }

    /**
     * Whether {@code constant} can be reached now: the best of its ways in, each as bad as its input. The first screen
     * and a popup are always there.
     */
    public Presence presence(String constant) {
        Map<String, Presence> known = presences;
        if (known == null) {
            Set<String> sources = new LinkedHashSet<>();
            map.screens().values().forEach(s -> {
                if (s.popup() || s.ways().isEmpty()) sources.add(s.constant());
            });
            List<MapWays.Way> ways = ways().stream().map(e -> new MapWays.Way(e.from(), e.to(), e.onItsOwn(),
                    e.input().flatMap(key -> input(e.from(), key)).map(MapRules::presenceOf)
                            .orElse(Presence.ALWAYS))).toList();
            presences = known = Map.copyOf(MapWays.presences(map.screens().keySet(), ways, sources));
        }
        return known.getOrDefault(constant, Presence.LOCKED);
    }

    private static Presence presenceOf(InputShape input) {
        return input.locked() ? Presence.LOCKED : input.occasional() ? Presence.SOMETIMES : Presence.ALWAYS;
    }

    /** Every screen's ways in as edges, in declared order. */
    public List<Edge> ways() {
        List<Edge> ways = new ArrayList<>();
        map.screens().keySet().forEach(c -> ways.addAll(waysInto(c)));
        return ways;
    }

    /** {@code constant}'s ways in as edges: one on its own an edge with no input. */
    private List<Edge> waysInto(String constant) {
        List<Edge> ways = new ArrayList<>();
        for (WayIn way : waysIn(constant)) {
            if (way.onItsOwn()) {
                onScreen(way).ifPresent(after -> ways.add(new Edge(after, constant, Optional.empty(),
                        Optional.empty(), false, Optional.of(way))));
                continue;
            }
            InputAt via = way.via().orElse(null);
            if (via == null) continue;
            Optional<PartKey> group = groupKey(via);
            if (group.isPresent()) {
                // A group's input leaves from every screen with the group, but the one it opens and one whose selected
                // tab it is: the game is there already.
                PartKey key = group.get();
                Optional<Expr<?>> input = map.part(via);
                map.screens().values().forEach(from -> {
                    String c = from.constant();
                    if (c.equals(constant) || !from.groups().contains(key.group().orElseThrow()) || selects(c, key)) {
                        return;
                    }
                    ways.add(new Edge(c, constant, Optional.of(key), input, false, Optional.of(way)));
                });
                continue;
            }
            Optional<Expr<?>> input = map.part(via);
            if (input.isPresent()) {
                ways.add(new Edge(via.screen().orElseThrow(), constant, Optional.of(via.part()), input, false,
                        Optional.of(way)));
            }
        }
        return ways;
    }

    /**
     * Every edge: each way in, then each way back to the screen a screen was made known from, then each tab's copy of
     * its screen's ways out, as {@link ScreenGraph#edges} gives them.
     */
    public List<Edge> edges() {
        List<Edge> edges = ways();
        Map<String, Set<String>> escapes = escapes(edges);
        map.screens().values().forEach(s -> {
            // A tab is left as the screen it is in is: its way back is that screen's.
            if (s.popup() || s.tab()) return;
            String c = s.constant();
            backTo(c).filter(p -> !backLeadsElsewhere(c, escapes.getOrDefault(c, Set.of()), p))
                    .ifPresent(p -> edges.add(back(c, p)));
        });
        // A tab shows the screen it is in, so that screen's ways out leave from each of its tabs too.
        List<Edge> own = List.copyOf(edges);
        for (String c : map.screens().keySet()) {
            Set<String> seen = new HashSet<>();
            for (Optional<String> up = tabParent(c); up.isPresent() && seen.add(up.get()); up = tabParent(up.get())) {
                String in = up.get();
                for (Edge e : own) {
                    if (!e.from().equals(in) || e.onItsOwn() || e.to().equals(c)) continue;
                    Edge copy = new Edge(c, e.to(), e.input(), e.via(), e.back(), e.way());
                    if (!edges.contains(copy) && e.input().filter(key -> selects(c, key)).isEmpty()) edges.add(copy);
                }
            }
        }
        return edges;
    }

    /** The page each screen's Escape always opens, by its ways: on Android, Escape is the platform's own Back. */
    private Map<String, Set<String>> escapes(List<Edge> ways) {
        Map<String, Set<String>> escapes = new HashMap<>();
        for (Edge way : ways) {
            boolean escape = way.via().filter(v -> v.is(Hotkey.class)).flatMap(v -> v.as(Hotkey.class).arg(HOTKEY_OF))
                    .flatMap(SdkExprs::value).filter(Key.ESCAPE::equals).isPresent();
            if (!escape) continue;
            Expr<?> written = way.way().orElseThrow().written();
            if (written.has(SetupExprs.WAY_WHEN) || written.has(SetupExprs.WAY_LOOKS)
                    || written.has(SetupExprs.WAY_PICK)) {
                continue;
            }
            if (screen(way.to()).map(ScreenShape::popup).orElse(true)) continue;
            escapes.computeIfAbsent(way.from(), from -> new LinkedHashSet<>()).add(way.to());
        }
        return escapes;
    }

    /** Whether {@code constant}'s default way back is known to lead elsewhere than {@code to}: its Escape opens another. */
    private boolean backLeadsElsewhere(String constant, Set<String> escapeLeadsTo, String to) {
        return wayBack(constant).isEmpty() && !close && !escapeLeadsTo.isEmpty() && !escapeLeadsTo.contains(to);
    }

    /** The screen {@code constant}'s {@code backTo} names; empty when its way back lands on its opener, a popup's or a tab's. */
    public Optional<String> backLandsOn(String constant) {
        return screen(constant).filter(s -> !s.popup() && tabParent(constant).isEmpty())
                .flatMap(ScreenShape::backTo).filter(map.screens()::containsKey).filter(c -> !c.equals(constant));
    }

    /** Where {@code constant}'s way back leads: the screen its {@code backTo} names, else its parent, past each screen it followed on its own. */
    private Optional<String> backTo(String constant) {
        Optional<String> said = backLandsOn(constant);
        if (said.isPresent()) return said;
        Optional<String> up = parent(constant);
        Set<String> seen = new HashSet<>();
        for (String at = constant; followsOnItsOwn(at) && up.isPresent() && seen.add(at); up = parent(at)) {
            at = up.get();
        }
        return up;
    }

    /** The way back from {@code constant} to {@code to}: its back, by its part when it is one it shows. */
    private Edge back(String constant, String to) {
        Optional<InputAt> back = wayBack(constant);
        Optional<PartKey> key = back.flatMap(at -> keyOn(constant, at));
        if (key.isPresent()) return new Edge(constant, to, key, part(constant, key.get()), true, Optional.empty());
        return new Edge(constant, to, Optional.empty(), back.flatMap(map::part), true, Optional.empty());
    }

    /** The input {@code constant}'s way out presses, as written: a popup's close; empty for the default one. */
    public Optional<Expr<?>> wayOut(String constant) {
        return screen(constant).flatMap(s -> back(constant, constant).via());
    }
}
