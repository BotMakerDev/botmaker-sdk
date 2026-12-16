// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Hotkey;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.pictures.ConditionWords;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.MapShape.InputAt;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.MapShape.WayIn;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * What 🗺 Screens draws of the map, decided apart from JavaFX: each screen's card (its state, progress and badges),
 * each edge, and each input's row in the side panel, by its field. Values, so a redraw happens only when one of them
 * changed.
 */
final class ScreenCards {

    /** How far Discovery got with a screen, the card's colour. */
    enum State {
        /** It owes its marker, or has nothing cut: red. */
        OWES,
        /** It has inputs left to press, or is not all cut: amber. */
        UNTRIED,
        /** {@link ScreenGraph#done Done}: all cut, no input left: green. */
        FINISHED
    }

    /** How an input stands, its row's colour. */
    enum RowState { TRIED, UNTRIED, UNSEEN, NEVER, LOCKED }

    /**
     * One screen's card.
     *
     * @param constant  its constant in {@code Screens}
     * @param name      the name the game shows
     * @param marker    its marker's picture, null until cut
     * @param state     how far Discovery got
     * @param said      the state in words: {@code 3 untried}, {@code owes its marker}
     * @param shape     {@code menu} or {@code activity} once finished, else empty
     * @param popup     whether it opens on its own
     * @param start     whether the game opens on it
     * @param panelOf   the name of the screen it is a panel of, null for a screen of its own
     * @param presence  whether it can be reached now
     * @param tried     its inputs tried
     * @param inputs    its inputs
     * @param stage     what its notes say it reached ({@code surveyed}), empty when nothing
     * @param at        where its card was moved to, null for where the layout puts it
     * @param shots     its shots by name
     */
    record Card(String constant, String name, String marker, State state, String said, String shape, boolean popup,
                boolean start, String panelOf, ScreenGraph.Presence presence, int tried, int inputs, String stage, Point at,
                Map<String, String> shots) {

        Card {
            shots = shots == null ? Map.of() : Map.copyOf(shots);
        }

        /** A card whose Java names no shot. */
        Card(String constant, String name, String marker, State state, String said, String shape, boolean popup,
             boolean start, String panelOf, ScreenGraph.Presence presence, int tried, int inputs, String stage, Point at) {
            this(constant, name, marker, state, said, shape, popup, start, panelOf, presence, tried, inputs, stage, at,
                    Map.of());
        }

        /** Whether it shows only at times, or is locked: drawn dashed. */
        boolean conditional() {
            return presence != ScreenGraph.Presence.ALWAYS;
        }

        /** This card moved to {@code at}, null for where the layout puts it. */
        Card withAt(Point at) {
            return new Card(constant, name, marker, state, said, shape, popup, start, panelOf, presence, tried, inputs,
                    stage, at, shots);
        }

        /**
         * The shot its Java names for {@code look}, a path in the bot's resources: that look's, else its own while the
         * look has none (blank or null: its own); null when it names none.
         */
        String shot(String look) {
            String own = shots.get("");
            return look == null || look.isBlank() ? own : shots.getOrDefault(look, own);
        }
    }

    /**
     * One edge: {@code via}, the field {@code field} of {@code from}, reaches {@code to}. The entrance (the screen's
     * {@code from}) is solid and places the cards; another way in and a way back are dashed.
     */
    record Link(String from, String to, String field, Via via, boolean entrance, boolean back, String when,
                String look) {

        /** How the link's input reads; a way back with none of its own reads as the default one. */
        String label() {
            if (field != null) return field;
            if (!back && via == null) return "on its own, once " + from + " is done loading";
            return via == null ? "the default way back (the usual close button)" : via.label();
        }
    }

    /**
     * The input a link goes through, as its arrow shows it: how it reads ({@code key ESCAPE}, {@code market}) and the
     * picture it acts on, null for a key.
     */
    record Via(String label, String picture) {

        static Via of(Input input) {
            return input == null ? null : new Via(input.label(), ScreenCards.picture(input));
        }

