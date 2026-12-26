// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Pick;
import com.botmaker.sdk.api.screens.Reached;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/**
 * The bot's screen map as the editor reads it (2026-12-14, plan {@code 2026-12-14-tools-read-expr-parts.md} phase 1):
 * which screens and groups there are, each one's parts, its ways in and its way out, read off the {@link Expr}s the bot
 * wrote ({@link MapShapes#read}), never evaluated. A run walks its own {@code ScreenGraph} of real screens; an editor
 * reads this one, so a way written by a lambda or a method of the bot is a part like any other.
 *
 * @param screens the screens by constant, {@code HOME}, in the order the bot declares them
 * @param groups  the groups by constant, {@code NAV_BAR}, in the order the bot declares them
 */
public record MapShape(Map<String, ScreenShape> screens, Map<String, GroupShape> groups) {

    public MapShape {
        screens = Collections.unmodifiableMap(new LinkedHashMap<>(screens));
        groups = Collections.unmodifiableMap(new LinkedHashMap<>(groups));
    }

    /** No screen and no group: a bot whose map the host cannot read. */
    public static final MapShape EMPTY = new MapShape(Map.of(), Map.of());

    /** Screen {@code constant}; empty when the bot declares none of that name. */
    public Optional<ScreenShape> screen(String constant) {
        return Optional.ofNullable(screens.get(constant));
    }

    /** The first screen marked {@code ready()}, a popup never: what the game's setup ends on; empty when none is. */
    public Optional<String> ready() {
        return screens.values().stream().filter(screen -> screen.ready() && !screen.overlay())
                .map(ScreenShape::constant).findFirst();
    }

    /** The screens showing group {@code group}, in the map's order. */
    public List<String> showing(String group) {
        return screens.values().stream().filter(screen -> screen.groups().contains(group))
                .map(ScreenShape::constant).toList();
    }

    /**
     * The screens {@code way} leads from: the screen its input is on or the one it follows, else every screen showing
     * its input's group; none for an input the bot builds in place.
     */
    public List<String> from(WayIn way) {
        Optional<String> screen = way.from();
        if (screen.isPresent()) return List.of(screen.get());
        return way.via().flatMap(input -> input.part().group()).map(this::showing).orElse(List.of());
    }

    /**
     * One way into a screen, as its setup writes it: {@code from(HOME.market)}, {@code after(LOADING)}, a
     * {@code fromWay(…)} or one of {@code alsoFrom(…)}, with the pick, looks and condition its calls give it.
     *
     * @param via     the input it goes through; empty for a way on its own, or an input the bot builds in place
     * @param after   the screen it follows by itself, with no input; empty for a way through an input
     * @param written the way as one expression, {@code Way.of(HOME.market).when(Bot::eventOn)}
     */
    public record WayIn(Optional<InputAt> via, Optional<String> after, Expr<Way> written) {

        /** The screen it leads from, when one says it: its input's screen, or the screen it follows. */
        public Optional<String> from() {
            return via.flatMap(InputAt::screen).or(() -> after);
        }

        /** Whether it has no input: the screen follows {@link #after} by itself. */
        public boolean onItsOwn() {
            return after.isPresent();
        }

        /** The method answering whether it leads here now, as written ({@code Bot::eventOn}, a lambda); empty for always. */
        public Optional<Expr<BooleanSupplier>> when() {
            return written.arg(SetupExprs.WAY_WHEN);
        }

        /** The look its button must have, {@code .whenLooks(ButtonState.BADGE)}; empty for any. */
        public Optional<ButtonState> looks() {
            return written.arg(SetupExprs.WAY_LOOKS).flatMap(SdkExprs::value);
        }

        /** The copy it presses, {@code .pick(Pick.of(…))}; empty for none. */
        public Optional<Pick> pick() {
            return written.arg(SetupExprs.WAY_PICK).flatMap(SdkExprs::value);
        }

        /** The input it presses as written, a field's or one built in place; empty for a way on its own. */
        public Optional<Expr<Input>> input() {
            return written.arg(SetupExprs.WAY_OF).map(input -> input.as(Input.class));
        }
    }

