// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.screens.MapForm.GroupForm;
import com.botmaker.sdk.internal.screens.MapForm.Kind;
import com.botmaker.sdk.internal.screens.MapForm.PartForm;
import com.botmaker.sdk.internal.screens.MapForm.ScreenForm;
import com.botmaker.sdk.internal.screens.MapForm.WayForm;
import com.botmaker.sdk.internal.screens.ScreenGraph.Presence;
import com.botmaker.sdk.internal.screens.ScreenGraph.Shape;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The map's rules, once, over a map however it was read ({@link MapForm}): where each screen was made known from, what
 * each input opens, what is tried, left and done, how present a screen is and how a walk leaves it (plan
 * {@code 2026-12-16-map-laws-split.md}). A run's view and the editor's view both answer by it; nothing here evaluates an
 * input or asks a condition. Immutable but for the presences it works out once.
 *
 * @param <P> how a part is held
 * @param <W> how a way in is held
 */
public final class MapLaws<P, W> {

    /**
     * A way between two screens: a way in, a way back to the screen a screen closes to, or a tab's copy of its
     * screen's way out.
     *
     * @param input the part of {@code from} it presses, its own field or a group's; empty for one on its own, or a
     *              way back that is no part of {@code from}
     * @param via   the input it presses, as held; empty for one on its own and the default way back
     * @param back  whether it is a way back
     * @param way   the way in; empty for a way back
     */
    public record Edge<P, W>(String from, String to, Optional<PartKey> input, Optional<P> via, boolean back,
                             Optional<WayForm<W>> way) {

        /** The screen's own field it presses; empty for a group's part, a way back by default, or none. */
        public Optional<String> field() {
            return input.filter(PartKey.Own.class::isInstance).map(PartKey::field);
        }

        /** Whether it is taken by waiting: {@code to} follows {@code from} by itself, nothing pressed. */
        public boolean onItsOwn() {
            return !back && input.isEmpty() && via.isEmpty();
        }
    }

    /** Where an input leads, {@code to}, by {@code way}. */
    public record Lead<W>(WayForm<W> way, String to) {}

    private final MapForm<P, W> map;
    private Map<String, Presence> presences;
    /** {@link #ways}, {@link #edges} and {@link #graph}, once built: the map never changes, so neither do they. */
    private List<Edge<P, W>> ways;
    private List<Edge<P, W>> edges;
    private MapGraph graph;

    private MapLaws(MapForm<P, W> map) {
        this.map = map;
    }

    public static <P, W> MapLaws<P, W> of(MapForm<P, W> map) {
        return new MapLaws<>(map);
    }

    public MapForm<P, W> map() {
        return map;
    }

    private Optional<ScreenForm<P, W>> screen(String constant) {
        return map.screen(constant);
    }

    private boolean overlay(String constant) {
        return screen(constant).filter(ScreenForm::overlay).isPresent();
    }

    /**
     * Whether {@code constant} is an overlay that no input opens: it has no way in, or only ways in on its own. The
     * game
     * opens it by itself, so nothing walks to it and whoever meets it closes it. An overlay an input opens is a place
     * of the map as a page is, with a parent, a depth and paths to it.
     */
    public boolean onlyByItself(String constant) {
        return overlay(constant) && waysIn(constant).stream().allMatch(WayForm::onItsOwn);
    }

    /** {@code constant}'s own inputs, in order: its fields that are inputs, its groups' parts aside. */
    public List<String> fields(String constant) {
        return screen(constant).map(s -> s.own().entrySet().stream().filter(e -> e.getValue().kind().input())
                .map(Map.Entry::getKey).toList()).orElse(List.of());
    }

    /** Whether {@code constant} shows the part {@code key}: a field of its own, or of one of its groups. */
    public boolean shows(String constant, PartKey key) {
        return key != null && screen(constant).filter(s -> s.parts().containsKey(key)).isPresent();
    }

    /** The part {@code key} of {@code constant}; empty for one it does not show. */
    public Optional<PartForm<P>> part(String constant, PartKey key) {
        return screen(constant).map(s -> s.parts().get(key));
    }

    /**
     * What the input {@code key} of {@code constant} says of itself, with what its strip, its area or its tree says of
     * its members put on it ({@link PartTraits#within}); a group's as the group writes it. Empty for no such input.
     */
    public Optional<PartTraits> input(String constant, PartKey key) {
        Optional<PartForm<P>> part = part(constant, key).filter(p -> p.kind().input());
        if (part.isEmpty()) return Optional.empty();
        PartTraits own = part.get().traits();
        return Optional.of(holder(constant, key).map(h -> own.within(h.traits())).orElse(own));
    }

