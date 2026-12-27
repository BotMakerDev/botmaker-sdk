// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Reached;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.bot.BotConstants;

import javax.lang.model.SourceVersion;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * One screen as the map holds it: its {@link Setup} and its inputs by field name, in the order the class declares
 * them. A run reads it off the bot's {@link Screen} class ({@link #of(Screen)}); Studio's tools off the class's
 * values as the host reads them, where an input another screen names is a reference ({@code BotConstants.input}).
 *
 * @param setup    everything but its fields
 * @param inputs   its inputs, field name to input
 * @param readouts what it shows to be read, field name to readout
 * @param marks    the signs that tell it and are never pressed, field name to mark
 * @param actions  what is done on it, field name to action: a run's map holds the live ones, Studio's the ones read
 *                 from {@code Screens.java}, whose {@code .over(() -> …)} names another by reference
 * @param groups   the groups its setup {@link Setup#has has} that the map knows, by constant, in its setup's order:
 *                 their parts show here too, each named by a {@link PartKey.OfGroup}, never folded into its own
 */
public record MapScreen(Setup setup, Map<String, Input> inputs, Map<String, Readout> readouts,
                        Map<String, Mark> marks, Map<String, Do> actions, Map<String, MapGroup> groups) {

    public MapScreen {
        setup = setup == null ? Setup.named("") : setup;
        inputs = inputs == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
        readouts = readouts == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(readouts));
        marks = marks == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(marks));
        actions = actions == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(actions));
        groups = groups == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(groups));
    }

    /** A screen of these parts, showing no group's. */
    public MapScreen(Setup setup, Map<String, Input> inputs, Map<String, Readout> readouts, Map<String, Mark> marks,
                     Map<String, Do> actions) {
        this(setup, inputs, readouts, marks, actions, Map.of());
    }

    /** A screen of {@code setup}, {@code inputs}, {@code readouts} and {@code marks}, on which nothing is done. */
    public MapScreen(Setup setup, Map<String, Input> inputs, Map<String, Readout> readouts, Map<String, Mark> marks) {
        this(setup, inputs, readouts, marks, Map.of());
    }

    /** A screen of {@code setup}, {@code inputs} and {@code readouts}, with no mark. */
    public MapScreen(Setup setup, Map<String, Input> inputs, Map<String, Readout> readouts) {
        this(setup, inputs, readouts, Map.of());
    }

    /** A screen of {@code setup} and {@code inputs}, reading nothing. */
    public MapScreen(Setup setup, Map<String, Input> inputs) {
        this(setup, inputs, Map.of());
    }

    /** A screen of {@code setup} with no input yet. */
    public static MapScreen of(Setup setup) {
        return new MapScreen(setup, Map.of());
    }

    /**
     * {@code screen} as the bot's class holds it: its {@code public final} input, readout, mark and action fields, in
     * the order declared, and its setup, read now that every constant is set.
     *
     * @throws IllegalStateException when its setup throws, so the bot's author sees why rather than a screen missing
     */
    public static MapScreen of(Screen screen) {
        return of(screen, Map.of(), Map.of());
    }

    /**
     * {@code screen} as {@link #of(Screen)} reads it, with each group its setup {@link Setup#has has} beside its own
     * fields, in its setup's order: {@code groups} names each group's constant, by identity, and gives it as the map
     * read it, so every screen with a group holds the very same parts.
     *
     * @throws IllegalStateException when its setup throws, or has a group that is no constant of {@code groups} (an
     *                               empty {@code groups} holds none)
     */
    public static MapScreen of(Screen screen, Map<Group, String> groups, Map<String, MapGroup> read) {
        Parts parts = Parts.of(screen);
        Setup setup;
        try {
            setup = screen.setup();
        } catch (RuntimeException failed) {
            throw new IllegalStateException(screen.getClass().getSimpleName() + ".setup() failed: " + failed, failed);
        }
        Map<String, MapGroup> held = new LinkedHashMap<>();
        for (Group group : setup.groups()) {
            String constant = groups.get(group);
            if (constant == null) {
                // Read alone, by of(Screen), a screen holds no group.
                if (groups.isEmpty()) continue;
                // A group built in the setup rather than held by a constant: its parts would have no name.
                throw new IllegalStateException(screen.getClass().getSimpleName() + ".setup() has " + group
                        + ", which is no static final constant of Groups.");
            }
            held.put(constant, read.get(constant));
        }
        return new MapScreen(setup, parts.inputs(), parts.readouts(), parts.marks(), parts.actions(), held);
    }

    /**
     * The {@code public final} parts of a bot's screen or group object, by field name, in the order declared.
     *
     * @param actions what is done on it; a group has none
     */
    record Parts(Map<String, Input> inputs, Map<String, Readout> readouts, Map<String, Mark> marks,
                 Map<String, Do> actions) {

        static Parts of(Object owner) {
            Parts parts = new Parts(new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>(),
                    new LinkedHashMap<>());
            for (Field field : owner.getClass().getDeclaredFields()) {
                int modifiers = field.getModifiers();
                if (Modifier.isStatic(modifiers) || !Modifier.isPublic(modifiers)
                        || !ScreenPart.class.isAssignableFrom(field.getType()) && field.getType() != Do.class) {
                    continue;
                }
                try {
                    switch (field.get(owner)) {
                        case Input input -> parts.inputs().put(field.getName(), input);
                        case Readout readout -> parts.readouts().put(field.getName(), readout);
                        case Mark mark -> parts.marks().put(field.getName(), mark);
                        case Do action -> parts.actions().put(field.getName(), action);
                        case null, default -> {}
                    }
                } catch (IllegalAccessException | LinkageError unreadable) {
                    // Not the bot's to read here: the screen lacks that field, and a walk through it says so.
                }
            }
            return parts;
        }
    }

    public String name() {
        return setup.name();
    }

    /**
     * The pictures that all show while it shows: its setup's and its parts' that mark ({@link Markers#of}). A marking
     * button of several looks is a group, any of which tells it, and is not among them.
     */
    public List<ImageTemplate> markers() {
        return Markers.of(this).shown();
    }

    /** The pictures that never show while it shows: its setup's and its parts' that are absent. */
    public List<ImageTemplate> absent() {
        return Markers.of(this).absent();
    }

    public Way from() {
        return setup.from();
    }

    /** The input its way in goes through; null for none. */
    public Input fromInput() {
        return setup.fromInput();
    }

    public List<Way> alsoFrom() {
        return setup.alsoFrom();
    }

    /** Its own way back, as its setup says; null for none. {@code ScreenGraph.wayBack} adds its groups'. */
    public Input back() {
        return setup.back();
    }

    /**
     * The part {@code input} is here: this very input, one of its own or of a group's, else the part a reference
     * names, its own field or its group's ({@code BotConstants.input("NAV_BAR", "home")}, as an editor reads
     * {@code Groups.NAV_BAR.home}); empty for an input it does not hold.
     */
    public Optional<PartKey> keyOf(Input input) {
        if (input == null) return Optional.empty();
        for (Map.Entry<PartKey, Input> e : allInputs().entrySet()) {
            if (e.getValue() == input) return Optional.of(e.getKey());
        }
        BotConstants.InputName named = BotConstants.inputName(input);
        if (named == null || !groups.containsKey(named.screen())) return Optional.empty();
        PartKey key = PartKey.of(named.screen(), named.field());
        return input(key).isPresent() ? Optional.of(key) : Optional.empty();
    }

    /** The input {@code input} is here, by {@link #keyOf}: itself, or the group part a reference names. */
    public Optional<Input> held(Input input) {
        return keyOf(input).flatMap(this::input);
    }

    /** The groups whose parts it shows, by constant, in the order its setup has them. */
    public List<String> groupConstants() {
        return List.copyOf(groups.keySet());
    }

    /** Whether it shows the group {@code constant}'s parts. */
    public boolean hasGroup(String constant) {
        return constant != null && groups.containsKey(constant);
    }

    /** This screen showing the group {@code constant} too, as the map read it: how an editor's read adds a group. */
    public MapScreen withGroup(String constant, MapGroup group) {
        Map<String, MapGroup> now = new LinkedHashMap<>(groups);
        now.put(constant, group);
        return new MapScreen(setup, inputs, readouts, marks, actions, now);
    }

    /** This screen with its own parts only: no group's. */
    public MapScreen own() {
        return groups.isEmpty() ? this : new MapScreen(setup, inputs, readouts, marks, actions);
    }

    /** Its part {@code key}, its own or a group's; empty for none. */
    public Optional<ScreenPart> part(PartKey key) {
        return Optional.ofNullable(switch (key) {
            case PartKey.Own(String field) -> parts().get(field);
            case PartKey.OfGroup(String group, String field) -> groups.containsKey(group)
                    ? groups.get(group).parts().get(field) : null;
            case null -> null;
        });
    }

    /** Its input {@code key}, its own or a group's; empty for none, or a part that is no input. */
    public Optional<Input> input(PartKey key) {
        return part(key).filter(Input.class::isInstance).map(Input.class::cast);
    }

    /** Every input it shows: its own by {@link PartKey.Own}, then each group's, in its setup's order. */
    public Map<PartKey, Input> allInputs() {
        Map<PartKey, Input> all = new LinkedHashMap<>();
        inputs.forEach((field, input) -> all.put(PartKey.own(field), input));
        groups.forEach((group, its) -> its.inputs().forEach((field, input) -> all.put(PartKey.of(group, field), input)));
        return all;
    }

    /** Every part its groups show, each by its group and field, in its setup's order: inputs, readouts, then marks. */
    public Map<PartKey.OfGroup, ScreenPart> groupParts() {
        Map<PartKey.OfGroup, ScreenPart> all = new LinkedHashMap<>();
        groups.forEach((group, its) -> its.parts().forEach((field, part) -> all.put(PartKey.of(group, field), part)));
        return all;
    }

    public List<ScreenVariant> variants() {
        return setup.variants();
    }

    public boolean isOverlay() {
        return setup.isOverlay();
    }

    public boolean isStart() {
        return setup.isStart();
    }

    /** Whether it is a tab of the screen its way in is on ({@link Setup#tab}). */
    public boolean isTab() {
        return setup.isTab();
    }

    public String notes() {
        return setup.notes();
    }

    public Reached reached() {
        return setup.reached();
    }

    public List<String> owes() {
        return setup.owes();
    }

    public Point at() {
        return setup.at();
    }

    /** Whether anything tells it: a part that marks, or what its setup names. */
    public boolean hasMarker() {
        return setup.hasMarker() || Markers.of(this).any();
    }

    /**
     * The picture that stands for it on a card or a button: its first part that marks by a picture; null when none
     * does.
     */
    public ImageTemplate firstMarker() {
        Markers own = Markers.of(this);
        if (!own.shown().isEmpty()) return own.shown().getFirst();
        return own.either().isEmpty() ? null : own.either().getFirst().getFirst();
    }

    /** Its first marker picture's id, what stands for it on a card; null when no picture tells it. */
    public String firstMarkerId() {
        return firstMarker() == null ? null : firstMarker().id();
    }

    /** The words that tell it, each read in its area: its setup's and its parts'. */
    public List<Caption> texts() {
        return Markers.of(this).texts();
    }

    /** The app's elements that tell it, each found in the screen's tree: its setup's and its parts'. */
    public List<Element> elements() {
        return Markers.of(this).elements();
    }

    /** Its ways in: its {@code from}, then each {@code alsoFrom}. */
    public List<Way> ways() {
        return setup.ways();
    }

    /** This screen, its setup as {@code change} makes it. */
    public MapScreen setup(UnaryOperator<Setup> change) {
        return new MapScreen(change.apply(setup), inputs, readouts, marks, actions, groups);
    }

    /** This screen with {@code input} as its field {@code field}: in its place, or added last. */
    public MapScreen withInput(String field, Input input) {
        // One field, one part: a mark of that name gives way. A button of its one picture tells the screen in its stead;
        // any other mark moves to a free name, so the screen is told as before.
        Map<String, Mark> kept = new LinkedHashMap<>(marks);
        Mark was = kept.remove(field);
        Input placed = input;
        if (was != null && was.picture() != null && input instanceof Button b && b.picture() != null && !b.isMarking() && !b.isAbsent()
                && b.allLooks().size() == 1 && b.picture().id().equals(was.picture().id())) {
            placed = was.isAbsent() ? b.absent() : b.marking();
        } else if (was != null) {
            String free = field + "Mark";
            for (int n = 2; kept.containsKey(free) || inputs.containsKey(free) || readouts.containsKey(free); n++) {
                free = field + "Mark" + n;
            }
            kept.put(free, was);
        }
        Map<String, Input> now = new LinkedHashMap<>(inputs);
        Input had = now.put(field, placed);
        return new MapScreen(looksSwapping(field, had, placed), now, readouts, kept, actions, groups);
    }

    /**
     * The setup with {@code had}, the field {@code field} a look names as one only it shows, as {@code now} in that
     * look's list, or off it for null: a field reshaped or removed must not leave a look naming the old one
     * (2026-12-05). An editor's read names it by reference ({@link BotConstants#input}), which still names the field
     * reshaped and goes only with it.
     */
    private Setup looksSwapping(String field, Input had, Input now) {
        if (had == null || had == now) return setup;
        Predicate<Input> names = input -> input.equals(had)
                || BotConstants.inputName(input) instanceof BotConstants.InputName name && name.field().equals(field);
        if (setup.variants().stream().noneMatch(v -> v.inputs().stream().anyMatch(names))) return setup;
        return setup.variants(setup.variants().stream().map(look -> {
            List<Input> kept = new ArrayList<>();
            for (Input input : look.inputs()) {
                if (!names.test(input)) kept.add(input);
                else if (now != null) kept.add(input.equals(had) ? now : input);
            }
            return look.inputs(kept);
        }).toList());
    }

    /** This screen with {@code mark} as its field {@code field}: in its place, or added last. */
    public MapScreen withMark(String field, Mark mark) {
        Map<String, Mark> now = new LinkedHashMap<>(marks);
        now.put(field, mark);
        return new MapScreen(setup, inputs, readouts, now, actions, groups);
    }

    /** This screen with {@code action} as its field {@code field}: in its place, or added last. */
    public MapScreen withAction(String field, Do action) {
        Map<String, Do> now = new LinkedHashMap<>(actions);
        now.put(field, action);
        return new MapScreen(setup, inputs, readouts, marks, now, groups);
    }

    /** This screen without its mark {@code field}. */
    public MapScreen withoutMark(String field) {
        Map<String, Mark> now = new LinkedHashMap<>(marks);
        now.remove(field);
        return new MapScreen(setup, inputs, readouts, now, actions, groups);
    }

    /** This screen with {@code readout} as its field {@code field}: in its place, or added last. */
    public MapScreen withReadout(String field, Readout readout) {
        Map<String, Readout> now = new LinkedHashMap<>(readouts);
        now.put(field, readout);
        return new MapScreen(setup, inputs, now, marks, actions, groups);
    }

    /** Every field of it: its inputs, then its readouts, then its marks. */
    public Map<String, ScreenPart> parts() {
        Map<String, ScreenPart> parts = new LinkedHashMap<>(inputs);
        parts.putAll(readouts);
        parts.putAll(marks);
        return parts;
    }

    /** Its readout {@code field}; empty when it has none of that name. */
    public Optional<Readout> readout(String field) {
        return Optional.ofNullable(field == null ? null : readouts.get(field));
    }

    /** The field of the readout naming which one it shows ({@link Readout#subject()}); empty for a screen of one. */
    public Optional<String> subjectField() {
        return readouts.entrySet().stream().filter(e -> e.getValue().isSubject()).map(Map.Entry::getKey).findFirst();
    }

    /**
     * This screen without its field {@code field}. A button taken off is off its strip too, and a strip left with no
     * member is none.
     */
    public MapScreen withoutInput(String field) {
        Map<String, Input> now = new LinkedHashMap<>(inputs);
        Input gone = now.remove(field);
        if (Input.buttonOf(gone) instanceof Button button && button.picture() != null) {
            String id = button.picture().id();
            for (Map.Entry<String, Input> e : inputs.entrySet()) {
                if (!(e.getValue() instanceof Strip strip) || !strip.has(button.picture())) continue;
                List<ImageTemplate> members = strip.members().stream().filter(m -> !m.id().equals(id)).toList();
                if (members.isEmpty()) now.remove(e.getKey());
                else now.put(e.getKey(), strip.members(members));
            }
            for (Map.Entry<String, Input> e : inputs.entrySet()) {
                if (!(e.getValue() instanceof Tree tree) || !tree.has(button.picture())) continue;
                Tree kept = tree.without(id);
                if (kept.nodes().isEmpty()) now.remove(e.getKey());
                else now.put(e.getKey(), kept);
            }
            // An area stays when the last member it held goes: its box and scroll are its own.
            for (Map.Entry<String, Input> e : inputs.entrySet()) {
                if (!(e.getValue() instanceof Scrolling area) || !area.has(button.picture())) continue;
                now.put(e.getKey(), area.members(area.members().stream().filter(m -> !m.id().equals(id)).toList()));
            }
        }
        return new MapScreen(looksSwapping(field, gone, null), now, readouts, marks, actions, groups).unplaced(gone);
    }

    /**
     * This screen without the place an area holds for {@code gone}'s finder, once no input or readout left is found by
     * it: a place is of what shows, so a readout of the same row keeps it.
     */
    private MapScreen unplaced(Input gone) {
        if (!(gone instanceof ScreenPart part)) return this;
        Element element = elementOf(part);
        ImageTemplate picture = pictureOf(part);
        if (element == null && picture == null) return this;
        // Each place is judged by the one finder it names: an element button carries its shot's picture too, and a
        // picture button of that shot still needs the picture's place.
        Map<String, Input> now = new LinkedHashMap<>(inputs);
        areas().forEach((field, area) -> now.put(field, area.places(area.places().stream()
                .filter(p -> !p.finds(element, picture) || usesFinder(p.element(), p.picture())).toList())));
        return new MapScreen(setup, now, readouts, marks, actions, groups);
    }

    /** Whether an input or readout of this screen is found by {@code element}, else by {@code picture}. */
    private boolean usesFinder(Element element, ImageTemplate picture) {
        return Stream.concat(inputs.values().stream(), readouts.values().stream())
                .filter(ScreenPart.class::isInstance).map(ScreenPart.class::cast)
                .anyMatch(p -> element != null ? element.equals(elementOf(p))
                        : pictureOf(p) != null && pictureOf(p).id().equals(picture.id()));
    }

    /** Each area's places that no input or readout of this screen is found by, by the area's field; none: empty. */
    public Map<String, List<Inside>> unusedPlaces() {
        Map<String, List<Inside>> unused = new LinkedHashMap<>();
        areas().forEach((field, area) -> {
            List<Inside> none = area.places().stream().filter(p -> !usesFinder(p.element(), p.picture())).toList();
            if (!none.isEmpty()) unused.put(field, none);
        });
        return unused;
    }

    /**
     * A free field name for an input called {@code words} ({@code beer_buy_tavern}, {@code Beer buy}): its words in
     * lowerCamelCase, {@code beerBuyTavern} (a camelCase name keeps its words), numbered when taken, {@code input} when no word is left.
     */
    public String fieldFor(String words) {
        return fieldFor(words, field -> inputs.containsKey(field) || readouts.containsKey(field)
                || marks.containsKey(field));
    }

    /** {@link #fieldFor(String)} beside the fields {@code taken} names: a screen read as written names its own. */
    public static String fieldFor(String words, Predicate<String> taken) {
        StringBuilder name = new StringBuilder();
        // A camelCase name keeps its words: slotWeapon is slot and Weapon.
        String spaced = (words == null ? "" : words).replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ");
        for (String word : spaced.split("[^A-Za-z0-9]+")) {
            if (word.isEmpty()) continue;
            String lower = word.toLowerCase(Locale.ROOT);
            name.append(name.isEmpty() ? lower : Character.toUpperCase(lower.charAt(0)) + lower.substring(1));
        }
        String base = name.isEmpty() ? "input" : Character.isDigit(name.charAt(0)) ? "n" + name : name.toString();
        if (SourceVersion.isKeyword(base)) base = base + "Input";
        String field = base;
        for (int n = 2; taken.test(field); n++) {
            field = base + n;
        }
        return field;
    }

    /** Its field {@code field}; empty when it has none of that name. */
    public Optional<Input> input(String field) {
        return Optional.ofNullable(field == null ? null : inputs.get(field));
    }

    /** The field holding {@code input}: this very value, else one equal to it; empty for none. */
    public Optional<String> fieldOf(Input input) {
        if (input == null) return Optional.empty();
        for (Map.Entry<String, Input> e : inputs.entrySet()) if (e.getValue() == input) return Optional.of(e.getKey());
        for (Map.Entry<String, Input> e : inputs.entrySet()) if (e.getValue().equals(input)) return Optional.of(e.getKey());
        return Optional.empty();
    }

    /** Its strips, by field name. */
    public Map<String, Strip> strips() {
        Map<String, Strip> strips = new LinkedHashMap<>();
        inputs.forEach((field, input) -> {
            if (input instanceof Strip strip) strips.put(field, strip);
        });
        return strips;
    }

    /**
     * The strip {@code input}'s picture is a member of, or the strip an area holding it unplaced is scrolled as
     * ({@link Scrolling#holding}); empty for a button at its place, a key or a strip.
     */
    public Optional<Strip> stripOf(Input input) {
        return stripFieldOf(input).map(field -> inputs.get(field) instanceof Strip strip ? strip
                : held((Scrolling) inputs.get(field)));
    }

    /** The field of the strip, or the area holding it, {@code input}'s picture is a member of; as {@link #stripOf}. */
    public Optional<String> stripFieldOf(Input input) {
        if (!(Input.buttonOf(input) instanceof Button button) || button.picture() == null) return Optional.empty();
        for (Map.Entry<String, Input> e : inputs.entrySet()) {
            boolean holds = e.getValue() instanceof Strip strip ? strip.has(button.picture())
                    : e.getValue() instanceof Scrolling area && area.has(button.picture());
            if (holds) return Optional.of(e.getKey());
        }
        return Optional.empty();
    }

    /** {@code area}'s unplaced members as the strip a run scrolls to one of them by: its scroll and its traits. */
    public static Strip held(Scrolling area) {
        return new Strip(area.scroll(), area.members(), area.traits());
    }

    /** Its trees, by field name. */
    public Map<String, Tree> trees() {
        Map<String, Tree> trees = new LinkedHashMap<>();
        inputs.forEach((field, input) -> {
            if (input instanceof Tree tree) trees.put(field, tree);
        });
        return trees;
    }

    /** Its scrolling areas, by field name (2026-11-28). */
    public Map<String, Scrolling> areas() {
        Map<String, Scrolling> areas = new LinkedHashMap<>();
        inputs.forEach((field, input) -> {
            if (input instanceof Scrolling area) areas.put(field, area);
        });
        return areas;
    }

    /**
     * The field of the area that places {@code part} ({@link Scrolling#places}), by what finds it; empty for a part on
     * what stays, or one found by neither element nor picture.
     */
    public Optional<String> areaFieldOf(ScreenPart part) {
        Element element = elementOf(part);
        ImageTemplate picture = pictureOf(part);
        if (element == null && picture == null) return Optional.empty();
        return areas().entrySet().stream().filter(e -> e.getValue().placeOf(element, picture).isPresent())
                .map(Map.Entry::getKey).findFirst();
    }

    /** The fields a button may be put in to be scrolled to: this screen's strips, trees and areas, in that order. */
    public List<String> holders() {
        return Stream.of(strips(), trees(), areas()).flatMap(m -> m.keySet().stream()).toList();
    }

    /** Whether {@code picture} is a button or a field pressed on this screen, not only one it is scrolled over. */
    public boolean pressed(ImageTemplate picture) {
        return inputs.values().stream().anyMatch(i -> Input.buttonOf(i) instanceof Button button
                && button.picture() != null && button.picture().id().equals(picture.id()));
    }

    /** The area that places {@code part}; empty as for {@link #areaFieldOf}. */
    public Optional<Scrolling> areaOf(ScreenPart part) {
        return areaFieldOf(part).map(field -> areas().get(field));
    }

    /** Where {@code part} sits in one of this screen's areas; null for a part no area places. */
    public Inside insideOf(ScreenPart part) {
        return areaOf(part).flatMap(area -> area.placeOf(elementOf(part), pictureOf(part))).orElse(null);
    }

    /** What finds {@code part} in the screen's tree, which an area's place may name; null for none. */
    public static Element elementOf(ScreenPart part) {
        return switch (part) {
            case Button button -> button.element();
            case TextField field -> field.button().element();
            case Readout readout -> readout.element();
            case null, default -> null;
        };
    }

    /** What finds {@code part} on a frame, which an area's place may name; null for none. */
    public static ImageTemplate pictureOf(ScreenPart part) {
        return switch (part) {
            case Button button -> button.picture();
            case TextField field -> field.picture();
            case Readout readout -> readout.picture();
            case null, default -> null;
        };
    }

    /**
     * The id of the picture {@code input} acts on: a button's or a field's, a strip's or a tree's first member's, an
     * area's anchor; empty for a key, custom code, words and an area of the frame.
     */
    public static Optional<String> pictureId(Input input) {
        ImageTemplate picture = switch (input) {
            case Strip strip -> strip.members().isEmpty() ? null : strip.members().getFirst();
            case Tree tree -> tree.members().isEmpty() ? null : tree.members().getFirst();
            case Scrolling area -> area.box().isOfFrame() ? null : area.box().anchor();
            default -> pictureOf(input);
        };
        return Optional.ofNullable(picture).map(ImageTemplate::id);
    }

    /**
     * This screen with {@code place} in its area {@code area}, in place of any place that area or another had for the
     * same part: a part sits in one area. Unchanged when {@code area} is none of its areas.
     */
    public MapScreen placing(String area, Inside place) {
        if (!(inputs.get(area) instanceof Scrolling held)) return this;
        MapScreen screen = this;
        for (Map.Entry<String, Scrolling> other : areas().entrySet()) {
            if (other.getKey().equals(area)) continue;
            Scrolling without = unplacing(other.getValue(), place.element(), place.picture());
            if (without != other.getValue()) screen = screen.withInput(other.getKey(), without);
        }
        return screen.withInput(area, placing(held, place));
    }

    /**
     * {@code area} with {@code place} for its part, in place of the one it had: a part placed again moves. A picture
     * it held unplaced for that part it lets go.
     */
    static Scrolling placing(Scrolling area, Inside place) {
        List<Inside> placed = new ArrayList<>(area.places());
        int had = indexOf(placed, place.element(), place.picture());
        if (had < 0) placed.add(place);
        else placed.set(had, place);
        Scrolling out = area.places(placed);
        if (place.picture() == null) return out;
        List<ImageTemplate> held = area.members().stream()
                .filter(member -> !member.id().equals(place.picture().id())).toList();
        return held.size() == area.members().size() ? out : out.members(held);
    }

    /** {@code area} without the place of the part {@code element} or {@code picture} finds; unchanged when it has none. */
    static Scrolling unplacing(Scrolling area, Element element, ImageTemplate picture) {
        List<Inside> placed = new ArrayList<>(area.places());
        int had = indexOf(placed, element, picture);
        if (had < 0) return area;
        placed.remove(had);
        return area.places(placed);
    }

    private static int indexOf(List<Inside> places, Element element, ImageTemplate picture) {
        for (int i = 0; i < places.size(); i++) if (places.get(i).finds(element, picture)) return i;
        return -1;
    }

    /** {@code button} with {@code look} put in place of the one of the same picture, or added last. */
    public static Button withLook(Button button, Look look) {
        List<Look> now = new ArrayList<>(button.looks());
        int at = now.stream().map(v -> v.picture().id()).toList().indexOf(look.picture().id());
        if (at >= 0) now.set(at, look);
        else now.add(look);
        return button.looks(now);
    }

    /** {@code setup} with {@code variant} put in place of the one of the same name, or added last. */
    public static Setup withVariant(Setup setup, ScreenVariant variant) {
        List<ScreenVariant> now = new ArrayList<>(setup.variants());
        int at = now.stream().map(ScreenVariant::name).toList().indexOf(variant.name());
        if (at >= 0) now.set(at, variant);
        else now.add(variant);
        return setup.variants(now);
    }

    /** The tree {@code input}'s picture is a node of; empty for a button in no tree, a key, a strip or a tree. */
    public Optional<Tree> treeOf(Input input) {
        if (!(Input.buttonOf(input) instanceof Button button) || button.picture() == null) return Optional.empty();
        return trees().values().stream().filter(tree -> tree.has(button.picture())).findFirst();
    }

    /** Its buttons that are nodes of {@code tree}, by their picture's id: the looks a walk finds each node by. */
    public Map<String, Button> nodeButtons(Tree tree) {
        Map<String, Button> buttons = new LinkedHashMap<>();
        for (Input input : inputs.values()) {
            if (input instanceof Button button && button.picture() != null && tree.has(button.picture())) {
                buttons.putIfAbsent(button.picture().id(), button);
            }
        }
        return buttons;
    }

    /**
     * Its field {@code field} with what its strip or tree says of its members put on it where it says nothing itself:
     * a strip that comes and goes makes each member come and go. Empty for no such field.
     */
    public Optional<Input> effective(String field) {
        return input(field).map(this::effective);
    }

    /** Its part {@code key} as {@link #effective(String)} gives it; a group's input as the group holds it. */
    public Optional<Input> effective(PartKey key) {
        return key instanceof PartKey.Own(String field) ? effective(field) : input(key);
    }

    /** {@code input}, one of its fields, with its strip's or tree's defaults ({@link #effective(String)}). */
    public Input effective(Input input) {
        Optional<Input> group = stripOf(input).<Input>map(strip -> strip).or(() -> treeOf(input));
        if (group.isEmpty()) return input;
        Input s = group.get();
        Input now = input;
        if (s.isOccasional() && !now.isOccasional()) now = now.occasional();
        if (now.when() == null && s.when() != null) now = now.when(s.when());
        if (!now.isInfo() && s.isInfo()) now = now.info();
        if (!now.isLeaving() && s.isLeaving()) now = now.leaving();
        // A strip never done holds every member back; one with no verdict of its own takes the strip's.
        boolean stripNever = s.never() != null && now.never() == null;
        if (stripNever || now.verdict() instanceof Verdict.None) now = now.verdict(s.verdict());
        if (now.locked() == null && s.locked() != null) now = now.locked(s.locked());
        return now;
    }
}