        /** {@code part} as written: its first picture's id, else what it is ({@code key ESCAPE}); null for none. */
        static Via of(Optional<Expr<?>> part) {
            if (part.isEmpty()) return null;
            Expr<?> written = part.get();
            Optional<String> picture = MapShape.pictures(written).stream().findFirst().flatMap(p -> MapShape.id(p));
            // A key's words from its key alone, a plain value: the input itself is never evaluated.
            Optional<Key> key = written.is(Hotkey.class)
                    ? written.as(Hotkey.class).arg(HOTKEY_OF).flatMap(k -> SdkExprs.value(k.as(Key.class)))
                    : Optional.empty();
            String label = picture.or(() -> key.map(k -> Hotkey.of(k).label())).or(written::label).orElse("?");
            return new Via(label, picture.orElse(null));
        }
    }

    private static final Ref.Of1<Key, Hotkey> HOTKEY_OF = Hotkey::of;

    /** One of a card's pills: its words and its style class ({@code screen-pill-untried}). */
    record Pill(String text, String style) {}

    /**
     * One input in the side panel.
     *
     * @param field   its field on the screen's class, or its group's and its field ({@code NAV_BAR.home}): the name
     *                its boxes are found by; never read back as a part, {@code key} is
     * @param input   the input as the map holds it
     * @param label   how it reads: its field, {@code beerBuy}
     * @param picture its picture's id (a strip's first member's), null for a key
     * @param state   how it stands
     * @param result  what it did, in words: {@code → Campaign}, {@code in place}, {@code never: spends gems}
     * @param kind    what it is for, lower case; empty when not named
     * @param look    the screen's look only it is on ({@code Halloween}); empty for one on every look
     * @param when    the method saying when it is there, {@code Firestone::eventOn}; empty for none
     * @param looks   each look of its button, the usual one first, with where it leads in that look: one entry for
     *                a button with one look
     * @param traits  what its class form says beyond that: {@code repeated} for a button shown more than once, a
     *                strip's scroll ({@code wheel -5, step 120px, settles in 400 ms}); empty for none
     * @param key     the part it is: the screen's own field or a group's part
     */
    record Row(String field, Input input, String label, String picture, RowState state, String result, String kind,
               String look, String when, List<ButtonLook> looks, String traits, PartKey key) {}

    /**
     * One look of an input's button as the side panel steps through it: its picture, what it means, and where it
     * leads while it looks so; {@code leads} empty when the ways do not tell the looks apart.
     */
    record ButtonLook(String picture, ButtonState state, String leads) {}

    /**
     * One strip of a screen as its shot draws it: every member's picture in the strip's order, over the place the
     * members were cut in, scrolled by the wheel; a member that comes and goes is drawn dimmed.
     *
     * @param place   the members' places joined, in the game's frame
     * @param down    whether the strip runs down (a column), not across
     * @param members each member's row, in the strip's order
     */
    record Strip(Rect place, boolean down, List<Row> members) {

        /** Whether {@code row} is drawn in this strip, so the shot boxes it nowhere else. */
        boolean has(Row row) {
            return members.stream().anyMatch(m -> m.picture() != null && m.picture().equals(row.picture()));
        }
    }

    private ScreenCards() {}

    /**
     * {@code constant}'s strips as its shot draws them, from {@code rows} ({@link #rows}); a strip none of whose
     * members has a place it was cut at is not drawn.
     */
    static List<Strip> strips(ScreenGraph graph, String constant, List<Row> rows) {
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return List.of();
        List<Strip> strips = new ArrayList<>();
        for (com.botmaker.sdk.api.screens.Strip strip : screen.strips().values()) {
            Rect place = null;
            List<Row> members = new ArrayList<>();
            for (ImageTemplate member : strip.members()) {
                rows.stream().filter(r -> r.input() instanceof Button && member.id().equals(r.picture())).findFirst()
                        .ifPresent(members::add);
                Rect at = member.place();
                if (at != null) place = place == null ? at : union(place, at);
            }
            if (place != null && !members.isEmpty()) {
                strips.add(new Strip(place, place.height() >= place.width(), List.copyOf(members)));
            }
        }
        return strips;
    }