    /**
     * The strip, the area or the tree of {@code constant} that holds its own button or text field {@code key} among
     * its members, the first in that order; empty for one in none, any other part, or a group's.
     */
    public Optional<PartForm<P>> holder(String constant, PartKey key) {
        Optional<String> held = part(constant, key).filter(p -> key instanceof PartKey.Own
                && (p.kind() == Kind.BUTTON || p.kind() == Kind.FIELD)).flatMap(p -> p.traits().picture());
        if (held.isEmpty()) return Optional.empty();
        Map<String, PartForm<P>> fields = screen(constant).orElseThrow().own();
        return holder(fields, held.get(), k -> k == Kind.STRIP || k == Kind.AREA)
                .or(() -> holder(fields, held.get(), k -> k == Kind.TREE));
    }

    /** {@link #input(String, PartKey)} of {@code constant}'s own field {@code field}. */
    public Optional<PartTraits> input(String constant, String field) {
        return input(constant, PartKey.own(field));
    }

    /** The first of {@code fields} of a kind {@code kinds} takes that holds {@code picture} among its members. */
    private static <P> Optional<PartForm<P>> holder(Map<String, PartForm<P>> fields, String picture,
                                                    Predicate<Kind> kinds) {
        return fields.values().stream().filter(f -> kinds.test(f.kind()) && f.members().contains(picture))
                .findFirst();
    }

    /** The part of {@code constant} {@code at} names: its own field, or a part of one of its groups; else empty. */
    public Optional<PartKey> keyOn(String constant, InputAt at) {
        if (at == null || screen(constant).isEmpty()) return Optional.empty();
        if (at.screen().isPresent()) return at.screen().filter(constant::equals).map(s -> at.part());
        return Optional.of(at.part()).filter(key -> shows(constant, key));
    }

    /** Whether {@code constant}'s selected tab is its part {@code key}. */
    public boolean selects(String constant, PartKey key) {
        return key != null && screen(constant).flatMap(ScreenForm::selected).flatMap(tab -> keyOn(constant, tab))
                .filter(key::equals).isPresent();
    }

    /**
     * The screen {@code way} is on: the one its input is a field of, or the one it follows on its own; for a group's
     * input, the first screen showing the group that does not select it.
     */
    public Optional<String> onScreen(WayForm<W> way) {
        if (way == null) return Optional.empty();
        if (way.onItsOwn()) return way.after().filter(map.screens()::containsKey);
        Optional<PartKey> group = way.via().flatMap(InputAt::groupPart);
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
        Optional<WayForm<W>> from = screen(constant).flatMap(s -> s.from().isEmpty() || !throughBack(s.from().get())
                ? s.from() : waysIn(constant).stream().findFirst());
        Optional<String> on = from.flatMap(this::onScreen);
        if (on.filter(constant::equals).isEmpty()) return on;
        // A screen opened by its own group's input (Home by the bar's home): the next screen with the group.
        Optional<PartKey> key = from.flatMap(WayForm::via).flatMap(InputAt::groupPart);
        if (key.isEmpty() || !shows(constant, key.get())) return on;
        return map.screens().keySet().stream()
                .filter(c -> !c.equals(constant) && shows(c, key.get()) && !selects(c, key.get())).findFirst();
    }

    /** The screens above {@code constant} in the tree: its parent, the parent's, and so on to the first screen. */
    public Set<String> above(String constant) {
        Set<String> up = new LinkedHashSet<>();
        for (Optional<String> at = parent(constant); at.isPresent() && up.add(at.get())
                && up.size() < ScreenGraph.DEEPEST; ) {
            at = parent(at.get());
        }
        return up;
    }

    /** The screen {@code constant} is a tab of: the one its way in is on; empty for none. */
    public Optional<String> tabParent(String constant) {
        return screen(constant).filter(ScreenForm::tab).flatMap(ScreenForm::from).flatMap(this::onScreen)
                .filter(c -> !c.equals(constant));
    }

    /** Whether {@code constant} follows the screen it was made known from on its own: Home after the loading screen. */
    public boolean followsOnItsOwn(String constant) {
        return screen(constant).flatMap(ScreenForm::from).filter(WayForm::onItsOwn).isPresent();
    }

    /** The screen the game opens on, its loading screen: the first declared so, overlays aside. */
    public Optional<String> start() {
        return map.screens().values().stream().filter(s -> s.start() && !s.overlay()).map(ScreenForm::constant)
                .findFirst();
    }

    /** The map's root: its {@link #start} screen, else the first screen made known from none that is no overlay. */
    public Optional<String> root() {
        return start().or(() -> map.screens().values().stream().filter(s -> s.from().isEmpty() && !s.overlay())
                .map(ScreenForm::constant).findFirst());
    }