    /**
     * A screen of the map.
     *
     * @param constant its constant, {@code HOME}
     * @param setup    its setup as written; empty when the host reads none
     * @param parts    its own fields, then the parts of each group it shows, by {@link PartKey}
     * @param groups   the groups it shows, {@code .has(List.of(NAV_BAR))}, in order
     * @param ways     its ways in, {@code from} or {@code after} first, then {@code alsoFrom}'s
     * @param back     the input that leaves it, its own or a group's; empty when none is written
     * @param backTo   the screen its way out lands on; empty for the screen that opened it
     * @param panelOf  the screen it is a panel of; empty for a screen of its own
     * @param selected the tab of one of its groups that is selected on it, {@code .selected(NAV_BAR.home)}; empty for
     *                 none
     * @param resends  the input {@code .resends(Resend.of(input, …))} presses again, its own or a group's; empty for none
     * @param looks    its looks, {@code .variants(List.of(ScreenVariant.named("Halloween")…))}, in order
     */
    public record ScreenShape(String constant, Optional<Expr<Setup>> setup, Map<PartKey, Expr<?>> parts,
                              List<String> groups, List<WayIn> ways, Optional<InputAt> back, Optional<String> backTo,
                              Optional<String> panelOf, Optional<InputAt> selected, Optional<InputAt> resends,
                              List<ScreenLook> looks) {

        public ScreenShape {
            looks = List.copyOf(looks);
            parts = Collections.unmodifiableMap(new LinkedHashMap<>(parts));
            groups = List.copyOf(groups);
            ways = List.copyOf(ways);
        }

        /**
         * Whether it is an overlay: {@code overlay()}, or its old word {@code popup()}, the last of the calls that
         * change a screen's kind, as {@code Setup} applies them ({@code notStart()} leaves an overlay one).
         */
        public boolean overlay() {
            List<Ref> changes = List.of(SetupExprs.OVERLAY, SetupExprs.POPUP, SetupExprs.NOT_OVERLAY,
                    SetupExprs.NOT_POPUP, SetupExprs.START, SetupExprs.TAB, SetupExprs.NOT_TAB, SetupExprs.PANEL_OF);
            return kindIs(SetupExprs.OVERLAY, changes) || kindIs(SetupExprs.POPUP, changes);
        }

        /** Whether it is the screen the game opens on: {@code start()} the last of the calls that change its kind. */
        public boolean start() {
            return kindIs(SetupExprs.START, List.of(SetupExprs.START, SetupExprs.NOT_START, SetupExprs.OVERLAY,
                    SetupExprs.POPUP, SetupExprs.TAB, SetupExprs.NOT_TAB, SetupExprs.PANEL_OF));
        }

        /**
         * Whether it is a panel of another screen: {@code panelOf(…)} with no {@code overlay()} or {@code start()} after
         * it, which a later {@code notOverlay()} or {@code notStart()} makes a screen of the tree, never a panel again.
         */
        public boolean panel() {
            return panelOf.isPresent() && kindIs(SetupExprs.PANEL_OF, List.of(SetupExprs.PANEL_OF, SetupExprs.OVERLAY,
                    SetupExprs.POPUP, SetupExprs.START));
        }

        private boolean kindIs(Ref kind, List<Ref> changes) {
            return setup.flatMap(s -> s.last(changes)).filter(kind::equals).isPresent();
        }

        /**
         * The way it was made known by, {@code from}, {@code after} or {@code fromWay}; empty for a screen reached by
         * none of them, {@code alsoFrom}'s alone.
         */
        public Optional<WayIn> from() {
            boolean said = setup.filter(s -> s.has(SetupExprs.FROM) || s.has(SetupExprs.AFTER)
                    || s.has(SetupExprs.FROM_WAY)).isPresent();
            return said && !ways.isEmpty() ? Optional.of(ways.getFirst()) : Optional.empty();
        }

        /** Whether its setup calls {@code allCut()}: every input it shows is in the map. */
        public boolean allCut() {
            return setup.map(s -> s.has(Setup::allCut)).orElse(false);
        }

        /** Whether it is a tab: {@code tab()} written after any {@code notTab()}, {@code overlay()} or {@code start()}. */
        public boolean tab() {
            return kindIs(SetupExprs.TAB, List.of(SetupExprs.TAB, SetupExprs.NOT_TAB, SetupExprs.OVERLAY,
                    SetupExprs.POPUP, SetupExprs.START));
        }

        /**
         * The name the game shows it by, {@code Setup.named("Market")} or a later {@code .name("Market")}; the constant
         * when its setup gives none, or a name that is no text of its own (a parameter).
         */
        public String shown() {
            return setup.flatMap(s -> s.arg(SetupExprs.NAME).<Expr<?>>map(name -> name)
                            .or(() -> s.arg(SetupExprs.NAMED)))
                    .flatMap(MapShape::text).filter(name -> !name.isBlank()).orElse(constant);
        }

        /** Its shot's path under the bot's resources, {@code .shot("screens/HOME.png")}; empty when it names none. */
        public Optional<String> shot() {
            return setup.flatMap(s -> s.arg(SetupExprs.SHOT)).flatMap(MapShape::text);
        }

        /** Where its card was moved to, {@code .at(new Point(…))}; empty for where the layout puts it. */
        public Optional<Point> at() {
            return setup.flatMap(s -> s.arg(SetupExprs.AT)).flatMap(SdkExprs::value);
        }

        /** How far automating it got, {@code .reached(Reached.SURVEYED)}; empty for nothing yet. */
        public Optional<Reached> reached() {
            return setup.flatMap(s -> s.arg(SetupExprs.REACHED)).flatMap(SdkExprs::value);
        }

        /** Its notes, {@code .notes("…")}; empty when it has none. */
        public Optional<String> notes() {
            return setup.flatMap(s -> s.arg(SetupExprs.NOTES)).flatMap(MapShape::text);
        }

        /** The plain value its setup's last {@code call} gives, {@code .takes(Duration.ofSeconds(3))}; empty for none. */
        public <A> Optional<A> said(Ref.Of2<Setup, A, Setup> call) {
            return setup.flatMap(s -> s.arg(call)).flatMap(SdkExprs::value);
        }

        /** Whether its setup calls {@code forcedUpdate()}: the game's forced update. */
        public boolean forcedUpdate() {
            return setup.map(s -> s.has(SetupExprs.FORCED_UPDATE)).orElse(false);
        }

        /**
         * Whether its setup calls {@code ready()} with no {@code notReady()} after: the screen a freshly installed
         * game is walked to.
         */
        public boolean ready() {
            return kindIs(SetupExprs.READY, List.of(SetupExprs.READY, SetupExprs.NOT_READY));
        }

        /**
         * Whether its own field {@code field} is a {@code kind}, an input or an action, told by the calls that build
         * it: false for a field it lacks or a group's part.
         */
        public boolean holds(String field, Class<?> kind) {
            return field != null && Optional.<Expr<?>>ofNullable(parts.get(PartKey.own(field)))
                    .map(part -> part.is(kind)).orElse(false);
        }

        /** A free field name for a new part called {@code words}, beside its own fields ({@link MapScreen#fieldFor}). */
        public String fieldFor(String words) {
            return MapScreen.fieldFor(words, field -> parts.containsKey(PartKey.own(field)));
        }

        /** Its own fields, in order, its groups' parts left out. */
        public Map<String, Expr<?>> own() {
            Map<String, Expr<?>> own = new LinkedHashMap<>();
            parts.forEach((key, part) -> {
                if (key.group().isEmpty()) own.put(key.field(), part);
            });
            return own;
        }

        /**
         * The ids of every picture it names, each once, in the order written: its setup's (its looks, a way back built
         * in place), then each of its own fields' (a button's picture and looks, a strip's members, an area's anchor).
         * Manage Pictures groups the bot's pictures by them; a group's parts name none of its screens'.
         */
        public List<String> pictures() {
            Set<String> ids = new LinkedHashSet<>();
            List<Expr<?>> named = new ArrayList<>();
            setup.ifPresent(named::add);
            named.addAll(own().values());
            for (Expr<?> part : named) {
                for (Expr<ImageTemplate> picture : MapShape.pictures(part)) id(picture).ifPresent(ids::add);
            }
            return List.copyOf(ids);
        }
    }