    private static Rect union(Rect a, Rect b) {
        int left = Math.min(a.x(), b.x());
        int top = Math.min(a.y(), b.y());
        return new Rect(left, top, Math.max(a.x() + a.width(), b.x() + b.width()) - left,
                Math.max(a.y() + a.height(), b.y() + b.height()) - top);
    }

    /** Every screen's card, in the order the bot declares them; {@code stages} by constant. */
    static List<Card> cards(ScreenGraph graph, Map<String, String> stages) {
        List<Card> cards = new ArrayList<>();
        for (String constant : graph.screens().keySet()) {
            cards.add(card(graph, constant, stages.getOrDefault(constant, "")));
        }
        return cards;
    }

    static Card card(ScreenGraph graph, String constant, String stage) {
        MapScreen screen = graph.screens().get(constant);
        List<String> fields = graph.fields(constant);
        int tried = (int) fields.stream().filter(f -> graph.tried(constant, f)).count();
        // What the run reads too: the inputs left (untried or failed), and done (all cut, none left).
        int left = graph.left(constant).size();
        Standing standing = Standing.of(screen.hasMarker(), () -> graph.noneCut(constant), left,
                () -> graph.done(constant), graph.unseen(constant).size());
        String shape = standing.state() == State.FINISHED
                ? graph.shape(constant).map(s -> s.name().toLowerCase(Locale.ROOT)).orElse("") : "";
        return new Card(constant, graph.shown(constant), screen.firstMarkerId(), standing.state(),
                standing.said(), shape, screen.isPopup(), screen.isStart(),
                graph.panelOf(constant).map(graph::shown).orElse(null), graph.presence(constant), tried, fields.size(),
                stage == null ? "" : stage, screen.at(), shots(screen));
    }

    /** Every screen's card off the bot's Java as written, in the order the bot declares them; {@code stages} by constant. */
    static List<Card> cards(MapRules rules, Map<String, String> stages) {
        List<Card> cards = new ArrayList<>();
        for (String constant : rules.map().screens().keySet()) {
            cards.add(card(rules, constant, stages.getOrDefault(constant, "")));
        }
        return cards;
    }

    /** {@code constant}'s card off the bot's Java as written: nothing in it evaluated but plain values. */
    static Card card(MapRules rules, String constant, String stage) {
        ScreenShape screen = rules.map().screen(constant).orElseThrow();
        List<String> fields = rules.fields(constant);
        int tried = (int) fields.stream().filter(f -> rules.tried(constant, PartKey.own(f))).count();
        Optional<String> marker = rules.map().markerId(constant);
        Standing standing = Standing.of(marker.isPresent(), () -> rules.noneCut(constant),
                rules.left(constant).size(), () -> rules.done(constant), rules.unseen(constant).size());
        String shape = standing.state() == State.FINISHED
                ? rules.shape(constant).map(s -> s.name().toLowerCase(Locale.ROOT)).orElse("") : "";
        Map<String, String> shots = new HashMap<>();
        screen.shot().ifPresent(shot -> shots.put("", shot));
        for (MapShape.ScreenLook look : screen.looks()) look.shot().ifPresent(shot -> shots.put(look.name(), shot));
        return new Card(constant, screen.shown(), marker.orElse(null), standing.state(), standing.said(), shape,
                screen.popup(), screen.start(), rules.panelOf(constant).map(c -> shown(rules, c)).orElse(null),
                rules.presence(constant), tried, fields.size(), stage == null ? "" : stage, screen.at().orElse(null),
                shots);
    }

    /** The name the game shows {@code constant} by; the constant for one the map lacks. */
    private static String shown(MapRules rules, String constant) {
        return rules.map().screen(constant).map(ScreenShape::shown).orElse(constant);
    }

    /** How far Discovery got with a screen, its card's colour and words, as the run reads it too. */
    private record Standing(State state, String said) {

        static Standing of(boolean marked, BooleanSupplier noneCut, int left, BooleanSupplier done, int unseen) {
            if (!marked) return new Standing(State.OWES, "owes its marker");
            if (noneCut.getAsBoolean()) return new Standing(State.OWES, "nothing cut");
            if (left > 0) return new Standing(State.UNTRIED, left + " left");
            if (!done.getAsBoolean()) return new Standing(State.UNTRIED, "not all cut");
            return new Standing(State.FINISHED, unseen > 0 ? "✓ done, " + unseen + " not seen" : "✓ done");
        }
    }