    /** The screen the part {@code key} of {@code constant} opens, by any screen's way in. */
    public Optional<String> opens(String constant, PartKey key) {
        return leads(constant, key).stream().map(Lead::to).findFirst();
    }

    /**
     * Every screen the part {@code key} of {@code constant} opens, each with its way, in declared order: one for most
     * inputs, one per copy or per look for a button that leads where its copy or its look says.
     */
    public List<Lead<W>> leads(String constant, PartKey key) {
        List<Lead<W>> leads = new ArrayList<>();
        boolean group = key instanceof PartKey.OfGroup;
        for (String c : map.screens().keySet()) {
            // A group's input opens nothing from the screen it opens, nor from one whose selected tab it is.
            if (group && (c.equals(constant) || selects(constant, key))) continue;
            for (WayForm<W> way : waysIn(c)) {
                if (way.via().flatMap(at -> keyOn(constant, at)).filter(key::equals).isPresent()) {
                    leads.add(new Lead<>(way, c));
                }
            }
        }
        return leads;
    }

    /** Whether the part {@code key} of {@code constant} was tried: settled, its way back, or it opened a screen. */
    public boolean tried(String constant, PartKey key) {
        return input(constant, key).filter(PartTraits::settled).isPresent() || isBack(constant, key)
                || opens(constant, key).isPresent();
    }

    /**
     * The way back a walk takes from {@code constant}: its own {@code back}, else the first of its groups' backs that
     * it shows; empty for none, and for one built in place ({@link ScreenForm#inPlace}).
     */
    public Optional<InputAt> wayBack(String constant) {
        Optional<ScreenForm<P, W>> screen = screen(constant);
        if (screen.isEmpty() || screen.get().inPlace().isPresent()) return Optional.empty();
        if (screen.get().back().isPresent()) return screen.get().back();
        return screen.get().groups().stream().map(map.groups()::get).filter(g -> g != null && g.back().isPresent())
                .map(g -> InputAt.ofGroup(g.constant(), g.back().get()))
                .filter(at -> shows(constant, at.part())).findFirst();
    }

    /** Whether {@code constant} has a way back: one named, or one built in place. */
    public boolean hasBack(String constant) {
        return wayBack(constant).isPresent() || screen(constant).flatMap(ScreenForm::inPlace).isPresent();
    }

    /** Whether the part {@code key} of {@code constant}, its own field or a group's, is its way back. */
    public boolean isBack(String constant, PartKey key) {
        return wayBack(constant).flatMap(back -> keyOn(constant, back)).filter(key::equals).isPresent();
    }

    /**
     * Whether {@code way} goes through a way back, its screen's own or its group's. An overlay's or a tab's is not: its
     * close may open another page.
     */
    public boolean throughBack(WayForm<W> way) {
        if (way.onItsOwn() || way.via().isEmpty()) return false;
        InputAt via = way.via().get();
        Optional<PartKey> group = via.groupPart();
        if (group.isPresent()) {
            return group.get().group().map(map.groups()::get).flatMap(GroupForm::back)
                    .filter(group.get().field()::equals).isPresent();
        }
        String on = via.screen().orElseThrow();
        return isBack(on, via.part()) && !overlay(on) && tabParent(on).isEmpty();
    }

    /** {@code constant}'s ways in, those through a way back left out. */
    public List<WayForm<W>> waysIn(String constant) {
        return screen(constant).map(s -> s.ways().stream().filter(way -> !throughBack(way)).toList())
                .orElse(List.of());
    }

    /**
     * Whether {@code way}, one of {@code constant}'s, leads up to it: the own input of a screen under it in the tree (a
     * Home button on every page). A walk takes it as any way; it hangs {@code constant} under nothing.
     */
    public boolean leadsUp(String constant, WayForm<W> way) {
        if (way.onItsOwn() || screen(constant).flatMap(ScreenForm::from).filter(way::equals).isPresent()) return false;
        return way.via().flatMap(InputAt::screen).filter(on -> above(on).contains(constant)).isPresent();
    }

    /**
     * Every screen {@code constant} is opened from: the one each way in is on, the ways that {@link #leadsUp lead up}
     * to it left out.
     */
    public Set<String> opensFrom(String constant) {
        Set<String> from = new LinkedHashSet<>();
        waysIn(constant).stream().filter(way -> !leadsUp(constant, way))
                .forEach(way -> onScreen(way).ifPresent(from::add));
        return from;
    }