    /**
     * One look of a screen.
     *
     * @param written the look as the bot writes it, {@code ScreenVariant.named("Halloween").shot(…)}
     * @param inputs  the inputs only it shows, {@code .inputs(List.of(EVENT.pumpkin))}
     */
    public record ScreenLook(Expr<ScreenVariant> written, List<InputAt> inputs) {

        public ScreenLook {
            inputs = List.copyOf(inputs);
        }

        /** Its name, {@code Halloween}; {@code ""} when it is no text of its own. */
        public String name() {
            return written.arg(SetupExprs.LOOK_NAMED).flatMap(MapShape::text).orElse("");
        }

        /** Its shot's path under the bot's resources; empty when it names none. */
        public Optional<String> shot() {
            return written.arg(SetupExprs.LOOK_SHOT).flatMap(MapShape::text);
        }

        /** The condition it shows only while, as written; empty for none. */
        public Optional<Expr<BooleanSupplier>> when() {
            return written.arg(SetupExprs.VARIANT_WHEN);
        }

        /** The pictures that tell it, {@code .markers(List.of(Pictures.PUMPKIN))}; none when it names none. */
        public List<ImageTemplate> markers() {
            return written.arg(SetupExprs.LOOK_MARKERS).flatMap(SdkExprs::value).orElse(List.of());
        }

        /** The pictures it never shows, {@code .absent(…)}; none when it names none. */
        public List<ImageTemplate> absent() {
            return written.arg(SetupExprs.LOOK_ABSENT).flatMap(SdkExprs::value).orElse(List.of());
        }
    }

    /** The part {@code at} names, as written; empty when the map holds none. */
    public Optional<Expr<?>> part(InputAt at) {
        return at.screen().isPresent() ? screen(at.screen().get()).map(screen -> screen.parts().get(at.part()))
                : at.part().group().map(groups::get).map(group -> group.parts().get(at.part().field()));
    }