    /** The shots {@code screen}'s Java names, by look, its own under {@code ""}. */
    private static Map<String, String> shots(MapScreen screen) {
        Map<String, String> shots = new HashMap<>();
        if (screen.setup().shot() != null) shots.put("", screen.setup().shot());
        for (ScreenVariant look : screen.variants()) if (look.shot() != null) shots.put(look.name(), look.shot());
        return shots;
    }

    /**
     * {@code card}'s pills, as its card, the side panel, the constant view and read_map all say them: how far it got,
     * its shape, popup or start screen, whether it is reached only at times or is locked, and the stage its notes say
     * it reached.
     */
    static List<Pill> pills(Card card) {
        List<Pill> pills = new ArrayList<>();
        pills.add(new Pill(card.said(), "screen-pill-" + card.state().name().toLowerCase(Locale.ROOT)));
        if (!card.shape().isEmpty()) pills.add(new Pill(card.shape(), "screen-pill-plain"));
        if (card.popup()) pills.add(new Pill("popup", "screen-pill-plain"));
        if (card.start()) pills.add(new Pill("start screen", "screen-pill-plain"));
        if (card.panelOf() != null) pills.add(new Pill("panel of " + card.panelOf(), "screen-pill-plain"));
        if (card.conditional()) pills.add(new Pill(card.presence().name().toLowerCase(Locale.ROOT), "screen-pill-plain"));
        if (!card.stage().isEmpty()) pills.add(new Pill(card.stage(), "screen-pill-stage"));
        return pills;
    }

    /** Every edge, each entrance marked: the one the screen it reaches was made known by. */
    static List<Link> links(ScreenGraph graph) {
        List<Link> links = new ArrayList<>();
        Set<String> entered = new HashSet<>();
        for (ScreenGraph.Edge edge : graph.edges()) {
            MapScreen to = graph.screens().get(edge.to());
            Optional<InputName> tree = graph.nameOf(to.fromInput());
            // A screen that follows another on its own is entered by that edge, which has no input.
            boolean own = edge.onItsOwn() && graph.followsOnItsOwn(edge.to())
                    && graph.parent(edge.to()).filter(edge.from()::equals).isPresent();
            // A group's input is a way of the group's, edited there: its link names no field of the screen's.
            Optional<String> field = edge.field();
            boolean entrance = (own || !edge.back() && field.isPresent()
                    && tree.filter(n -> n.screen().equals(edge.from()) && n.field().equals(field.get())).isPresent())
                    && entered.add(edge.to());
            links.add(new Link(edge.from(), edge.to(), field.orElse(null), Via.of(edge.via()), entrance, edge.back(),
                    edge.when() == null ? "" : ScreenTypes.sourceOf(edge.when()),
                    edge.state() == null ? "" : edge.state().displayName().toLowerCase(Locale.ROOT)));
        }
        return links;
    }

    /** Every edge off the bot's Java as written, each entrance marked; a condition reads as written, never asked. */
    static List<Link> links(MapRules rules) {
        List<Link> links = new ArrayList<>();
        Set<String> entered = new HashSet<>();
        for (MapRules.Edge edge : rules.edges()) {
            Optional<InputAt> tree = rules.map().screen(edge.to()).flatMap(ScreenShape::from).flatMap(WayIn::via);
            // A screen that follows another on its own is entered by that edge, which has no input.
            boolean own = edge.onItsOwn() && rules.followsOnItsOwn(edge.to())
                    && rules.parent(edge.to()).filter(edge.from()::equals).isPresent();
            Optional<String> field = edge.field();
            boolean entrance = (own || !edge.back() && field.isPresent() && tree.filter(at -> at.screen()
                    .equals(Optional.of(edge.from())) && at.part().equals(PartKey.own(field.get()))).isPresent())
                    && entered.add(edge.to());
            links.add(new Link(edge.from(), edge.to(), field.orElse(null), Via.of(edge.via()), entrance, edge.back(),
                    ConditionWords.of(edge.when()), edge.way().flatMap(WayIn::looks)
                    .map(state -> state.displayName().toLowerCase(Locale.ROOT)).orElse("")));
        }
        return links;
    }

