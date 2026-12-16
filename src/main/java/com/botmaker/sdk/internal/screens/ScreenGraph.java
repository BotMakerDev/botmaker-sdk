// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * The bot's {@code Screens} read as a graph, keyed by constant name ({@code HOME}): each screen's {@code from} is
 * the tree Discovery walks, its {@code alsoFrom} and {@code back} the other edges a run may take. An input is named by
 * its screen and its field ({@code HOME}, {@code market}). Pure: it reads values and answers, and writes nothing.
 *
 * <p>Discovery's order is breadth first (the user's call, 2026-10-16, in place of finishing each opened screen first):
 * a screen an input opens gets its marker and its inputs cut at once, and is tried once the screens above it are
 * finished. {@link #nextToExplore} is the shallowest screen with work left, information last; {@link #untried} lists
 * a screen's inputs with its information ones last.
 *
 * <p>What is not always there is read off the edges, never flagged on a screen ({@link #presence}): a screen every
 * way into which passes an input that {@link Input#isOccasional comes and goes} shows only at times, and one behind a
 * {@link Input#lock locked} input is locked.
 */
public final class ScreenGraph {

    /** How long a walk up or down may be: a map deeper than this has a loop its names hide. */
    private static final int DEEPEST = 64;

    /** Whether a screen can be reached now, read off the ways into it, worst last. */
    public enum Presence { ALWAYS, SOMETIMES, LOCKED }

    /** What a finished screen is: every input opened a screen, or not. */
    public enum Shape { MENU, ACTIVITY }

    /**
     * One edge a walk can take: {@code via}, the part {@code input} of {@code from} (its own field, or one of its
     * groups'), reaches {@code to}. A {@code back} edge with no input is the default way out: the usual close button;
     * one whose input is no part of the screen has no {@code input}. {@code pick} is the copy of a repeated button it goes through, null for the
     * first; {@code state} the look of {@code via}'s button the edge needs ({@link Way#whenLooks}), null for any;
     * {@code when} the method answering whether it leads there now ({@link Way#when}), null for always. A way in with
     * no input is {@link #onItsOwn}: {@code to} follows {@code from} by itself, after a load ({@link Way#onItsOwn}).
     */
    public record Edge(String from, String to, PartKey input, Input via, boolean back, Pick pick, ButtonState state,
                       BooleanSupplier when) {

        public Edge(String from, String to, PartKey input, Input via, boolean back) {
            this(from, to, input, via, back, null, null, null);
        }

        /** The screen's own field it presses; empty for a group's part, the way back by default, or none. */
        public Optional<String> field() {
            return input instanceof PartKey.Own(String field) ? Optional.of(field) : Optional.empty();
        }

        /** Whether it is taken by waiting: {@code to} follows {@code from} by itself, nothing pressed. */
        public boolean onItsOwn() {
            return !back && input == null && via == null;
        }

        /** How it reads in a sentence: its field, else what its input acts on, else the way back. */
        public String label() {
            if (input != null) return pick == null ? input.toString() : input + " " + pick.label();
            if (onItsOwn()) return "on its own";
            return via == null ? "the way back" : via.label();
        }
    }

    /**
     * Where an input leads through {@code pick}'s copy, while its button looks as {@code state} says and {@code when}
     * answers true; each null for any.
     */
    public record Lead(Pick pick, ButtonState state, BooleanSupplier when, String to) {}

    private final Map<String, MapScreen> screens;
    /** The groups many screens show, by constant; each screen holds its groups' parts already. */
    private final Map<String, MapGroup> groups;
    /** The bot's own screens by the constant holding each, at run time; empty for a map read by Studio's tools. */
    private final Map<Screen, String> instances;
    /**
     * The game's usual close button, the bot's picture {@value #CLOSE}: what a way back with no input of its own
     * clicks. Null when the bot has none, so such a way is never taken.
     */
    private final Button close;
    /** {@link #mapGraph}, once built: a cache of what the fields above decide, so a race only builds it twice. */
    private MapGraph mapGraph;
    /** {@link #presences}, once worked out, the same way. */
    private Map<String, Presence> presences;

    /** The picture name of the game's usual close button, the one a way back with no input clicks: Firestone's. */
    public static final String CLOSE = "close_x";

    private ScreenGraph(Map<String, MapScreen> screens, Map<String, MapGroup> groups, Map<Screen, String> instances,
                        Button close) {
        this.screens = Collections.unmodifiableMap(new LinkedHashMap<>(screens));
        this.groups = Collections.unmodifiableMap(new LinkedHashMap<>(groups));
        this.instances = instances;
        this.close = close;
    }

    /** The graph of {@code screens}, constant name to screen, in the order the bot declares them. */
    public static ScreenGraph of(Map<String, MapScreen> screens) {
        return of(screens, Map.of());
    }

    /**
     * The graph of {@code screens} and {@code groups}, constant name to each, in the order the bot declares them; each
     * screen holds its groups' parts already ({@link MapScreen#of(Screen, Map)}).
     */
    public static ScreenGraph of(Map<String, MapScreen> screens, Map<String, MapGroup> groups) {
        return new ScreenGraph(screens == null ? Map.of() : screens, groups == null ? Map.of() : groups, Map.of(),
                null);
    }

    /**
     * This map, its ways back with no input clicking {@code close}; null for none. Every walk over the map, a run's
     * and the assistant's, takes its close button from here, so the two never disagree on one map.
     */
    public ScreenGraph withClose(Button close) {
        return new ScreenGraph(screens, groups, instances, close);
    }

    /** The map's groups, constant name to group, in the order the bot declares them; empty for a map with none. */
    public Map<String, MapGroup> groups() {
        return groups;
    }

    /** Whether the screen {@code constant} shows the part {@code key}: a field of its own, or of one of its groups. */
    public boolean shows(String constant, PartKey key) {
        return key != null && screen(constant).flatMap(s -> s.part(key)).isPresent();
    }

    /**
     * The group part {@code input} is, whatever screen shows it: this very input of a group, or a reference naming one
     * ({@code Groups.NAV_BAR.home}). Empty for a screen's own, or an input of no group: a screen's own field wins over
     * a group of the same constant's name.
     */
    public Optional<PartKey.OfGroup> groupKey(Input input) {
        if (input == null) return Optional.empty();
        InputName named = BotConstants.inputName(input);
        if (named != null) {
            if (screen(named.screen()).flatMap(s -> s.input(named.field())).isPresent()) return Optional.empty();
            MapGroup group = groups.get(named.screen());
            return group != null && group.inputs().containsKey(named.field())
                    ? Optional.of(PartKey.of(named.screen(), named.field())) : Optional.empty();
        }
        for (Map.Entry<String, MapGroup> g : groups.entrySet()) {
            for (Map.Entry<String, Input> field : g.getValue().inputs().entrySet()) {
                if (field.getValue() == input) return Optional.of(PartKey.of(g.getKey(), field.getKey()));
            }
        }
        return Optional.empty();
    }

    /**
     * The part of {@code constant} {@code input} is: one of its own fields (this very input, or a reference naming it),
     * or a part of one of its groups; empty for an input it does not show.
     */
    public Optional<PartKey> keyOn(String constant, Input input) {
        Optional<MapScreen> screen = screen(constant);
        if (screen.isEmpty() || input == null) return Optional.empty();
        Optional<PartKey> held = screen.get().keyOf(input);
        if (held.isPresent()) return held;
        Optional<PartKey.OfGroup> group = groupKey(input);
        if (group.isPresent()) return group.filter(g -> shows(constant, g)).map(PartKey.class::cast);
        return nameOf(input).filter(n -> n.screen().equals(constant)).map(n -> PartKey.own(n.field()));
    }

    /** The game's usual close button, set by {@link #withClose}; null when the bot has none. */
    public Button close() {
        return close;
    }

    /** The graph of the bot's own {@code screens}, constant name to screen, in the order the bot declares them. */
    public static ScreenGraph ofScreens(Map<String, Screen> screens) {
        return ofScreens(screens, Map.of());
    }

    /**
     * The graph of the bot's own {@code screens} and {@code groups}, constant name to each, in the order the bot
     * declares them; each screen folds in the parts of the groups it has.
     */
    public static ScreenGraph ofScreens(Map<String, Screen> screens, Map<String, Group> groups) {
        Map<Group, String> named = new IdentityHashMap<>();
        Map<String, MapGroup> readGroups = new LinkedHashMap<>();
        groups.forEach((constant, group) -> {
            // One group held by two constants is the first one's: a second name would split its screens.
            if (named.putIfAbsent(group, constant) == null) readGroups.put(constant, MapGroup.of(group));
        });
        Map<String, MapScreen> read = new LinkedHashMap<>();
        Map<Screen, String> instances = new IdentityHashMap<>();
        screens.forEach((constant, screen) -> {
            read.put(constant, MapScreen.of(screen, named, readGroups));
            instances.put(screen, constant);
        });
        return new ScreenGraph(read, readGroups, Collections.unmodifiableMap(instances), null);
    }

    public Map<String, MapScreen> screens() {
        return screens;
    }

    /** The screen called {@code constant}. */
    public Optional<MapScreen> screen(String constant) {
        return Optional.ofNullable(constant == null ? null : screens.get(constant));
    }

    /** The input {@code field} of {@code constant}, as its strip leaves it ({@link MapScreen#effective}). */
    public Optional<Input> input(String constant, String field) {
        return screen(constant).flatMap(s -> s.effective(field));
    }

    /** The part {@code key} of {@code constant} as {@link #input(String, String)} gives it; a group's as it holds it. */
    public Optional<Input> input(String constant, PartKey key) {
        return key == null ? Optional.empty() : screen(constant).flatMap(s -> s.effective(key));
    }

    /**
     * The input {@code name} names ({@link #nameOf}): a screen's field as its strip leaves it, else a group's field;
     * empty for none.
     */
    public Optional<Input> input(InputName name) {
        if (name == null) return Optional.empty();
        Optional<Input> own = input(name.screen(), name.field());
        if (own.isPresent()) return own;
        return Optional.ofNullable(groups.get(name.screen())).map(g -> g.inputs().get(name.field()));
    }

    /**
     * The map's root: its {@link #start} screen, else the first screen declared that is reached from none and is no
     * popup — the game's home, which a run with no home method of its own walks to (2026-10-16). Empty for a map with
     * none.
     */
    public Optional<String> root() {
        return start().or(() -> screens.entrySet().stream()
                .filter(e -> e.getValue().from() == null && !e.getValue().isPopup())
                .map(Map.Entry::getKey).findFirst());
    }

    /**
     * The game's home, which a run with no home method of its own walks to: the {@link #root}, or, past a start
     * screen, the screen its loading ends on (Home after Loading and Splash). Nothing leads back to a start screen.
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
        return screens.keySet().stream().filter(c -> followsOnItsOwn(c) && parent(c).filter(constant::equals)
                .isPresent()).findFirst();
    }

    /** The screen the game opens on, its loading screen ({@link Setup#start}): the first declared so. */
    public Optional<String> start() {
        return screens.entrySet().stream().filter(e -> e.getValue().isStart() && !e.getValue().isPopup())
                .map(Map.Entry::getKey).findFirst();
    }

    /**
     * The screen where the game is ready to play ({@code Setup.ready()}), the setup walk's end: the first declared so,
     * popups aside (one opens over any screen); empty for none. edit_map keeps one; a hand-written second is ignored.
     */
    public Optional<String> ready() {
        return screens.entrySet().stream().filter(e -> e.getValue().setup().isReady() && !e.getValue().isPopup())
                .map(Map.Entry::getKey).findFirst();
    }

    /**
     * Whether {@code here}, the screen the game shows, is the map's {@link #ready} screen: {@code SetupGoal.READY}'s
     * check. Throws when the map marks none, so the goal reads unknown rather than unmet.
     */
    public boolean isReady(Optional<String> here) {
        Optional<String> ready = ready();
        if (ready.isEmpty()) throw new IllegalStateException("The bot's map marks no ready screen (Setup.ready()).");
        return here.filter(ready.get()::equals).isPresent();
    }

    /** The screens only a fresh install shows ({@code Setup.setupOnly()}), in the map's order. */
    public List<String> setupOnly() {
        return screens.entrySet().stream().filter(e -> e.getValue().setup().isSetupOnly())
                .map(Map.Entry::getKey).toList();
    }

    /**
     * The screen {@code way} is on: the one its input is a field of, or the one it follows on its own; for a group's
     * input, the first screen showing the group that does not select it.
     */
    public Optional<String> onScreen(Way way) {
        if (way == null) return Optional.empty();
        if (way.isOnItsOwn()) return constantOf(way.after());
        Optional<PartKey.OfGroup> group = groupKey(way.via());
        if (group.isPresent()) {
            return screens.keySet().stream().filter(c -> shows(c, group.get()) && !selects(c, group.get()))
                    .findFirst();
        }
        return nameOf(way.via()).map(InputName::screen);
    }

    /** The name the game shows for {@code constant}, or the constant when it has none. */
    public String shown(String constant) {
        MapScreen screen = screens.get(constant);
        return screen == null || screen.name() == null || screen.name().isBlank() ? constant : screen.name();
    }

    /** The name of the group {@code constant} as its setup gives it; the constant itself when it gives none. */
    public String groupShown(String constant) {
        MapGroup group = groups.get(constant);
        return group == null || group.setup().name() == null || group.setup().name().isBlank() ? constant
                : group.setup().name();
    }

    /** The constant {@code typed} names: the constant itself, or the name the game shows, in any case. */
    public Optional<String> named(String typed) {
        if (typed == null || typed.isBlank()) return Optional.empty();
        String wanted = typed.strip();
        return screens.keySet().stream().filter(c -> c.equalsIgnoreCase(wanted)).findFirst()
                .or(() -> screens.keySet().stream().filter(c -> shown(c).equalsIgnoreCase(wanted)).findFirst());
    }

    /**
     * The constant {@code screen} is: the one a reference names ({@code BotConstants.screen}), else the constant
     * holding this very screen.
     */
    public Optional<String> constantOf(Screen screen) {
        if (screen == null) return Optional.empty();
        String named = BotConstants.screenName(screen);
        if (named != null) return screens.containsKey(named) ? Optional.of(named) : Optional.empty();
        return Optional.ofNullable(instances.get(screen));
    }

    /** The bot's own screen held by {@code constant}, at run time; empty for a map read by Studio's tools. */
    public Optional<Screen> instance(String constant) {
        return instances.entrySet().stream().filter(e -> e.getValue().equals(constant)).map(Map.Entry::getKey)
                .findFirst();
    }

    /**
     * The screen and the field {@code input} is: the one a reference names ({@code BotConstants.input}), else the
     * field holding this very input. A group's input is named by its group, as the bot's Java names it
     * ({@code NAV_BAR}, {@code home}), whatever screen shows it; {@link #keyOn} says which part of a given screen it
     * is. Empty for an input neither a screen nor a group of the map holds.
     */
    public Optional<InputName> nameOf(Input input) {
        if (input == null) return Optional.empty();
        InputName named = BotConstants.inputName(input);
        // A screen's own field first: Screens.SHOP.buy and a group Groups.SHOP may share a constant's name.
        if (named != null && screen(named.screen()).flatMap(s -> s.input(named.field())).isPresent()) {
            return Optional.of(named);
        }
        Optional<PartKey.OfGroup> group = groupKey(input);
        if (group.isPresent()) return group.map(g -> new InputName(g.constant(), g.field()));
        if (named != null) return Optional.empty();
        for (Map.Entry<String, MapScreen> e : screens.entrySet()) {
            for (Map.Entry<String, Input> field : e.getValue().inputs().entrySet()) {
                if (field.getValue() == input) return Optional.of(new InputName(e.getKey(), field.getKey()));
            }
        }
        return Optional.empty();
    }

    /** The screen and the field holding {@code readout}, this very value; empty when no screen of the map holds it. */
    public Optional<InputName> nameOf(Readout readout) {
        if (readout == null) return Optional.empty();
        for (Map.Entry<String, MapScreen> e : screens.entrySet()) {
            for (Map.Entry<String, Readout> field : e.getValue().readouts().entrySet()) {
                if (field.getValue() == readout) return Optional.of(new InputName(e.getKey(), field.getKey()));
            }
        }
        return Optional.empty();
    }

    /** The screen and the field holding {@code action}, this very value; empty when no screen of the map holds it. */
    public Optional<InputName> nameOf(Do action) {
        if (action == null) return Optional.empty();
        for (Map.Entry<String, MapScreen> e : screens.entrySet()) {
            for (Map.Entry<String, Do> field : e.getValue().actions().entrySet()) {
                if (field.getValue() == action) return Optional.of(new InputName(e.getKey(), field.getKey()));
            }
        }
        return Optional.empty();
    }

    /**
     * The screens that follow {@code constant} on its own, one step on, in the order declared: how a fight ends,
     * Victory or Defeat each {@code .after(FIGHT)}. {@link #followers} goes on past them.
     */
    public List<String> results(String constant) {
        List<String> results = new ArrayList<>();
        screens.forEach((c, screen) -> {
            boolean follows = screen.ways().stream()
                    .anyMatch(way -> way.isOnItsOwn() && onScreen(way).filter(constant::equals).isPresent());
            if (follows && !c.equals(constant)) results.add(c);
        });
        return List.copyOf(results);
    }

    /**
     * The screen {@code constant} was made known from: the screen its {@code from} is an input of, or the one it
     * follows on its own. A {@code from} through a way back is none: its next way in is.
     */
    public Optional<String> parent(String constant) {
        Optional<Way> from = screen(constant).flatMap(s -> s.from() == null || !throughBack(s.from())
                ? Optional.ofNullable(s.from()) : waysIn(s).stream().findFirst());
        Optional<String> on = from.flatMap(this::onScreen);
        if (on.filter(constant::equals).isEmpty()) return on;
        // A screen opened by its own group's input (Home by the bar's home): the next screen with the group.
        PartKey.OfGroup key = from.map(Way::via).flatMap(this::groupKey).orElse(null);
        if (key == null || !shows(constant, key)) return on;
        return screens.keySet().stream().filter(c -> !c.equals(constant) && shows(c, key) && !selects(c, key))
                .findFirst();
    }

    /** Whether {@code constant}'s selected tab ({@link Setup#selected}) is its part {@code key}. */
    public boolean selects(String constant, PartKey key) {
        return key != null && screen(constant).map(s -> s.setup().selected()).flatMap(tab -> keyOn(constant, tab))
                .filter(key::equals).isPresent();
    }

    /** The screen {@code constant} is a panel of ({@link Setup#panelOf}); empty for a screen of its own. */
    public Optional<String> panelOf(String constant) {
        return screen(constant).map(s -> s.setup().panelOf()).flatMap(this::constantOf)
                .filter(c -> !c.equals(constant));
    }

    /** The screen {@code constant} is a tab of ({@link Setup#tab}): the one its way in is on; empty for none. */
    public Optional<String> tabParent(String constant) {
        return screen(constant).filter(MapScreen::isTab).map(MapScreen::from).flatMap(this::onScreen)
                .filter(c -> !c.equals(constant));
    }

    /** Whether {@code constant} is a tab of {@code screen}, or a tab of one of its tabs. */
    public boolean tabOf(String constant, String screen) {
        Set<String> seen = new HashSet<>();
        for (Optional<String> up = tabParent(constant); up.isPresent() && seen.add(up.get()); up = tabParent(up.get())) {
            if (up.get().equals(screen)) return true;
        }
        return false;
    }

    /**
     * What tells {@code constant} ({@link Markers#of(MapScreen)}): a tab's button found through the reference its way
     * in names it by, as Studio's tools read the map. Nothing tells a screen not in the map.
     */
    public Markers markers(String constant) {
        MapScreen screen = screens.get(constant);
        if (screen == null) return new Markers(List.of(), List.of());
        if (!screen.isTab()) return Markers.of(screen);
        return Markers.of(screen, tab(screen));
    }

    /** The button a tab is told by picked, found through the reference its way in names it by; null for none. */
    private Button tab(MapScreen screen) {
        if (!screen.isTab()) return null;
        if (Input.buttonOf(screen.fromInput()) instanceof Button button && BotConstants.inputName(button) == null) {
            return button;
        }
        return nameOf(screen.fromInput()).flatMap(this::input)
                .filter(Button.class::isInstance).map(Button.class::cast).orElse(null);
    }

    /**
     * {@code screen}, the map's {@code constant} as a tool changes it, told by {@code now} as parts ({@link
     * MarkParts#toldBy}): what its tab button adds to {@link #markers} stays the tab's, never written as its own.
     */
    public MapScreen toldBy(String constant, MapScreen screen, Markers now) {
        MapScreen held = screens.get(constant);
        return MarkParts.toldBy(screen, now, held == null ? null : tab(held));
    }

    /** The screen holding {@code edge}'s input: the one it leaves, else, for a tab's, the screen the tab is in. */
    public String holder(Edge edge) {
        // A group's part is pressed on the screen showing it, as is the screen's own.
        if (keyOn(edge.from(), edge.via()).isPresent()) return edge.from();
        // A group's way copied onto a tab without the group: pressed on its parent, else the first screen with it.
        Optional<PartKey.OfGroup> group = groupKey(edge.via());
        if (group.isPresent()) {
            return tabParent(edge.from()).filter(p -> shows(p, group.get())).or(() -> screens.keySet().stream()
                    .filter(c -> shows(c, group.get())).findFirst()).orElse(edge.from());
        }
        return nameOf(edge.via()).map(InputName::screen).filter(screens::containsKey).orElse(edge.from());
    }

    /** Every screen a way into {@code constant} is on: its {@code from}'s, then each {@code alsoFrom}'s. */
    public Set<String> opensFrom(String constant) {
        Set<String> from = new LinkedHashSet<>();
        screen(constant).ifPresent(screen -> waysIn(screen).forEach(way -> onScreen(way).ifPresent(from::add)));
        return from;
    }

    /** Whether {@code constant} follows the screen it was made known from on its own: Home after the loading screen. */
    public boolean followsOnItsOwn(String constant) {
        return screen(constant).map(MapScreen::from).filter(Way::isOnItsOwn).isPresent();
    }

    /**
     * How long the screen after {@code constant} may take to show when it follows on its own: the start screen's load,
     * or a transition's ({@link Setup#loadTime}).
     */
    public long loadMs(String constant) {
        return screen(constant).map(s -> s.setup().loadTime()).orElse(Setup.LOADS).toMillis();
    }

    /**
     * The screens that follow {@code constant} on its own, and those that follow them in turn, nearest first: what the
     * game shows once a transition is done, Battle after Entering battle (the user's call, 2026-10-18).
     */
    public List<String> followers(String constant) {
        return mapGraph().followers(constant, DEEPEST);
    }

    /** The screens {@code constant}'s ways in are on, and theirs in turn: every screen it is reached through. */
    public Set<String> dependsOn(String constant) {
        return mapGraph().dependsOn(constant, DEEPEST * DEEPEST);
    }

    /** The screens above {@code constant} in the tree: its parent, the parent's, and so on to the first screen. */
    public Set<String> above(String constant) {
        Set<String> up = new LinkedHashSet<>();
        for (Optional<String> at = parent(constant); at.isPresent() && up.add(at.get()) && up.size() < DEEPEST; ) {
            at = parent(at.get());
        }
        return up;
    }

    /** The screens made known from {@code constant}, in declared order. */
    public List<String> children(String constant) {
        return screens.keySet().stream().filter(c -> !c.equals(constant))
                .filter(c -> parent(c).filter(constant::equals).isPresent()).toList();
    }

    /** The screen the field {@code field} of {@code constant} opens, by any screen's {@code from} or {@code alsoFrom}. */
    public Optional<String> opens(String constant, String field) {
        return opens(constant, PartKey.own(field));
    }

    /** The screen the part {@code key} of {@code constant} opens, its own field or a group's. */
    public Optional<String> opens(String constant, PartKey key) {
        return leads(constant, key).stream().map(Lead::to).findFirst();
    }

    /**
     * Where pressing the field {@code field} of {@code constant} takes the game: the screen it {@link #opens}, else,
     * for its way back, the screen that returns to (its parent); empty for an input that leaves the screen as it is.
     */
    public Optional<String> goesTo(String constant, String field) {
        return goesTo(constant, PartKey.own(field));
    }

    /**
     * {@link #goesTo(String, String)} of the part {@code key} of {@code constant}, its own field or a group's: where a
     * walk pressing it lands, so the map's window goes where a run would.
     */
    public Optional<String> goesTo(String constant, PartKey key) {
        return goesTo(constant, key, Optional.empty());
    }

    /**
     * {@link #goesTo(String, PartKey)} after coming from {@code cameFrom}: a way back with no {@link Setup#backTo}
     * closes back to the screen that opened it, so when {@code cameFrom} is one of {@link #openedOn} it lands there
     * (Resource download, opened by the HUD on Home or on Stage, closes back to whichever).
     */
    public Optional<String> goesTo(String constant, PartKey key, Optional<String> cameFrom) {
        Optional<String> opens = opens(constant, key);
        if (opens.isPresent() || !isBack(constant, key)) return opens;
        if (backLandsOn(constant).isEmpty()) {
            Optional<String> opener = cameFrom.filter(openedOn(constant)::contains);
            if (opener.isPresent()) return opener;
        }
        return backTo(constant);
    }

    /**
     * Every screen a walk can stand on to open {@code constant}: each way in's screen, and for a way through a group's
     * part, every other screen showing that group, as {@link #leads} counts them.
     */
    public Set<String> openedOn(String constant) {
        Set<String> on = new LinkedHashSet<>();
        screen(constant).ifPresent(screen -> waysIn(screen).forEach(way -> {
            Optional<PartKey.OfGroup> group = groupKey(way.via());
            if (group.isPresent()) {
                screens.keySet().stream().filter(c -> !c.equals(constant) && shows(c, group.get())
                        && !selects(c, group.get())).forEach(on::add);
            } else {
                onScreen(way).ifPresent(on::add);
            }
        }));
        return on;
    }

    /**
     * Every screen the field {@code field} of {@code constant} opens, each with the copy and the look of its button
     * the way needs, in declared order: one for most inputs, one per copy or per look for a button that leads where
     * its copy or its look says.
     */
    public List<Lead> leads(String constant, String field) {
        return leads(constant, PartKey.own(field));
    }

    /** {@link #leads(String, String)} of the part {@code key} of {@code constant}, its own field or a group's. */
    public List<Lead> leads(String constant, PartKey key) {
        List<Lead> leads = new ArrayList<>();
        boolean group = key instanceof PartKey.OfGroup;
        for (String c : screens.keySet()) {
            // A group's input opens nothing from the screen it opens, nor from one whose selected tab it is.
            if (group && (c.equals(constant) || selects(constant, key))) continue;
            for (Way way : waysIn(screens.get(c))) {
                if (keyOn(constant, way.via()).filter(key::equals).isPresent()) {
                    leads.add(new Lead(way.pick(), way.state(), way.when(), c));
                }
            }
        }
        return leads;
    }

    /** Whether the field {@code field} of {@code constant} was tried: settled, its way back, or it opened a screen. */
    public boolean tried(String constant, String field) {
        return tried(constant, PartKey.own(field));
    }

    /** {@link #tried(String, String)} of the part {@code key} of {@code constant}, its own field or a group's. */
    public boolean tried(String constant, PartKey key) {
        return input(constant, key).filter(Input::settled).isPresent() || isBack(constant, key)
                || opens(constant, key).isPresent();
    }

    /** Whether the field {@code field} of {@code constant} is its way back. */
    public boolean isBack(String constant, String field) {
        return isBack(constant, PartKey.own(field));
    }

    /** Whether the part {@code key} of {@code constant}, its own field or a group's, is its way back. */
    public boolean isBack(String constant, PartKey key) {
        return Optional.ofNullable(wayBack(constant)).flatMap(back -> keyOn(constant, back)).filter(key::equals)
                .isPresent();
    }

    /**
     * The way back a walk takes from {@code constant}: its own {@code back}, else the first of its groups' backs
     * ({@link GroupSetup#back}) that it holds, as it holds it; null for none. Never written as its own.
     */
    public Input wayBack(String constant) {
        MapScreen screen = screens.get(constant);
        if (screen == null) return null;
        if (screen.back() != null) return screen.back();
        return screen.groupConstants().stream().map(groups::get).filter(Objects::nonNull)
                .map(group -> group.setup().back()).filter(Objects::nonNull)
                .flatMap(back -> screen.held(back).stream()).findFirst().orElse(null);
    }

    /**
     * {@code constant}'s fields still to try, those that come and go aside, in the order Discovery tries them: the
     * screen's own work first, its information ({@link #isInfo}) last.
     */
    public List<String> untried(String constant) {
        return fields(constant).stream().filter(f -> !comesAndGoes(constant, f) && !tried(constant, f))
                .sorted(Comparator.comparing(f -> isInfo(f, input(constant, f).orElse(null)))).toList();
    }

    /**
     * Whether the input {@code input}, the field {@code field}, only tells: {@link Input#isInfo}, or a picture or
     * a field called help, info, rules, faq, how to play, a leaderboard or the rankings ({@code help_button},
     * {@code info_i}, {@code i}). Discovery tries such an input last on its screen, and explores the screen it opens
     * after every other (the user's call, 2026-10-16). A rank-up or a tier's button is no information: {@code rank}
     * alone and an {@code i} inside a name are not.
     */
    public static boolean isInfo(String field, Input input) {
        if (input != null && input.isInfo()) return true;
        return isInfo(field, Input.buttonOf(input) instanceof Button button && button.picture() != null
                ? Optional.of(button.picture().id()) : Optional.empty());
    }

    /** {@link #isInfo(String, Input)} by names alone: the field {@code field} and its button's picture's id. */
    public static boolean isInfo(String field, Optional<String> picture) {
        if (picture.filter(id -> INFO.matcher(id).find()).isPresent()) return true;
        return field != null && INFO.matcher(snake(field)).find();
    }

    private static final Pattern INFO = Pattern.compile(
            "(?i)^i$|(^|_)(help|info|rules|faq|how_to_play|leaderboards?|rankings)(_|$)");

    /** {@code infoLuck} as {@code info_luck}: a field's words as a picture's id spells them. */
    private static String snake(String field) {
        return field.replaceAll("([a-z0-9])([A-Z])", "$1_$2");
    }

    /** {@code constant}'s fields that come and go and were never seen to try. */
    public List<String> unseen(String constant) {
        return fields(constant).stream().filter(f -> comesAndGoes(constant, f) && !tried(constant, f)).toList();
    }

    /** Whether anything on {@code constant} was tried. */
    public boolean triedAny(String constant) {
        return fields(constant).stream().anyMatch(f -> tried(constant, f));
    }

    /**
     * Where the field {@code field} of {@code constant} stands for exploring: linked when a way from it is in the map,
     * it is the screen's way back or it is {@link Input#isLeaving leaving}; else not pressed when it is never done,
     * spends a fact or is locked; else failed when its last press did not take; else stays when it was tried; else
     * untried. One verdict not said yet is untried: the screen is not done until it is judged.
     */
    public InputStatus status(String constant, String field) {
        Optional<Input> input = input(constant, field);
        if (isBack(constant, field) || opens(constant, field).isPresent()
                || input.filter(Input::isLeaving).isPresent()) {
            return InputStatus.LINKED;
        }
        if (input.isEmpty()) return InputStatus.UNTRIED;
        Input it = input.get();
        if (it.never() != null || it.spends() != null || it.locked() != null) return InputStatus.NOT_PRESSED;
        if (it.failed() != null) return InputStatus.FAILED;
        return it.isTried() ? InputStatus.STAYS : InputStatus.UNTRIED;
    }

    /**
     * {@code constant}'s fields still to press, untried or failed, in the order Discovery presses them: the screen's
     * own work first, its information ({@link #isInfo}) last. Those that come and go are aside.
     */
    public List<String> left(String constant) {
        return fields(constant).stream().filter(f -> !comesAndGoes(constant, f) && status(constant, f).counts())
                .sorted(Comparator.comparing(f -> isInfo(f, input(constant, f).orElse(null)))).toList();
    }

    /**
     * Whether {@code constant} is done: every input it shows is in the map ({@link Setup#isAllCut}, which a popup and
     * a start screen need not say, the game showing them on its own), and none is {@link #left}. A screen nothing is
     * cut on is never done, nor one the map does not hold.
     */
    public boolean done(String constant) {
        MapScreen screen = screens.get(constant);
        if (screen == null || noneCut(constant)) return false;
        boolean allCut = screen.setup().isAllCut() || screen.isPopup() || screen.isStart();
        return allCut && left(constant).isEmpty();
    }

    /**
     * Whether {@code constant} has nothing cut on it: no input and no way back. A popup is never so: the game opens
     * it, and its default way back (the usual close button) is its way out. Nor is a start screen: the screen
     * after it follows on its own. Nor a screen showing a group's parts, nor a band said all cut that the next screen
     * follows on its own (Logging in): neither has an input of its own to cut.
     */
    public boolean noneCut(String constant) {
        MapScreen screen = screens.get(constant);
        return fields(constant).isEmpty() && (screen == null || wayBack(constant) == null && !screen.isPopup()
                && !screen.isStart() && screen.groupConstants().isEmpty()
                && !(screen.setup().isAllCut() && !followers(constant).isEmpty()));
    }

    /**
     * The first screen, popups included, with no marker that does not say why it has none ({@code marker — every
     * icon here animates} among its {@link Setup#owes}): one with a reason holds no other screen back.
     */
    public Optional<String> owingMarker() {
        return screens.entrySet().stream().filter(e -> !e.getValue().hasMarker() && !markerExplained(e.getValue()))
                .map(Map.Entry::getKey).findFirst();
    }

    /** Whether a thing owed is the marker, with why: {@code marker — every icon here animates}. */
    public static boolean markerWithReason(String owed) {
        return MARKER_REASON.matcher(owed).matches();
    }

    private static final Pattern MARKER_REASON = Pattern.compile("(?i)marker[ \\t]+[—–-][ \\t]+\\S.*");

    private static boolean markerExplained(MapScreen screen) {
        return screen.owes().stream().anyMatch(ScreenGraph::markerWithReason);
    }

    /**
     * The screen Discovery explores next: the shallowest one still unfinished, so a screen's own inputs are all
     * tried before any screen they opened, and main screens before the panels under them (the user's call,
     * 2026-10-16, breadth first). One that shows only at times ({@link #presence}: Engineer, whose Home button shows
     * only while tools wait) comes after every other, then one opened by an information input ({@link #isInfo}:
     * help, rules, a leaderboard); a locked one is none to go to, nor is a popup. Of two otherwise alike, the one
     * declared first, as the map was found. Empty when nothing is left.
     */
    public Optional<String> nextToExplore() {
        return nextToExplore(Optional.empty());
    }

    /**
     * The screen exploring works on next from {@code at}, the screen a run stands on (spec
     * {@code 2026-11-20-explore-screen-done-design.md}): {@code at} itself while it is not {@link #done}, so a screen is
     * finished before it is left; else the not-done screen nearest it by the map's ways, a walk costing about a press
     * a way; ties, and no {@code at}, by {@link #nextToExplore()}'s order, breadth first. Empty when nothing is left.
     */
    public Optional<String> nextToExplore(Optional<String> at) {
        return nextToExplore(at, c -> !done(c));
    }

    /**
     * The screen exploring works on next as the assistant and the Screens window both name it, from {@code live}, the
     * screen a live run stands on: while it runs, among the screens with inputs left to press, the run's work, a
     * screen only not all cut being cutting work it never goes to. Empty when nothing is left.
     */
    public Optional<String> nextWork(Optional<String> live) {
        Optional<String> at = live.filter(screens()::containsKey);
        return at.isPresent() ? nextToExplore(at, c -> !left(c).isEmpty()) : nextToExplore(at);
    }

    /** {@link #nextWork} in words, as read_map, read_guide and ▶▶ say it; empty when nothing is left. */
    public String nextWorkSaid(Optional<String> live) {
        Optional<String> at = live.filter(screens()::containsKey);
        return nextWork(live).map(c -> "Next to explore: " + shown(c) + (at.filter(c::equals).isPresent()
                ? ", where the run is: it finishes a screen before it leaves it."
                : at.isPresent() ? ", the nearest screen not done from " + shown(at.get()) + ", where the run is."
                : ", the shallowest screen not done.")).orElse("");
    }

    /**
     * As {@link #nextToExplore(Optional)}, among the screens {@code open} keeps in place of those not {@link #done}: a
     * run keeps those it has work of its own on, set-aside ones in a second call.
     */
    public Optional<String> nextToExplore(Optional<String> at, Predicate<String> open) {
        List<String> order = new ArrayList<>(screens.keySet());
        Map<String, Presence> presence = presences();
        Comparator<String> breadthFirst = Comparator.<String, Presence>comparing(presence::get)
                .thenComparing(this::underInfo)
                .thenComparingInt(c -> depth(c).orElse(DEEPEST))
                .thenComparingInt(order::indexOf);
        List<String> left = order.stream()
                .filter(c -> depth(c).isPresent() && presence.get(c) != Presence.LOCKED && open.test(c)).toList();
        Optional<String> here = at.filter(screens::containsKey);
        if (here.isEmpty()) return left.stream().min(breadthFirst);
        if (left.contains(here.get())) return here;
        Map<String, Long> away = costsFrom(here.get());
        // A screen no way reaches from here comes after every one that is, in the breadth-first order.
        return left.stream().min(Comparator.<String>comparingLong(c -> away.getOrDefault(c, Long.MAX_VALUE))
                .thenComparing(breadthFirst));
    }

    /** Whether a way on {@code constant}'s path from the first screen is an information input, or names help. */
    private boolean underInfo(String constant) {
        Set<String> seen = new HashSet<>();
        for (String at = constant; at != null && seen.add(at) && seen.size() < DEEPEST; at = parent(at).orElse(null)) {
            MapScreen screen = screens.get(at);
            if (screen == null || screen.from() == null) return false;
            Optional<InputName> via = nameOf(screen.fromInput());
            if (via.filter(v -> isInfo(v.field(), input(v).orElse(null))).isPresent()
                    || INFO.matcher(at).find()) {
                return true;
            }
        }
        return false;
    }

    /**
     * How many {@code from} steps lead from the first screen to {@code constant}: 0 for a screen made known from
     * none that is no popup; empty for a popup, or a chain that loops.
     */
    public OptionalInt depth(String constant) {
        Set<String> seen = new HashSet<>();
        String at = constant;
        for (int depth = 0; at != null && depth < DEEPEST && seen.add(at); depth++) {
            MapScreen screen = screens.get(at);
            if (screen == null || screen.isPopup()) return OptionalInt.empty();
            if (screen.from() == null) return OptionalInt.of(depth);
            at = parent(at).orElse(null);
        }
        return OptionalInt.empty();
    }

    /**
     * A finished screen's shape: a menu when every input tried, never-done, strips, the bot's own code (no one tried it)
     * and its way back aside, opened one.
     */
    public Optional<Shape> shape(String constant) {
        boolean opened = false;
        for (String field : fields(constant)) {
            Input input = input(constant, field).orElseThrow();
            if (input.never() != null || input.locked() != null || input instanceof Strip || input instanceof Tree
                    || input instanceof Scrolling || input instanceof Custom && opens(constant, field).isEmpty()
                    || isBack(constant, field)
                    || input.isLeaving() || !tried(constant, field)) {
                continue;
            }
            if (opens(constant, field).isEmpty()) return Optional.of(Shape.ACTIVITY);
            opened = true;
        }
        return opened ? Optional.of(Shape.MENU) : Optional.empty();
    }

    /**
     * Whether {@code constant} can be reached now: the best of its ways in, each as bad as its input (one that
     * comes and goes, one locked) and the screen it is on. The first screen and a popup are always there.
     */
    public Presence presence(String constant) {
        return presences().getOrDefault(constant, Presence.LOCKED);
    }

    /**
     * Every screen's presence, reached from the first screens and popups outward through ways in, each as bad as its
     * input: a way on its own is as good as the screen it follows.
     */
    private Map<String, Presence> presences() {
        Map<String, Presence> known = presences;
        if (known != null) return known;
        Set<String> sources = new LinkedHashSet<>();
        screens.forEach((c, screen) -> {
            if (screen.isPopup() || screen.ways().isEmpty()) sources.add(c);
        });
        return presences = Map.copyOf(mapGraph().presences(sources, edge -> of(edge.via())));
    }

    private static Presence of(Input input) {
        if (input == null) return Presence.ALWAYS;
        return input.locked() != null ? Presence.LOCKED : input.isOccasional() ? Presence.SOMETIMES : Presence.ALWAYS;
    }

    /**
     * Every edge: each way in, then each way back to the screen a screen was made known from. A way on its own is an
     * edge with no input, and its way back skips what it followed: the game never shows a loading screen or a
     * transition again, so Battle after Entering battle goes back to Home, which opened the transition, and Home after
     * Loading has none.
     */
    public List<Edge> edges() {
        List<Edge> edges = new ArrayList<>();
        screens.forEach((c, screen) -> edges.addAll(waysInto(c, screen)));
        Map<String, Set<String>> escapes = escapes(edges);
        screens.forEach((c, screen) -> {
            // A tab is left as the screen it is in is: its way back is that screen's.
            if (screen.isPopup() || screen.isTab()) return;
            backTo(c).filter(p -> !backLeadsElsewhere(c, escapes.getOrDefault(c, Set.of()), p))
                    .ifPresent(p -> edges.add(back(c, p)));
        });
        // A tab shows the screen it is in, so that screen's ways out leave from each of its tabs too: a sibling tab's
        // button is pressed from where the game is.
        List<Edge> own = List.copyOf(edges);
        for (String c : screens.keySet()) {
            Set<String> seen = new HashSet<>();
            for (Optional<String> up = tabParent(c); up.isPresent() && seen.add(up.get()); up = tabParent(up.get())) {
                String in = up.get();
                for (Edge e : own) {
                    if (!e.from().equals(in) || e.onItsOwn() || e.to().equals(c)) continue;
                    Edge copy = new Edge(c, e.to(), e.input(), e.via(), e.back(), e.pick(), e.state(), e.when());
                    // A tab with its screen's group leaves by the group's inputs already, and never by its own
                    // selected tab.
                    if (!edges.contains(copy) && (e.input() == null || !selects(c, e.input()))) edges.add(copy);
                }
            }
        }
        return edges;
    }

    /** Every screen's ways in as edges, in declared order: {@link #edges} without the ways back and the tabs' copies. */
    List<Edge> ways() {
        List<Edge> ways = new ArrayList<>();
        screens.forEach((c, screen) -> ways.addAll(waysInto(c, screen)));
        return ways;
    }

    /**
     * The ways {@code constant} says it is reached through a way back, a screen's own or a group's: none is a way in,
     * since the back of the screen it closes says where it lands ({@link Setup#backTo}).
     */
    public List<InputName> backWaysInto(String constant) {
        return screen(constant).map(s -> s.ways().stream().filter(this::throughBack)
                .flatMap(w -> nameOf(w.via()).stream()).toList()).orElse(List.of());
    }

    /**
     * Whether {@code way} goes through a way back: its screen's own back, or its group's. A popup's or a tab's is
     * not: its close may open another page (Quit?'s yes, Title), and {@link Setup#backTo} says nothing for them.
     */
    public boolean throughBack(Way way) {
        if (way.isOnItsOwn() || way.via() == null) return false;
        Optional<PartKey.OfGroup> group = groupKey(way.via());
        if (group.isPresent()) {
            MapGroup of = groups.get(group.get().constant());
            return groupKey(of.setup().back()).filter(group.get()::equals).isPresent();
        }
        return nameOf(way.via()).filter(via -> isBack(via.screen(), via.field()))
                .filter(via -> screen(via.screen()).filter(MapScreen::isPopup).isEmpty()
                        && tabParent(via.screen()).isEmpty()).isPresent();
    }

    /** {@code screen}'s ways in, those through a way back left out ({@link #throughBack}). */
    private List<Way> waysIn(MapScreen screen) {
        return screen.ways().stream().filter(way -> !throughBack(way)).toList();
    }

    /** {@code screen}'s ways in, {@code constant} the screen: one on its own an edge with no input. */
    private List<Edge> waysInto(String constant, MapScreen screen) {
        List<Edge> ways = new ArrayList<>();
        // A back lands where the screen it closes says, never where a screen claims it leads.
        for (Way way : waysIn(screen)) {
            if (way.isOnItsOwn()) {
                onScreen(way).ifPresent(after -> ways.add(new Edge(after, constant, null, null, false, null, null,
                        way.when())));
                continue;
            }
            Optional<PartKey.OfGroup> group = groupKey(way.via());
            if (group.isPresent()) {
                // A group's input leaves from every screen with the group, but the one it opens and one whose
                // selected tab it is: the game is there already.
                PartKey.OfGroup key = group.get();
                Input input = groups.get(key.constant()).inputs().get(key.field());
                screens.forEach((c, from) -> {
                    if (c.equals(constant) || !from.hasGroup(key.constant()) || selects(c, key)) return;
                    ways.add(new Edge(c, constant, key, input, false, way.pick(), way.state(), way.when()));
                });
                continue;
            }
            nameOf(way.via()).ifPresent(via -> ways.add(new Edge(via.screen(), constant, PartKey.own(via.field()),
                    input(via.screen(), via.field()).orElseThrow(), false, way.pick(), way.state(), way.when())));
        }
        return ways;
    }

    /**
     * The page each screen's Escape always opens, by its {@code ways}: on Android, Escape is the platform's own Back.
     * A way open only at times, or into a popup over the page (a Quit? dialog), says nothing of where Back leads.
     */
    private Map<String, Set<String>> escapes(List<Edge> ways) {
        Map<String, Set<String>> escapes = new HashMap<>();
        for (Edge way : ways) {
            if (!(way.via() instanceof Hotkey key) || key.key() != Key.ESCAPE) continue;
            if (way.when() != null || way.state() != null || way.pick() != null) continue;
            if (screen(way.to()).map(MapScreen::isPopup).orElse(true)) continue;
            escapes.computeIfAbsent(way.from(), from -> new LinkedHashSet<>()).add(way.to());
        }
        return escapes;
    }

    /**
     * Whether {@code screen}'s default way back, the platform's own Back where the game has no close button, is known
     * to lead elsewhere than {@code to}: its Escape opens another screen (Back on Google services shows Account added,
     * 2026-12-07). A walk then has no way back there, rather than one that goes round.
     */
    private boolean backLeadsElsewhere(String constant, Set<String> escapeLeadsTo, String to) {
        return wayBack(constant) == null && close == null && !escapeLeadsTo.isEmpty() && !escapeLeadsTo.contains(to);
    }

    /**
     * The screen {@code constant}'s {@link Setup#backTo} names; empty when its way back lands on its opener, and for a
     * popup or tab, whose close shows what it covered.
     */
    public Optional<String> backLandsOn(String constant) {
        return screen(constant).filter(s -> !s.isPopup() && tabParent(constant).isEmpty())
                .map(s -> s.setup().backTo()).flatMap(this::constantOf).filter(c -> !c.equals(constant));
    }

    /**
     * Where {@code constant}'s way back leads: the screen its {@link Setup#backTo} names, else its parent, past each
     * screen it followed on its own.
     */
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

    /**
     * The way back from {@code constant} to {@code to}: its {@code back}, by its part when it is one it shows; another
     * screen's input by that input alone; no input for the default, or for a reference to nothing of the map.
     */
    private Edge back(String constant, String to) {
        Input back = wayBack(constant);
        Optional<PartKey> key = keyOn(constant, back);
        if (key.isPresent()) return new Edge(constant, to, key.get(), input(constant, key.get()).orElseThrow(), true);
        return nameOf(back).flatMap(this::input).map(input -> new Edge(constant, to, null, input, true))
                .orElseGet(() -> new Edge(constant, to, null, BotConstants.inputName(back) == null ? back : null,
                        true));
    }

    /** {@code constant}'s way out as a walk does it, leading nowhere in particular: a popup's close. */
    public Optional<Edge> backOf(String constant) {
        return screen(constant).map(s -> back(constant, null));
    }

    /** What a screen not measured is taken to need to show once its way in is done, to plan a path by. */
    static final long TAKES_MS = 1_000;
    /** What each step costs on top of its screen's time: the press itself, and the look that sees it arrived. */
    static final long STEP_COST_MS = 300;

    /** How long {@code constant} takes to show once its way in is done ({@link Setup#takes}); empty while not measured. */
    public Optional<Duration> takes(String constant) {
        return screen(constant).map(s -> s.setup().takes());
    }

    /**
     * What taking {@code edge} costs, in ms: the time the screen it reaches {@link #takes takes} (else
     * {@link #TAKES_MS}) and {@link #STEP_COST_MS}; a way on its own, the time the screen it leaves {@link #loadMs loads
     * in}.
     */
    public long cost(Edge edge) {
        if (edge.onItsOwn()) return loadMs(edge.from());
        return takes(edge.to()).map(Duration::toMillis).orElse(TAKES_MS) + STEP_COST_MS;
    }

    /**
     * The quickest edges {@code usable} allows from {@code from} to {@code to}, by each edge's {@link #cost}; empty
     * when none leads there. Of paths that cost the same, the one of fewest edges, then the one whose edges come first
     * in map order, step by step (2026-10-22). A way back follows no way in from a screen other than the one it leads
     * to.
     */
    public Optional<List<Edge>> pathTo(String from, String to, Predicate<Edge> usable) {
        return mapGraph().pathTo(from, to, usable);
    }

    /** What the quickest path from {@code from} costs to each screen it reaches, by {@link #cost}; itself at 0. */
    public Map<String, Long> costsFrom(String from) {
        return mapGraph().costsFrom(from, edge -> true);
    }

    /**
     * The screens a run reaches from the {@link #home} and cannot come back from: no way leads home from them. Never a
     * popup, nor a screen the game leaves on its own; empty for a map with no home.
     */
    public List<String> traps() {
        return home().map(h -> mapGraph().traps(h)).orElse(List.of());
    }

    /** The map's search graph, built on first use; the map never changes, so neither does it. */
    private MapGraph mapGraph() {
        MapGraph built = mapGraph;
        if (built == null) mapGraph = built = MapGraph.of(this);
        return built;
    }

    /**
     * What Discovery still owes, one line each as {@code Campaign: untried claim}: a marker, the inputs left to try, a
     * screen with none cut, the ones that come and go never seen, and what each screen says it {@link Setup#owes}. A
     * marker the screen says why it has none ({@code marker — <why>}) is owed no more: Discovery can end without it,
     * and a walk takes that screen as reached once its way in is done.
     */
    public List<String> owed() {
        List<String> owed = new ArrayList<>();
        for (String c : screens.keySet()) {
            String name = shown(c);
            if (!screens.get(c).hasMarker() && !markerExplained(screens.get(c))) owed.add(name + ": marker");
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
            for (String what : screens.get(c).owes()) if (!markerWithReason(what)) owed.add(name + ": " + what);
        }
        return owed;
    }

    /**
     * The pictures {@code constant} names, each once by its id, in the order they are met: its markers and absent
     * pictures, each look's markers, each input's pictures (a button's looks and lock, a strip's members), its way
     * back's. Manage Pictures groups the bot's pictures by them.
     */
    public List<String> pictures(String constant) {
        MapScreen screen = screens.get(constant);
        if (screen == null) return List.of();
        Set<String> ids = new LinkedHashSet<>();
        for (ImageTemplate p : Markers.of(screen).pictures()) ids.add(p.id());
        for (ScreenVariant look : screen.variants()) {
            for (ImageTemplate p : Markers.of(look).pictures()) ids.add(p.id());
        }
        List<Input> named = new ArrayList<>(screen.inputs().values());
        if (screen.back() != null && BotConstants.inputName(screen.back()) == null) named.add(screen.back());
        for (Input input : named) ids.addAll(pictureIds(input));
        // The pictures its areas are measured from: words it is told by, its readouts.
        for (Caption text : screen.texts()) {
            // Read nowhere, or in a box of the frame: measured from no picture.
            if (text.in() != null && !text.in().isOfFrame()) ids.add(text.in().anchor().id());
        }
        for (Readout readout : screen.readouts().values()) {
            // An element's is measured from none, a frame's box from the frame.
            if (readout.area() != null && !readout.area().isOfFrame()) ids.add(readout.area().anchor().id());
            if (readout.picture() != null) ids.add(readout.picture().id()); // its fields are measured from it too
        }
        return List.copyOf(ids);
    }

    /**
     * The pictures {@code constant}'s shot draws: its own ({@link #pictures}), then its groups' parts', each input's
     * pictures and each readout's anchor; what the board finds its boxes by.
     */
    public List<String> shownPictures(String constant) {
        MapScreen screen = screens.get(constant);
        if (screen == null) return List.of();
        Set<String> ids = new LinkedHashSet<>(pictures(constant));
        for (ScreenPart part : screen.groupParts().values()) {
            switch (part) {
                case Input input -> ids.addAll(pictureIds(input));
                case Readout readout -> {
                    if (readout.area() != null && !readout.area().isOfFrame()) ids.add(readout.area().anchor().id());
                    if (readout.picture() != null) ids.add(readout.picture().id());
                }
                case Mark ignored -> { }
            }
        }
        return List.copyOf(ids);
    }

    /**
     * The ids of the pictures {@code input} acts on or is told by: a button's looks and the picture it is dragged
     * onto, a strip's members, a lock.
     */
    public static List<String> pictureIds(Input input) {
        List<String> ids = new ArrayList<>();
        if (Input.buttonOf(input) instanceof Button button) {
            for (Look look : button.allLooks()) ids.add(look.picture().id());
        }
        if (Input.buttonOf(input) instanceof Button button && button.isDrag() && button.drag().onto() != null) {
            ids.add(button.drag().onto().id());
        }
        // A box of the frame is measured from no picture.
        if (Input.buttonOf(input) instanceof Button button && button.isDrag() && button.drag().into() != null
                && !button.drag().into().isOfFrame()) {
            ids.add(button.drag().into().anchor().id());
        }
        if (Input.buttonOf(input) instanceof Button text && text.by() instanceof Finder.Words(Caption caption)
                && caption.in() != null && !caption.in().isOfFrame()) {
            ids.add(caption.in().anchor().id());
        }
        if (input instanceof Strip strip) for (ImageTemplate member : strip.members()) ids.add(member.id());
        if (input instanceof Tree tree) for (ImageTemplate member : tree.members()) ids.add(member.id());
        if (input instanceof Scrolling area && !area.box().isOfFrame()) ids.add(area.box().anchor().id());
        if (input instanceof Scrolling area) for (ImageTemplate member : area.members()) ids.add(member.id());
        if (input.locked() != null) ids.add(input.locked().id());
        return ids;
    }

    /**
     * {@code screen} with the picture {@code id} taken out: one of its markers, marks or absent pictures or a look's, a button
     * clicking it (its field gone), a button's look or drop, a strip's member, a lock, its way back. Its ways in are
     * kept: a screen is not cut off by a picture going.
     */
    public static MapScreen without(MapScreen screen, String id) {
        // The fields that go with the picture: a look naming one names it no more.
        Set<String> gone = new HashSet<>();
        screen.inputs().forEach((field, input) -> {
            if (input instanceof Button button && is(button.picture(), id)) gone.add(field);
        });
        MapScreen now = screen.setup(s -> {
            Setup kept = s;
            // A way back of the picture's, or one naming a field that goes with it: the default one, then.
            if (kept.back() instanceof Button back && (is(back.picture(), id) || named(back, gone))) {
                kept = kept.back(null);
            }
            List<ScreenVariant> looks = new ArrayList<>();
            for (ScreenVariant look : kept.variants()) {
                // A look told by the picture alone goes with it: one with no marker left would match every frame.
                if (!look.markers().isEmpty() && butPicture(look.markers(), id).isEmpty()) continue;
                looks.add(look.markers(butPicture(look.markers(), id)).absent(butPicture(look.absent(), id))
                        .inputs(look.inputs().stream().filter(i -> !(i instanceof Button b && is(b.picture(), id))
                                && !named(i, gone)).toList()));
            }
            return kept.variants(looks);
        });
        for (Map.Entry<String, Input> e : screen.inputs().entrySet()) {
            Input input = e.getValue();
            if (gone.contains(e.getKey())) {
                now = now.withoutInput(e.getKey());
                continue;
            }
            Input kept = input;
            if (kept instanceof Button button) {
                kept = button.looks(button.looks().stream().filter(v -> !is(v.picture(), id)).toList());
                // A drag onto the picture going is pressed again.
                if (button.isDrag() && is(button.drag().onto(), id)) kept = ((Button) kept).drag(null);
            }
            if (kept instanceof Strip strip) kept = strip.members(butPicture(strip.members(), id));
            if (kept instanceof Tree tree) kept = tree.without(id);
            if (kept instanceof Scrolling area) kept = area.members(butPicture(area.members(), id));
            if (is(kept.locked(), id)) kept = kept.locked(null);
            if (kept instanceof Strip strip && strip.members().isEmpty()
                    || kept instanceof Tree tree && tree.nodes().isEmpty()) {
                now = now.withoutInput(e.getKey());
            }
            else if (!kept.equals(input)) now = now.withInput(e.getKey(), kept);
        }
        for (Map.Entry<String, Mark> e : screen.marks().entrySet()) {
            if (is(e.getValue().picture(), id)) now = now.withoutMark(e.getKey());
        }
        return now;
    }

    /** Whether {@code input} is a reference to one of {@code fields}. */
    private static boolean named(Input input, Set<String> fields) {
        InputName name = BotConstants.inputName(input);
        return name != null && fields.contains(name.field());
    }

    /** Whether a way into {@code constant} still clicks the picture {@code id}, by any look or lock: what keeps it. */
    public boolean enteredBy(String constant, String id) {
        return screen(constant).stream().flatMap(s -> s.ways().stream())
                .map(way -> nameOf(way.via()).flatMap(this::input).orElse(way.via()))
                .anyMatch(via -> via != null && pictureIds(via).contains(id));
    }

    /** {@code pictures} but the one whose id is {@code id}. */
    private static List<ImageTemplate> butPicture(List<ImageTemplate> pictures, String id) {
        return pictures.stream().filter(p -> !is(p, id)).toList();
    }

    private static boolean is(ImageTemplate picture, String id) {
        return picture != null && picture.id().equals(id);
    }

    /** {@code constant}'s fields, in the order its class declares them. */
    public List<String> fields(String constant) {
        MapScreen screen = screens.get(constant);
        return screen == null ? List.of() : List.copyOf(screen.inputs().keySet());
    }

    /**
     * Every input a run exploring on its own cannot judge: its verdict, with its strip's or tree's, is
     * {@link Verdict.None}. An input only read ({@link Input#isInfo}) is never pressed, so it needs none.
     */
    public List<InputName> untagged() {
        List<InputName> untagged = new ArrayList<>();
        for (Map.Entry<String, MapScreen> screen : screens.entrySet()) {
            for (String field : screen.getValue().inputs().keySet()) {
                Input input = screen.getValue().effective(field).orElseThrow();
                // A strip, a tree or an area is scrolled, never pressed: its members or parts are judged.
                if (input instanceof Strip || input instanceof Tree || input instanceof Scrolling) continue;
                if (!input.isInfo() && input.verdict() instanceof Verdict.None) {
                    untagged.add(new InputName(screen.getKey(), field));
                }
            }
        }
        // A group's input is judged once, by its group, for every screen showing it.
        groups.forEach((group, its) -> its.inputs().forEach((field, input) -> {
            if (input instanceof Strip || input instanceof Tree || input instanceof Scrolling) return;
            if (!input.isInfo() && input.verdict() instanceof Verdict.None) untagged.add(new InputName(group, field));
        }));
        return untagged;
    }

    private boolean comesAndGoes(String constant, String field) {
        return input(constant, field).filter(Input::isOccasional).isPresent();
    }
}