    /**
     * The id of the picture that stands for screen {@code constant} on a card, what {@code TemplateLibrary} files it
     * by, as the run weighs what tells it: the first of its marking buttons' pictures, {@code
     * Button.of(Pictures.BATTLE).marking()}, then of its own marks, {@code Mark.of(Pictures.LOGO)}, then of the
     * selected looks of the tab it is opened by or selects, and a button marking in several looks last. Empty when no
     * picture tells it.
     */
    public Optional<String> markerId(String constant) {
        ScreenShape screen = screens.get(constant);
        if (screen == null) return Optional.empty();
        List<ImageTemplate> shown = new ArrayList<>();
        List<ImageTemplate> either = new ArrayList<>();
        List<Expr<?>> parts = new ArrayList<>(screen.own().values());
        parts.sort(Comparator.comparing(part -> part.is(Mark.class)));
        for (Expr<?> part : parts) {
            if (part.is(Mark.class)) {
                PartLooks.marks(part.as(Mark.class)).ifPresent(shown::add);
            } else if (part.is(Button.class)) {
                List<ImageTemplate> pictures = PartLooks.marking(part.as(Button.class));
                (pictures.size() == 1 ? shown : either).addAll(pictures);
            }
        }
        // Its own way in alone: one of alsoFrom's opens it without being its tab.
        boolean opened = screen.tab() && screen.setup()
                .filter(setup -> setup.has(SetupExprs.FROM) || setup.has(SetupExprs.FROM_WAY)).isPresent();
        Optional<InputAt> opener = opened ? screen.ways().getFirst().via() : Optional.empty();
        Stream.concat(opener.stream(), screen.selected().stream()).flatMap(at -> part(at).stream())
                .filter(part -> part.is(Button.class)).map(part -> PartLooks.selected(part.as(Button.class)))
                .forEach(shown::addAll);
        return Stream.concat(shown.stream(), either.stream()).map(ImageTemplate::id).findFirst();
    }

    /** The name the game shows screen {@code constant} by; the constant itself for a screen the map lacks. */
    public String shown(String constant) {
        return screen(constant).map(ScreenShape::shown).orElse(constant);
    }

    /** The screen {@code typed} names, by constant or by the name the game shows, either case; empty for none. */
    public Optional<String> named(String typed) {
        if (typed == null || typed.isBlank()) return Optional.empty();
        String wanted = typed.strip();
        return screens.keySet().stream().filter(c -> c.equalsIgnoreCase(wanted)).findFirst()
                .or(() -> screens.keySet().stream().filter(c -> shown(c).equalsIgnoreCase(wanted)).findFirst());
    }

    /**
     * Every picture {@code part} names, in the order written: a button's, a strip's members, an area's anchor. None
     * when a part it names fails to evaluate: a part that will not read costs its pictures, never the window.
     */
    public static List<Expr<ImageTemplate>> pictures(Expr<?> part) {
        try {
            return part.all(ImageTemplate.class);
        } catch (RuntimeException unreadable) {
            return List.of();
        }
    }

    /** {@code picture}'s id, {@code Pictures.OK}'s file name; empty when it has no value here. */
    public static Optional<String> id(Expr<ImageTemplate> picture) {
        try {
            return Optional.ofNullable(picture.value()).map(ImageTemplate::id);
        } catch (Expr.Unreadable unread) {
            return Optional.empty();
        }
    }

    /** {@code expr}'s text when it is a string with a value here. */
    private static Optional<String> text(Expr<?> expr) {
        try {
            return expr.value() instanceof String text ? Optional.of(text) : Optional.empty();
        } catch (Expr.Unreadable unread) {
            return Optional.empty();
        }
    }

    /**
     * A group of the map.
     *
     * @param constant its constant, {@code NAV_BAR}
     * @param setup    its setup as written; empty when the host reads none
     * @param parts    its fields by name
     * @param back     its part that leaves every screen showing it and naming no way out of its own; empty for none
     */
    public record GroupShape(String constant, Optional<Expr<GroupSetup>> setup, Map<String, Expr<?>> parts,
                             Optional<String> back) {

        public GroupShape {
            parts = Collections.unmodifiableMap(new LinkedHashMap<>(parts));
        }

        /** The name the game shows it by, {@code GroupSetup.named("Nav bar")}; the constant when it gives none. */
        public String shown() {
            return setup.flatMap(s -> s.arg(SetupExprs.GROUP_NAMED)).flatMap(MapShape::text)
                    .filter(name -> !name.isBlank()).orElse(constant);
        }

        /** Its notes, {@code .notes("…")}; empty when it has none. */
        public Optional<String> notes() {
            return setup.flatMap(s -> s.arg(SetupExprs.GROUP_NOTES)).flatMap(MapShape::text);
        }
    }
}