    /**
     * The way in, by its place, that a screen with none of the tree's would hang under: its first that does not
     * {@link #leadsUp lead up} to it. Empty for the map's root and for a screen the tree has already.
     */
    public OptionalInt hungBy(String constant) {
        Optional<ScreenForm<P, W>> screen = screen(constant);
        if (screen.isEmpty() || screen.get().from().isPresent() || root().filter(constant::equals).isPresent()) {
            return OptionalInt.empty();
        }
        List<WayForm<W>> ways = screen.get().ways();
        return IntStream.range(0, ways.size()).filter(i -> !leadsUp(constant, ways.get(i))).findFirst();
    }

    /** Where the field {@code field} of {@code constant} stands for exploring. */
    public InputStatus status(String constant, String field) {
        PartKey key = PartKey.own(field);
        Optional<PartTraits> input = input(constant, key);
        if (isBack(constant, key) || opens(constant, key).isPresent() || input.filter(PartTraits::leaving).isPresent()) {
            return InputStatus.LINKED;
        }
        if (input.isEmpty()) return InputStatus.UNTRIED;
        PartTraits it = input.get();
        if (it.never().isPresent() || it.spends() || it.locked()) return InputStatus.NOT_PRESSED;
        if (it.failed().isPresent()) return InputStatus.FAILED;
        return it.tried() ? InputStatus.STAYS : InputStatus.UNTRIED;
    }

    /**
     * Whether the field {@code field} of {@code constant} only tells: said so, or a button or a text field whose picture
     * says info.
     */
    public boolean isInfo(String constant, String field) {
        PartKey key = PartKey.own(field);
        Optional<PartTraits> input = input(constant, key);
        Optional<String> picture = part(constant, key).filter(p -> p.kind() == Kind.BUTTON || p.kind() == Kind.FIELD)
                .flatMap(p -> input.flatMap(PartTraits::picture));
        return input.filter(PartTraits::info).isPresent() || ScreenGraph.isInfo(field, picture);
    }