    /** The screen the map's tree starts at: the first that is no popup and is made known from none. */
    static Optional<String> root(ScreenGraph graph) {
        return graph.root();
    }

    /** {@link #path} off the bot's Java as written. */
    static List<String> path(MapRules rules, String constant) {
        List<String> names = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String at = constant; at != null && seen.add(at); at = rules.parent(at).orElse(null)) {
            names.addFirst(shown(rules, at));
        }
        return names;
    }

    /** {@link #terms} off the bot's Java as written. */
    static List<String> terms(MapRules rules, String constant) {
        List<String> terms = new ArrayList<>(List.of(shown(rules, constant), constant));
        Optional<ScreenShape> screen = rules.map().screen(constant);
        if (screen.isEmpty()) return terms;
        List<String> fields = rules.fields(constant);
        for (String field : fields) terms.add("input " + field);
        for (String field : fields) {
            Expr<?> part = screen.get().own().get(field);
            List<Expr<ImageTemplate>> pictures = List.of();
            if (part.is(Button.class)) {
                pictures = part.as(Button.class).arg(SetupExprs.BUTTON_OF).stream()
                        .map(p -> p.as(ImageTemplate.class)).toList();
            }
            else if (part.is(com.botmaker.sdk.api.screens.Strip.class)) pictures = MapShape.pictures(part);
            for (Expr<ImageTemplate> picture : pictures) MapShape.id(picture).ifPresent(id -> terms.add("picture " + id));
        }
        screen.get().notes().filter(notes -> !notes.isBlank()).ifPresent(notes -> terms.add("notes " + notes.strip()));
        return terms;
    }

    /** The names on the way from the first screen to {@code constant}, both included; just it for a popup. */
    static List<String> path(ScreenGraph graph, String constant) {
        List<String> names = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String at = constant; at != null && seen.add(at); at = graph.parent(at).orElse(null)) {
            names.addFirst(graph.shown(at));
        }
        return names;
    }

    /**
     * What 🗺's search finds {@code constant} by, its name first: its constant, each input's field, each picture an
     * input acts on, and its notes. Each but the name says what it is, as the hit shows it ({@code input beerBuy}).
     */
    static List<String> terms(ScreenGraph graph, String constant) {
        List<String> terms = new ArrayList<>(List.of(graph.shown(constant), constant));
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return terms;
        for (String field : graph.fields(constant)) terms.add("input " + field);
        for (Input input : screen.inputs().values()) {
            switch (input) {
                case Button button when button.picture() != null -> terms.add("picture " + button.picture().id());
                case com.botmaker.sdk.api.screens.Strip strip -> {
                    for (ImageTemplate member : strip.members()) terms.add("picture " + member.id());
                }
                default -> {}
            }
        }
        if (screen.notes() != null && !screen.notes().isBlank()) terms.add("notes " + screen.notes().strip());
        return terms;
    }

    /** {@code constant}'s inputs as the side panel lists them, in the order its class declares them. */
    static List<Row> rows(ScreenGraph graph, String constant) {
        List<Row> rows = new ArrayList<>();
        for (String field : graph.fields(constant)) rows.add(row(graph, constant, field));
        return rows;
    }

    /**
     * {@link #rows} on {@code look} only, as the side panel shows the screen in that look: every row on all its looks,
     * and those only {@code look} shows; blank or null for its plain look, which shows none of a look's own.
     */
    static List<Row> rows(ScreenGraph graph, String constant, String look) {
        String on = look == null ? "" : look;
        return rows(graph, constant).stream().filter(r -> r.look().isEmpty() || r.look().equals(on)).toList();
    }

    /**
     * {@code constant}'s group parts as its shot boxes them, in the order {@link MapScreen#allInputs} has them: each
     * named by its group and field ({@code NAV_BAR.home}, the name the tools use), labelled by its group's shown name.
     * Never through {@link ScreenGraph#input}, which knows a screen's own fields only.
     */
    static List<Row> groupRows(ScreenGraph graph, String constant) {
        MapScreen screen = graph.screens().get(constant);
        if (screen == null) return List.of();
        List<Row> rows = new ArrayList<>();
        for (PartKey key : screen.allInputs().keySet()) {
            if (key instanceof PartKey.OfGroup part) {
                rows.add(row(graph, constant, part, graph.groupShown(part.constant()) + "'s " + part.field()));
            }
        }
        return rows;
    }

    /** The looks a picker offers for {@code constant}, by name: its plain look ({@code ""}) first, then each of its own. */
    static List<String> looks(ScreenGraph graph, String constant) {
        List<String> looks = new ArrayList<>(List.of(""));
        graph.screen(constant).ifPresent(s -> s.variants().forEach(v -> looks.add(v.name())));
        return List.copyOf(looks);
    }

    static Row row(ScreenGraph graph, String constant, String field) {
        return row(graph, constant, PartKey.own(field), field);
    }

    /**
     * The row of the part {@code key} of {@code constant}, its own field or a group's, labelled {@code label}; its
     * field the key's name ({@code NAV_BAR.home} for a group's).
     */
    private static Row row(ScreenGraph graph, String constant, PartKey key, String label) {
        Input input = graph.input(constant, key).orElseThrow();
        String field = key.toString();
        Optional<String> opens = graph.opens(constant, key);
        RowState state;
        String result;
        if (input.never() != null) {
            state = RowState.NEVER;
            result = "never: " + input.never();
        } else if (input.locked() != null) {
            state = RowState.LOCKED;
            result = "locked";
        } else if (graph.tried(constant, key)) {
            // As the graph counts a tried input, so the card's ring and the rows never disagree.
            state = RowState.TRIED;
            result = opens.isPresent() ? "→ " + String.join(" / ", graph.leads(constant, key).stream()
                    .map(lead -> graph.shown(lead.to()) + said(lead.state(), lead.when())).distinct().toList())
                    : graph.isBack(constant, key) ? "way back"
                    : input.isLeaving() ? "leaves" : input instanceof Custom ? "code" : "tried";
        } else if (input.isOccasional()) {
            state = RowState.UNSEEN;
            result = "not seen yet";
        } else {
            state = RowState.UNTRIED;
            result = "untried";
        }
        String kind = input.isInfo() ? "info" : input.isOccasional() ? "comes and goes" : "";
        MapScreen screen = graph.screens().get(constant);
        // A look holds the screen's own inputs only: a group's part shows on every look.
        InputName self = new InputName(constant, field);
        String look = screen == null || key instanceof PartKey.OfGroup ? "" : screen.variants().stream()
                .filter(v -> v.inputs().stream().anyMatch(i -> graph.nameOf(i).filter(self::equals).isPresent()))
                .map(ScreenVariant::name).findFirst().orElse("");
        List<ScreenGraph.Lead> leads = graph.leads(constant, key);
        List<ButtonLook> looks = input instanceof Button button ? button.allLooks().stream()
                .map(v -> new ButtonLook(v.picture().id(), v.state(), String.join(" / ", leads.stream()
                        .filter(l -> l.state() == null || l.state().equals(v.state()))
                        .map(l -> graph.shown(l.to()) + said(null, l.when())).distinct().toList()))).toList()
                : List.of();
        String traits = switch (input) {
            case Button words when words.isWords() -> textTrait(words);
            case Button button -> button.isDrag() ? dragTrait(button) : button.isField() ? fieldTrait(button)
                    : button.cycles() ? "cycling" : button.repeats() ? "repeated" : "";
            case TextField typed -> fieldTrait(typed.button());
            case com.botmaker.sdk.api.screens.Strip strip -> strip.scroll() == null ? "" : scrolled(strip.scroll());
            case Tree tree -> (tree.isDragged() ? "dragged, " : tree.wheel() != 0 ? "wheel " + tree.wheel() + ", "
                    : "") + tree.nodes().size() + " nodes" + (tree.unplaced().isEmpty() ? ""
                    : ", " + tree.unplaced().size() + " not placed");
            case Scrolling area -> area.label() + ", " + scrolled(area.scroll()) + (area.isViewed() ? ", views "
                    + area.columns() + " x " + area.rows() + (area.isEndless() ? ", endless" : "")
                    : area.isMapped() ? ", content " + area.wide() + " x " + area.tall() + " boxes"
                    + (area.isEndless() ? ", endless" : "") : ", not surveyed");
            case Hotkey ignored -> "";
            case Custom custom -> ScreenTypes.methodOf(custom);
        };
        if (input instanceof Button button && !button.unlike().isEmpty()) {
            String unlike = "unlike " + String.join(", ", button.unlike().stream().map(ImageTemplate::id).toList());
            traits = traits.isEmpty() ? unlike : traits + ", " + unlike;
        }
        return new Row(field, input, label, picture(input), state, result, kind, look,
                ScreenTypes.sourceOf(input.when()), looks, traits, key);
    }

    /** What a text field types: {@code types "Dragons", then Enter}, or {@code types the body's text}. */
    static String fieldTrait(Button field) {
        return typingTrait(field.types(), field.typedParameter(), field.isSecret(), field.isSubmitting());
    }

    /**
     * What a field types, by name: a parameter by its reference ({@code types the secret Login::password}), never a
     * value, then the bot's text, else the body's.
     */
    static String typingTrait(Words text, Params.Of<?, ?> parameter, boolean secret, boolean submits) {
        String what;
        if (parameter != null) {
            String reference = ScreenTypes.referenceOf(parameter);
            what = (reference.isEmpty() ? "a " : "the ") + (secret ? "secret" : "parameter")
                    + (reference.isEmpty() ? "" : " " + reference);
        } else {
            what = text == null ? "the body's text" : "\"" + text.text() + "\"";
        }
        return "types " + what + (submits ? ", then Enter" : "");
    }

    /** Where a text button's words are read: {@code reads "Claim" in quests}, and its gesture when it is no click. */
    static String textTrait(Button words) {
        Caption caption = words.caption();
        return "reads " + (caption == null ? "?" : caption.said()) + (words.gesture() == Gesture.CLICK ? ""
                : ", " + words.gesture().displayName().toLowerCase(Locale.ROOT));
    }

    /** Where a drag lets go:{@code dragged onto slot_empty}, or {@code dragged onto area 1.2, 0 from slot, 3 x 1, 800 ms}. */
    static String dragTrait(Button dragged) {
        return "dragged onto " + dragged.drag().target() + (dragged.drag().time() == null ? ""
                : ", " + dragged.dragTime().toMillis() + " ms");
    }

    /** How a strip scrolls, as try_input measured it: {@code wheel -5, step 120px, settles in 400 ms}. */
    static String scrolled(Scroll scroll) {
        return scroll.label() + (scroll.step() == 0 ? ", not measured" : ", step " + scroll.step() + "px, settles in "
                + scroll.settle().toMillis() + " ms");
    }

    /** The picture {@code input} acts on: a button's, a strip's first member's; null for a key. */
    static String picture(Input input) {
        return switch (input) {
            case Button button -> button.picture() == null ? null : button.picture().id();
            case TextField typed -> typed.picture() == null ? null : typed.picture().id();
            case com.botmaker.sdk.api.screens.Strip strip -> strip.members().isEmpty() ? null
                    : strip.members().getFirst().id();
            case Tree tree -> tree.members().isEmpty() ? null : tree.members().getFirst().id();
            case Scrolling area -> area.box().isOfFrame() ? null : area.box().anchor().id();
            case Hotkey ignored -> null;
            case Custom ignored -> null;
        };
    }

    /** What a way needs, in words after the screen it leads to: {@code  (disabled, while Firestone::eventOn)}. */
    private static String said(ButtonState state, BooleanSupplier when) {
        List<String> needs = new ArrayList<>();
        if (state != null) needs.add(state.displayName().toLowerCase(Locale.ROOT));
        String method = ScreenTypes.sourceOf(when);
        if (!method.isEmpty()) needs.add("while " + method);
        return needs.isEmpty() ? "" : " (" + String.join(", ", needs) + ")";
    }
}