    private boolean comesAndGoes(String constant, String field) {
        return input(constant, field).filter(PartTraits::occasional).isPresent();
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
     * Whether {@code constant} is done: every input it shows is in the map (said, or a start screen or an overlay that
     * opens {@link #onlyByItself by itself}), and none is {@link #left}. A screen nothing is cut on is never done, nor
     * one the map does not hold.
     */
    public boolean done(String constant) {
        Optional<ScreenForm<P, W>> screen = screen(constant);
        if (screen.isEmpty() || noneCut(constant)) return false;
        ScreenForm<P, W> s = screen.get();
        return (s.allCut() || onlyByItself(constant) || s.start()) && left(constant).isEmpty();
    }

    /**
     * Whether {@code constant} has nothing cut on it: no input and no way back; never an overlay, a start screen, a
     * screen
     * showing a group's parts, nor a band said all cut that the next screen follows on its own.
     */
    public boolean noneCut(String constant) {
        if (!fields(constant).isEmpty()) return false;
        Optional<ScreenForm<P, W>> screen = screen(constant);
        if (screen.isEmpty()) return true;
        ScreenForm<P, W> s = screen.get();
        return !hasBack(constant) && !s.overlay() && !s.start() && s.groups().isEmpty()
                && !(s.allCut() && followed(constant));
    }

    /** Whether another screen follows {@code constant} on its own. */
    private boolean followed(String constant) {
        return map.screens().values().stream().anyMatch(s -> !s.constant().equals(constant) && s.ways().stream()
                .anyMatch(way -> way.onItsOwn() && way.after().filter(constant::equals).isPresent()));
    }

    /**
     * A finished screen's shape: a menu when every input tried opened a screen, never-done ones, holders, the bot's
     * own code no screen is opened by and its way back aside; an activity when one stayed.
     */
    public Optional<Shape> shape(String constant) {
        boolean opened = false;
        for (String field : fields(constant)) {
            PartKey key = PartKey.own(field);
            Kind kind = part(constant, key).orElseThrow().kind();
            PartTraits input = input(constant, key).orElseThrow();
            boolean opens = opens(constant, key).isPresent();
            if (input.never().isPresent() || input.locked() || kind.holder() || kind == Kind.CUSTOM && !opens
                    || isBack(constant, key) || input.leaving() || !tried(constant, key)) {
                continue;
            }
            if (!opens) return Optional.of(Shape.ACTIVITY);
            opened = true;
        }
        return opened ? Optional.of(Shape.MENU) : Optional.empty();
    }

    /**
     * Whether {@code constant} can be reached now: the best of its ways in, each as bad as its input. The first screen
     * and an overlay that opens {@link #onlyByItself by itself} are always there.
     */
    public Presence presence(String constant) {
        Map<String, Presence> known = presences;
        if (known == null) {
            Set<String> sources = new LinkedHashSet<>();
            map.screens().values().forEach(s -> {
                if (onlyByItself(s.constant()) || s.ways().stream().allMatch(way -> leadsUp(s.constant(), way))) {
                    sources.add(s.constant());
                }
            });
            root().ifPresent(sources::add);
            List<Presence> each = ways().stream().map(e -> e.input().flatMap(key -> input(e.from(), key))
                    .map(MapLaws::presenceOf).orElse(Presence.ALWAYS)).toList();
            presences = known = Map.copyOf(graph().presences(sources, each));
        }
        return known.getOrDefault(constant, Presence.LOCKED);
    }

    private static Presence presenceOf(PartTraits input) {
        return input.locked() ? Presence.LOCKED : input.occasional() ? Presence.SOMETIMES : Presence.ALWAYS;
    }

    /** Every screen's ways in as edges, in declared order. */
    public List<Edge<P, W>> ways() {
        List<Edge<P, W>> built = ways;
        if (built == null) {
            List<Edge<P, W>> all = new ArrayList<>();
            map.screens().keySet().forEach(c -> all.addAll(waysInto(c)));
            ways = built = List.copyOf(all);
        }
        return built;
    }

    /** {@code constant}'s ways in as edges: one on its own an edge with no input. */
    private List<Edge<P, W>> waysInto(String constant) {
        List<Edge<P, W>> ways = new ArrayList<>();
        for (WayForm<W> way : waysIn(constant)) {
            if (way.onItsOwn()) {
                onScreen(way).ifPresent(after -> ways.add(new Edge<>(after, constant, Optional.empty(),
                        Optional.empty(), false, Optional.of(way))));
                continue;
            }
            InputAt via = way.via().orElse(null);
            if (via == null) continue;
            Optional<P> input = map.part(via).map(PartForm::held);
            Optional<PartKey> group = via.groupPart();
            if (group.isPresent()) {
                // A group's input leaves from every screen with the group, but the one it opens and one whose selected
                // tab it is: the game is there already.
                PartKey key = group.get();
                map.screens().values().forEach(from -> {
                    String c = from.constant();
                    if (c.equals(constant) || !from.groups().contains(key.group().orElseThrow()) || selects(c, key)) {
                        return;
                    }
                    ways.add(new Edge<>(c, constant, Optional.of(key), input, false, Optional.of(way)));
                });
                continue;
            }
            if (input.isPresent()) {
                ways.add(new Edge<>(via.screen().orElseThrow(), constant, Optional.of(via.part()), input, false,
                        Optional.of(way)));
            }
        }
        return ways;
    }

    /**
     * Every edge: each way in, then each way back to the screen a screen was made known from, then each way that leads
     * up, then each tab's copy of its screen's ways out.
     */
    public List<Edge<P, W>> edges() {
        List<Edge<P, W>> built = edges;
        if (built == null) edges = built = List.copyOf(allEdges());
        return built;
    }

    private List<Edge<P, W>> allEdges() {
        // Of paths as quick, a walk takes the first edge: a way back before another button that leads up as it does.
        Map<Boolean, List<Edge<P, W>>> byUp = ways().stream().collect(Collectors.partitioningBy(this::leadsUp));
        List<Edge<P, W>> edges = new ArrayList<>(byUp.get(false));
        Map<String, Set<String>> escapes = escapes(ways());
        map.screens().values().forEach(s -> {
            String c = s.constant();
            // A tab is left as the screen it is in is: its way back is that screen's. An overlay whose way out opens
            // another page (Quit?'s yes) has that way in its place.
            if (s.tab() || onlyByItself(c) || s.overlay() && closeOpens(c)) return;
            backTo(c).filter(p -> !backLeadsElsewhere(c, escapes.getOrDefault(c, Set.of()), p))
                    .ifPresent(p -> edges.add(back(c, p)));
        });
        edges.addAll(byUp.get(true));
        // A tab shows the screen it is in, so that screen's ways out leave from each of its tabs too.
        List<Edge<P, W>> own = List.copyOf(edges);
        for (String c : map.screens().keySet()) {
            Set<String> seen = new HashSet<>();
            for (Optional<String> up = tabParent(c); up.isPresent() && seen.add(up.get()); up = tabParent(up.get())) {
                String in = up.get();
                for (Edge<P, W> e : own) {
                    if (!e.from().equals(in) || e.onItsOwn() || e.to().equals(c)) continue;
                    Edge<P, W> copy = new Edge<>(c, e.to(), e.input(), e.via(), e.back(), e.way());
                    if (!edges.contains(copy) && e.input().filter(key -> selects(c, key)).isEmpty()) edges.add(copy);
                }
            }
        }
        return edges;
    }

    /** Whether the input that closes {@code constant} is a way in of another screen. */
    private boolean closeOpens(String constant) {
        return wayBack(constant).flatMap(back -> keyOn(constant, back)).flatMap(key -> opens(constant, key))
                .isPresent();
    }

    private boolean leadsUp(Edge<P, W> way) {
        return way.way().filter(in -> leadsUp(way.to(), in)).isPresent();
    }

    /** The page each screen's Escape always opens, by its ways: on Android, Escape is the platform's own Back. */
    private Map<String, Set<String>> escapes(List<Edge<P, W>> ways) {
        Map<String, Set<String>> escapes = new HashMap<>();
        for (Edge<P, W> way : ways) {
            boolean escape = way.input().flatMap(key -> part(way.from(), key)).filter(PartForm::escape).isPresent();
            if (!escape || way.way().orElseThrow().conditioned()) continue;
            if (screen(way.to()).map(ScreenForm::overlay).orElse(true)) continue;
            escapes.computeIfAbsent(way.from(), from -> new LinkedHashSet<>()).add(way.to());
        }
        return escapes;
    }

    /** Whether {@code constant}'s default way back is known to lead elsewhere than {@code to}: its Escape opens another. */
    private boolean backLeadsElsewhere(String constant, Set<String> escapeLeadsTo, String to) {
        return !hasBack(constant) && !map.close() && !escapeLeadsTo.isEmpty() && !escapeLeadsTo.contains(to);
    }

    /**
     * The screen {@code constant}'s {@code backTo} names; empty when its way back lands on its opener, and for a tab or
     * an overlay that opens by itself.
     */
    public Optional<String> backLandsOn(String constant) {
        return screen(constant).filter(s -> !onlyByItself(constant) && tabParent(constant).isEmpty())
                .flatMap(ScreenForm::backTo).filter(map.screens()::containsKey).filter(c -> !c.equals(constant));
    }

    /** Where {@code constant}'s way back leads: the screen its {@code backTo} names, else its parent, past each screen it followed on its own. */
    public Optional<String> backTo(String constant) {
        Optional<String> said = backLandsOn(constant);
        if (said.isPresent()) return said;
        Optional<String> up = parent(constant);
        Set<String> seen = new HashSet<>();
        for (String at = constant; followsOnItsOwn(at) && up.isPresent() && seen.add(at); up = parent(at)) {
            at = up.get();
        }
        return up;
    }

    /**
     * The way back from {@code constant} to {@code to}: its back, by its part when it is one it shows; another screen's
     * input by that input alone; no input for the default.
     */
    public Edge<P, W> back(String constant, String to) {
        Optional<InputAt> back = wayBack(constant);
        Optional<PartKey> key = back.flatMap(at -> keyOn(constant, at));
        if (key.isPresent()) {
            return new Edge<>(constant, to, key, part(constant, key.get()).map(PartForm::held), true,
                    Optional.empty());
        }
        Optional<P> via = back.flatMap(map::part).map(PartForm::held)
                .or(() -> screen(constant).flatMap(ScreenForm::inPlace));
        return new Edge<>(constant, to, Optional.empty(), via, true, Optional.empty());
    }

    /** The input {@code constant}'s way out presses, as held: an overlay's close; empty for the default one. */
    public Optional<P> wayOut(String constant) {
        return screen(constant).flatMap(s -> back(constant, constant).via());
    }

    // ---- the map's graph: costs, paths, home and traps ----

    /** The map's graphs over its {@link #ways} and {@link #edges}, built on first use. */
    MapGraph graph() {
        MapGraph built = graph;
        if (built == null) {
            Set<String> popups = new HashSet<>();
            map.screens().values().forEach(s -> {
                if (s.overlay()) popups.add(s.constant());
            });
            graph = built = MapGraph.of(List.copyOf(map.screens().keySet()), popups, map.close(),
                    ways().stream().map(this::hop).toList(), edges().stream().map(this::hop).toList());
        }
        return built;
    }

    private MapGraph.Hop hop(Edge<P, W> edge) {
        return new MapGraph.Hop(edge.from(), edge.to(), edge.back(), edge.onItsOwn(), edge.via().isPresent(),
                backLandsOn(edge.from()).isPresent(), cost(edge));
    }

    /**
     * What taking {@code edge} costs, in ms: the time the screen it reaches takes to show (else
     * {@link ScreenGraph#TAKES_MS}) and {@link ScreenGraph#STEP_COST_MS}; a way on its own, the time the screen it
     * leaves loads in.
     */
    public long cost(Edge<P, W> edge) {
        if (edge.onItsOwn()) return loadMs(edge.from());
        return screen(edge.to()).flatMap(ScreenForm::takes).map(Duration::toMillis).orElse(ScreenGraph.TAKES_MS)
                + ScreenGraph.STEP_COST_MS;
    }

    /** How long the screen after {@code constant} may take to show when it follows on its own. */
    public long loadMs(String constant) {
        return screen(constant).map(ScreenForm::loads).orElse(Setup.LOADS).toMillis();
    }

    /** What the quickest path from {@code from} costs to each screen it reaches, by {@link #cost}; itself at 0. */
    public Map<String, Long> costsFrom(String from) {
        return graph().costsFrom(from, i -> true);
    }

    /**
     * The quickest path {@code usable} allows from {@code from} to {@code to}, each edge by its number in
     * {@link #edges};
     * {@code below} is what the game shows under {@code from}, an overlay left to it, or null.
     */
    Optional<List<Integer>> pathTo(String from, String to, String below, IntPredicate usable) {
        return graph().over(from, below).pathTo(from, to, usable);
    }

    /** The screens that follow {@code constant} on its own, and those that follow them, nearest first; at most {@code most}. */
    List<String> followers(String constant, int most) {
        return graph().followers(constant, most);
    }

    /**
     * The screens {@code constant}'s ways in are on, and theirs in turn: every screen it is reached through, the ways
     * that {@link #leadsUp lead up} aside.
     */
    public Set<String> dependsOn(String constant) {
        List<Edge<P, W>> all = ways();
        return graph().dependsOn(constant, ScreenGraph.DEEPEST * ScreenGraph.DEEPEST, i -> !leadsUp(all.get(i)));
    }

    /**
     * The game's home, which a run with no home method of its own walks to: the {@link #root}, or, past a start screen,
     * the screen its loading ends on (Home after Loading and Splash).
     */
    public Optional<String> home() {
        Optional<String> start = start();
        if (start.isEmpty()) return root();
        String at = start.get();
        Set<String> seen = new HashSet<>(Set.of(at));
        for (Optional<String> next = after(at); next.isPresent() && seen.add(next.get()); next = after(at)) {
            at = next.get();
        }
        return Optional.of(at);
    }

    /** The first screen made known by following {@code constant} on its own, its tree's way in. */
    private Optional<String> after(String constant) {
        return map.screens().keySet().stream().filter(c -> followsOnItsOwn(c) && parent(c).filter(constant::equals)
                .isPresent()).findFirst();
    }

    /** The screens a run reaches from the {@link #home} and cannot come back from; empty for a map with no home. */
    public List<String> traps() {
        return home().map(h -> graph().traps(h)).orElse(List.of());
    }

    /** The screens that follow {@code constant} on its own, one step on, in the order declared: Victory or Defeat. */
    public List<String> results(String constant) {
        List<String> results = new ArrayList<>();
        map.screens().keySet().forEach(c -> {
            boolean follows = waysIn(c).stream()
                    .anyMatch(way -> way.onItsOwn() && onScreen(way).filter(constant::equals).isPresent());
            if (follows && !c.equals(constant)) results.add(c);
        });
        return List.copyOf(results);
    }

    /** The screens made known from {@code constant}, in declared order. */
    public List<String> children(String constant) {
        return map.screens().keySet().stream().filter(c -> !c.equals(constant))
                .filter(c -> parent(c).filter(constant::equals).isPresent()).toList();
    }

    /**
     * How many {@code from} steps lead from the first screen to {@code constant}: 0 for a screen made known from none
     * that is no overlay; empty for an overlay that opens by itself, or a chain that loops.
     */
    public OptionalInt depth(String constant) {
        Set<String> seen = new HashSet<>();
        String at = constant;
        for (int depth = 0; at != null && depth < ScreenGraph.DEEPEST && seen.add(at); depth++) {
            Optional<ScreenForm<P, W>> screen = screen(at);
            if (screen.isEmpty() || onlyByItself(at)) return OptionalInt.empty();
            if (screen.get().from().isEmpty()) return OptionalInt.of(depth);
            at = parent(at).orElse(null);
        }
        return OptionalInt.empty();
    }

    /** Whether a way on {@code constant}'s path from the first screen is an information input, or names help. */
    private boolean underInfo(String constant) {
        Set<String> seen = new HashSet<>();
        for (String at = constant; at != null && seen.add(at) && seen.size() < ScreenGraph.DEEPEST;
             at = parent(at).orElse(null)) {
            Optional<WayForm<W>> from = screen(at).flatMap(ScreenForm::from);
            if (from.isEmpty()) return false;
            Optional<InputAt> via = from.get().via();
            Optional<PartForm<P>> part = via.flatMap(map::part);
            boolean info = part.filter(p -> p.traits().info()).isPresent() || via.isPresent()
                    && ScreenGraph.isInfo(via.get().part().field(), part
                    .filter(p -> p.kind() == Kind.BUTTON || p.kind() == Kind.FIELD)
                    .flatMap(p -> p.traits().picture()));
            if (info || ScreenGraph.isInfo(at, Optional.empty())) return true;
        }
        return false;
    }

    /** {@link #nextToExplore(Optional, Predicate)} among the screens not {@link #done}. */
    public Optional<String> nextToExplore(Optional<String> at) {
        return nextToExplore(at, c -> !done(c));
    }

    /**
     * The screen exploring works on next from {@code at}, among the screens {@code open} keeps: {@code at} itself while
     * open, else the open screen nearest it by {@link #costsFrom}; ties, and no {@code at}, breadth first: the most
     * present, those under no information input, the shallowest, the first declared. Empty when none is open.
     */
    public Optional<String> nextToExplore(Optional<String> at, Predicate<String> open) {
        List<String> order = List.copyOf(map.screens().keySet());
        Comparator<String> breadthFirst = Comparator.<String, Presence>comparing(this::presence)
                .thenComparing(this::underInfo)
                .thenComparingInt(c -> depth(c).orElse(ScreenGraph.DEEPEST))
                .thenComparingInt(order::indexOf);
        List<String> left = order.stream()
                .filter(c -> depth(c).isPresent() && presence(c) != Presence.LOCKED && open.test(c)).toList();
        Optional<String> here = at.filter(map.screens()::containsKey);
        if (here.isEmpty()) return left.stream().min(breadthFirst);
        if (left.contains(here.get())) return here;
        Map<String, Long> away = costsFrom(here.get());
        // A screen no way reaches from here comes after every one that is, in the breadth-first order.
        return left.stream().min(Comparator.<String>comparingLong(c -> away.getOrDefault(c, Long.MAX_VALUE))
                .thenComparing(breadthFirst));
    }

    /**
     * The screen exploring works on next from {@code live}, the screen a live run stands on: while it runs, among the
     * screens with inputs {@link #left}, the run's work; else among those not {@link #done}.
     */
    public Optional<String> nextWork(Optional<String> live) {
        Optional<String> at = live.filter(map.screens()::containsKey);
        return at.isPresent() ? nextToExplore(at, c -> !left(c).isEmpty()) : nextToExplore(at);
    }

    /** {@link #nextWork} in words, each screen as {@code shown} names it; empty when nothing is left. */
    public String nextWorkSaid(Optional<String> live, Function<String, String> shown) {
        Optional<String> at = live.filter(map.screens()::containsKey);
        return nextWork(live).map(c -> "Next to explore: " + shown.apply(c) + (at.filter(c::equals).isPresent()
                ? ", where the run is: it finishes a screen before it leaves it."
                : at.isPresent() ? ", the nearest screen not done from " + shown.apply(at.get()) + ", where the run is."
                : ", the shallowest screen not done.")).orElse("");
    }

    /**
     * The ways {@code constant} says it is reached through a way back, a screen's own or a group's: none is a way in,
     * since the back of the screen it closes says where it lands.
     */
    public List<InputAt> backWaysInto(String constant) {
        return screen(constant).map(s -> s.ways().stream().filter(this::throughBack)
                .flatMap(w -> w.via().stream()).toList()).orElse(List.of());
    }

    /**
     * Every input a run exploring on its own cannot judge: it has no verdict, nor its strip's or tree's. An input only
     * read is never pressed, so it needs none; a strip, a tree or an area is scrolled, its members judged. A group's is
     * judged once, by its group.
     */
    public List<InputAt> untagged() {
        List<InputAt> untagged = new ArrayList<>();
        map.screens().keySet().forEach(c -> fields(c).forEach(field -> {
            if (part(c, PartKey.own(field)).orElseThrow().kind().holder()) return;
            input(c, field).filter(t -> !t.info() && !t.judged()).ifPresent(t -> untagged.add(InputAt.of(c, field)));
        }));
        map.groups().values().forEach(g -> g.parts().forEach((field, part) -> {
            if (!part.kind().input() || part.kind().holder()) return;
            if (!part.traits().info() && !part.traits().judged()) untagged.add(InputAt.ofGroup(g.constant(), field));
        }));
        return untagged;
    }
}
