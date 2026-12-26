// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore.tree;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Field;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.ScreenClassNames;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;
import com.botmaker.shared.emulator.tree.UiTree;
import com.botmaker.shared.web.Role;
import com.botmaker.shared.web.WebTree;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import javax.lang.model.SourceVersion;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A stop of <em>Keep exploring</em> that a screen's tree settles, answered by the run itself (web discovery spec §2):
 * typed, so the side that applies it writes the bot's Java by its edits, as Claude's fixes are written. Each answer
 * names what it adds by the names the bot will give it. It crosses the run's journal as JSON, tagged by its
 * {@code answer}.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "answer")
@JsonSubTypes({
        @JsonSubTypes.Type(value = TreeAnswer.NewScreen.class, name = "new_screen"),
        @JsonSubTypes.Type(value = TreeAnswer.NewRoute.class, name = "new_route"),
        @JsonSubTypes.Type(value = TreeAnswer.NewInput.class, name = "new_input"),
        @JsonSubTypes.Type(value = TreeAnswer.NewWay.class, name = "new_way"),
        @JsonSubTypes.Type(value = TreeAnswer.InputNote.class, name = "input_note"),
        @JsonSubTypes.Type(value = TreeAnswer.InputRule.class, name = "input_rule"),
        @JsonSubTypes.Type(value = TreeAnswer.SameInput.class, name = "same_input"),
        @JsonSubTypes.Type(value = TreeAnswer.NewTarget.class, name = "new_target")})
public sealed interface TreeAnswer {

    /**
     * A screen to add: {@code name} its class, {@code route} and {@code examples} a website's (null and none in an
     * app), {@code markers} the parts that tell it, {@code overlay} what is open over its page; {@code allCut} when its
     * tree showed every element it has, so its inputs are all of them (none while a part of it scrolls);
     * {@code panelOf} the screen it is shown inside, null for a screen of its own.
     */
    record NewScreen(String name, String route, List<String> examples, List<Locator> markers, Overlay overlay,
                     boolean allCut, String panelOf) implements TreeAnswer {
        public NewScreen {
            examples = examples == null ? List.of() : List.copyOf(examples);
            markers = markers == null ? List.of() : List.copyOf(markers);
            overlay = overlay == null ? Overlay.NONE : overlay;
        }

        /** A screen whose elements are not said to be all in its tree. */
        public NewScreen(String name, String route, List<String> examples, List<Locator> markers, Overlay overlay) {
            this(name, route, examples, markers, overlay, false);
        }

        /** A screen of its own, in no other's panel. */
        public NewScreen(String name, String route, List<String> examples, List<Locator> markers, Overlay overlay,
                         boolean allCut) {
            this(name, route, examples, markers, overlay, allCut, null);
        }
    }

    /**
     * {@code screen}'s route widened to {@code route}, with {@code examples}: a sibling page of the one it was made
     * for showed the same skeleton ({@link RouteGuess#of}).
     */
    record NewRoute(String screen, String route, List<String> examples) implements TreeAnswer {
        public NewRoute {
            examples = examples == null ? List.of() : List.copyOf(examples);
        }
    }

    /**
     * An input to add on {@code screen} as its field {@code field}, found by {@code locator}; {@code never} why the
     * guard refuses it, null when it is free; {@code picture} the file the run rendered it to, null for none;
     * {@code unjudged} when it is written with no verdict, the crew's to give before the run presses it.
     */
    record NewInput(String screen, String field, Locator locator, String never, String picture, boolean unjudged)
            implements TreeAnswer {
        public NewInput {
            picture = picture == null || picture.isBlank() ? null : picture;
        }

        /** An input the run may press. */
        public NewInput(String screen, String field, Locator locator, String never, String picture) {
            this(screen, field, locator, never, picture, false);
        }

        /** An input with no picture. */
        public NewInput(String screen, String field, Locator locator, String never) {
            this(screen, field, locator, never, null);
        }
    }

    /** A way: {@code field} of {@code screen} leads to the screen {@code to}. */
    record NewWay(String screen, String field, String to) implements TreeAnswer {}

    /**
     * A note on {@code field} of {@code screen}: what pressing it does, when that is no way; {@code failed} why the
     * press did not take, null when it did.
     */
    record InputNote(String screen, String field, String note, String failed) implements TreeAnswer {

        /** A note of a press that took. */
        public InputNote(String screen, String field, String note) {
            this(screen, field, note, null);
        }

        /** What a press of {@code field} that stayed on {@code screen} did: failed when the effect is a failure. */
        public static InputNote of(String screen, String field, Effect effect) {
            return effect instanceof Effect.Fails(String why)
                    ? new InputNote(screen, field, "press failed, " + why, why)
                    : new InputNote(screen, field, effect.line());
        }
    }

    /**
     * {@code field} of {@code screen} is the control {@code kept} is, nested in or around it with its name: an older
     * read made both inputs (a menu's button and its link). {@code field} goes; {@code kept} stays.
     */
    record SameInput(String screen, String field, String kept) implements TreeAnswer {}

    /**
     * A form's rule (web discovery phase 7): {@code field} of {@code screen} is enabled when every one of
     * {@code checks} holds, each of a field of the same screen, as the form's tries showed; {@code note} the rule and
     * the tries that showed it.
     */
    record InputRule(String screen, String field, List<FieldCheck> checks, String note) implements TreeAnswer {
        public InputRule {
            checks = checks == null ? List.of() : List.copyOf(checks);
        }
    }

    /**
     * One check of what the field {@code field} holds: {@code text} the {@link Field.Kind} id of {@link Test#VALID}
     * or the text of {@link Test#HOLDS} and {@link Test#LACKS}, {@code characters} that of {@link Test#AT_LEAST},
     * {@code min} and {@code max} those of {@link Test#IN_RANGE}, null for an open side.
     */
    record FieldCheck(String field, Test test, String text, Integer characters, Double min, Double max) {

        /** Which {@link Field} check it is. */
        public enum Test { FILLED, VALID, HOLDS, LACKS, AT_LEAST, IN_RANGE }

        public static FieldCheck filled(String field) {
            return new FieldCheck(field, Test.FILLED, null, null, null, null);
        }

        public static FieldCheck valid(String field, Field.Kind kind) {
            return new FieldCheck(field, Test.VALID, kind.id(), null, null, null);
        }

        public static FieldCheck holds(String field, String text) {
            return new FieldCheck(field, Test.HOLDS, text, null, null, null);
        }

        public static FieldCheck atLeast(String field, int characters) {
            return new FieldCheck(field, Test.AT_LEAST, null, characters, null, null);
        }

        public static FieldCheck inRange(String field, Double min, Double max) {
            return new FieldCheck(field, Test.IN_RANGE, null, null, min, max);
        }

        /**
         * The check, of the field {@code input} gives: an open side of a range the largest double, as a bot writes it.
         *
         * @throws IllegalArgumentException for a check its parts cannot make, as {@link Field}'s own refuse
         */
        public Field check(Supplier<Button> input) {
            return switch (test) {
                case FILLED -> Field.filled(input);
                case VALID -> Field.valid(input, Field.Kind.fromId(text));
                case HOLDS -> Field.holds(input, text);
                case LACKS -> Field.lacks(input, text);
                case AT_LEAST -> Field.atLeast(input, characters == null ? 0 : characters);
                case IN_RANGE -> {
                    // Both sides open says nothing: refused, never written as a range every number passes.
                    if (min == null && max == null) throw new IllegalArgumentException("a range with no bound");
                    yield Field.inRange(input, min == null ? -Double.MAX_VALUE : min,
                            max == null ? Double.MAX_VALUE : max);
                }
            };
        }
    }

    /**
     * The launch spec {@code spec} made the bot's preferred launch target: <em>Discover</em> started on a bot with none
     * ({@code web:https://…}).
     */
    record NewTarget(String spec) implements TreeAnswer {}

    /** How many marker parts a new screen gets. */
    int MARKERS = 2;

    /**
     * The screen the page {@code tree} shows, of {@code route} (null in an app) with {@code examples}, named after
     * what is open over it, else its route, else its first heading, never one of {@code taken}.
     *
     * <p>A website's page with nothing open over it is told by its route alone: its headings are content, which a
     * page changes as it likes (a hero that cycles its headline, a case study's title), so a marker of them stops
     * matching the very page it was cut from. Two pages at one route are one screen; a dialog or a menu over it is
     * its own, told by itself alone: the same dialog opened over any page is one screen (a site's Book a Demo, opened
     * from Home, Pricing and Enterprise), and it outranks the pages it is opened from. One its markers cannot tell
     * keeps the route.
     */
    static NewScreen screen(UiTree tree, String route, List<String> examples, Set<String> taken) {
        Overlay overlay = Overlay.of(tree);
        boolean page = route != null && overlay.none();
        String said = !overlay.name().isEmpty() ? overlay.name() : page ? lastSegment(route)
                : firstHeading(tree).orElseGet(() -> route == null ? "Page" : lastSegment(route));
        List<Locator> markers = page ? List.of() : markers(tree, overlay);
        boolean anyPage = !overlay.none() && !markers.isEmpty();
        // A part that scrolls holds elements the tree does not show yet: the screen is all cut once it is scrolled.
        boolean scrolls = tree.all().stream().anyMatch(node -> node.has(Trait.SCROLLABLE));
        return new NewScreen(unique(className(said), taken), anyPage ? null : route,
                anyPage ? List.of() : examples, markers, overlay, !scrolls);
    }

    /**
     * The inputs of {@code screen} its tree shows that none of {@code known} already finds, each named after its
     * locator, never one of {@code taken} (the screen's field names), and checked by {@code refusal}: why the guard
     * refuses it, or empty when it is free.
     */
    static List<NewInput> inputs(String screen, UiTree tree, Set<Locator> known, Set<String> taken,
                                 Function<Locator.Located, Optional<String>> refusal) {
        return inputs(screen, tree, known, taken, refusal, (field, located) -> null);
    }

    /** As above, each input given the picture {@code picture} renders of it, by its field's name: a file, or null. */
    static List<NewInput> inputs(String screen, UiTree tree, Set<Locator> known, Set<String> taken,
                                 Function<Locator.Located, Optional<String>> refusal,
                                 BiFunction<String, Locator.Located, String> picture) {
        return inputs(screen, tree, known, taken, refusal, located -> false, picture);
    }

    /** As above, those {@code unjudged} says written with no verdict. */
    static List<NewInput> inputs(String screen, UiTree tree, Set<Locator> known, Set<String> taken,
                                 Function<Locator.Located, Optional<String>> refusal,
                                 Predicate<Locator.Located> unjudged,
                                 BiFunction<String, Locator.Located, String> picture) {
        List<NewInput> inputs = new ArrayList<>();
        Set<String> names = new HashSet<>(taken);
        for (Locator.Located located : Locator.inputs(tree)) {
            if (known.contains(located.locator())) continue;
            String field = unique(fieldName(said(located.locator())), names);
            names.add(field);
            inputs.add(new NewInput(screen, field, located.locator(), refusal.apply(located).orElse(null),
                    picture.apply(field, located), unjudged.test(located)));
        }
        return List.copyOf(inputs);
    }

    /** How many inputs a press must bring and take away for what it did to be a panel swapped, not a part changed. */
    int PANEL_SWAP = 2;

    /**
     * The panel of the screen {@code on} that pressing {@code pressed} swapped in, told by what {@code before} did not
     * show and named after it, never one of {@code taken}. Empty when the press changed only a part of the page: its
     * own button still shows, or fewer than {@value #PANEL_SWAP} inputs came or went; and when nothing new tells it.
     */
    static Optional<NewScreen> panel(UiTree before, UiTree after, Element pressed, String on, Set<String> taken) {
        ElementMatch.Matcher now = ElementMatch.in(after);
        if (!now.matches(pressed).isEmpty()) return Optional.empty();
        long came = Locator.inputs(after).size() - shownIn(before, after).size();
        long went = Locator.inputs(before).size() - shownIn(after, before).size();
        if (came < PANEL_SWAP || went < PANEL_SWAP) return Optional.empty();
        ElementMatch.Matcher then = ElementMatch.in(before);
        List<Locator> markers = new ArrayList<>();
        for (UiNode node : now.nodes()) {
            if (markers.size() >= MARKERS) break;
            if (Locator.acted(node) || !node.children().isEmpty()) continue;
            Locator.of(node, now).filter(l -> l.index() == null && then.matches(l.element()).isEmpty()
                    && !markers.contains(l)).ifPresent(markers::add);
        }
        if (markers.isEmpty()) return Optional.empty();
        boolean scrolls = after.all().stream().anyMatch(node -> node.has(Trait.SCROLLABLE));
        return Optional.of(new NewScreen(unique(className(said(markers.getFirst())), taken), null, List.of(), markers,
                Overlay.NONE, !scrolls, on));
    }

    /** The inputs of {@code after} that {@code before} shows too. */
    static Set<Locator> shownIn(UiTree before, UiTree after) {
        ElementMatch.Matcher then = ElementMatch.in(before);
        Set<Locator> shown = new HashSet<>();
        for (Locator.Located located : Locator.inputs(after)) {
            if (!then.matches(located.locator().element()).isEmpty()) shown.add(located.locator());
        }
        return shown;
    }

    /**
     * The inputs of {@code screen}, a screen the map holds, that its tree shows and none of its {@code elements} (its
     * mapped inputs, by field) finds: a screen written before its inputs were all read, or one a page grew since.
     * Each is named after its locator, never one of the screen's own fields, and checked by {@code refusal}. Empty when
     * every input of the tree is mapped.
     */
    public static List<NewInput> missingInputs(String screen, UiTree tree, Map<String, Element> elements,
                                               Function<Locator.Located, Optional<String>> refusal,
                                               BiFunction<String, Locator.Located, String> picture) {
        return missingInputs(screen, tree, elements, refusal, located -> false, picture);
    }

    /** As above, those {@code unjudged} says written with no verdict. */
    public static List<NewInput> missingInputs(String screen, UiTree tree, Map<String, Element> elements,
                                               Function<Locator.Located, Optional<String>> refusal,
                                               Predicate<Locator.Located> unjudged,
                                               BiFunction<String, Locator.Located, String> picture) {
        ElementMatch.Matcher matcher = ElementMatch.in(tree);
        Set<UiNode> mapped = new HashSet<>();
        elements.values().forEach(element -> mapped.addAll(matcher.matches(element)));
        Set<Locator> known = new HashSet<>();
        for (Locator.Located located : Locator.inputs(tree)) {
            if (mapped.contains(located.node())) known.add(located.locator());
        }
        return inputs(screen, tree, known, elements.keySet(), refusal, unjudged, picture);
    }

    /**
     * The control of {@code screen} labelled {@code label} that {@link Locator#inputs} leaves out, being disabled now: a
     * form's submit its rule enables. Named after its locator, never one of {@code taken}; empty when the tree has no
     * website control of that label, or more than one.
     */
    public static Optional<NewInput> disabledInput(String screen, UiTree tree, String label, Set<String> taken) {
        ElementMatch.Matcher matcher = ElementMatch.in(tree);
        List<UiNode> labelled = matcher.nodes().stream().filter(node -> WebTree.roleOf(node.className()).isPresent()
                && !node.has(Trait.ENABLED) && node.label().strip().equalsIgnoreCase(label.strip())).toList();
        if (labelled.size() != 1) return Optional.empty();
        return Locator.of(labelled.getFirst(), matcher).map(locator -> new NewInput(screen,
                unique(fieldName(said(locator)), new HashSet<>(taken)), locator, null));
    }

    /**
     * What a press of {@code field} on {@code screen} did, as the bot keeps it: a way to the screen {@code screenOf}
     * names for a navigation or an overlay, else a note; empty for a way whose screen the bot has not yet, which the
     * next round adds and links.
     */
    static Optional<TreeAnswer> effect(String screen, String field, Effect effect,
                                       Function<Effect, Optional<String>> screenOf) {
        if (!effect.way()) return Optional.of(InputNote.of(screen, field, effect));
        return screenOf.apply(effect).map(to -> new NewWay(screen, field, to));
    }

    /**
     * The parts that tell the screen: with a dialog or a menu open, its own part and what is in it only, so the page
     * under it marks nothing; then its headings, else its first named parts. Never a view the app draws on
     * ({@link TreeTells}): it is on every screen.
     */
    private static List<Locator> markers(UiTree tree, Overlay overlay) {
        ElementMatch.Matcher matcher = ElementMatch.in(tree);
        List<Locator> markers = new ArrayList<>();
        List<UiNode> others = new ArrayList<>();
        List<UiNode> scope = matcher.nodes();
        Rectangle frame = TreeTells.frame(scope);
        for (UiNode node : matcher.nodes()) {
            Role role = WebTree.roleOf(node.className()).orElse(Role.UNKNOWN);
            if ((role == Role.DIALOG || role == Role.ALERT_DIALOG) && overlay.kind() == Overlay.Kind.DIALOG
                    || role == Role.MENU && overlay.kind() == Overlay.Kind.MENU) {
                Locator.of(node, matcher).ifPresent(markers::add);
                List<UiNode> inside = new UiTree(List.of(node)).all();
                scope = inside.subList(1, inside.size());
                break;
            }
        }
        for (UiNode node : scope) {
            Role role = WebTree.roleOf(node.className()).orElse(Role.UNKNOWN);
            if (role == Role.HEADING && !node.label().isBlank()) {
                Locator.of(node, matcher).ifPresent(markers::add);
            } else if (!Locator.acted(node) && node.children().isEmpty() && !TreeTells.drawn(node, frame)) {
                others.add(node);
            }
        }
        for (UiNode node : others) {
            if (markers.size() >= MARKERS) break;
            Locator.of(node, matcher).filter(l -> l.index() == null).ifPresent(markers::add);
        }
        return List.copyOf(markers.subList(0, Math.min(markers.size(), MARKERS)));
    }

    private static Optional<String> firstHeading(UiTree tree) {
        for (UiNode node : tree.all()) {
            if (WebTree.roleOf(node.className()).orElse(Role.UNKNOWN) == Role.HEADING && !node.label().isBlank()) {
                return Optional.of(node.label());
            }
        }
        return Optional.empty();
    }

    private static String lastSegment(String route) {
        String bare = RouteGuess.bare(route);
        if (bare.equals("/")) return "Home";
        int slash = bare.lastIndexOf('/');
        String last = bare.substring(slash + 1);
        if (!last.equals(RouteGuess.SLUG)) return last;
        return slash == 0 ? "Page" : bare.substring(1, slash).replace('/', ' ') + " page";
    }

    private static String said(Locator locator) {
        if (locator.name() != null) return locator.name();
        if (locator.text() != null) return locator.text();
        if (locator.holding() != null) return locator.holding();
        if (locator.id() != null) return locator.id();
        return locator.role() == null ? "input" : locator.role().id() + (locator.index() == null ? "" : " " + locator.index());
    }

    /** {@code "talk to-us!"} as {@code TalkToUs}; {@code Screen} when nothing is left. */
    static String upperCamel(String said) {
        StringBuilder name = new StringBuilder();
        for (String word : said.split("[^\\p{L}\\p{N}]+")) {
            if (word.isEmpty()) continue;
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1).toLowerCase(Locale.ROOT));
            if (name.length() >= 40) break;
        }
        String done = name.isEmpty() ? "Screen" : name.toString();
        return Character.isDigit(done.charAt(0)) ? "S" + done : done;
    }

    static String lowerCamel(String said) {
        String upper = upperCamel(said);
        return Character.toLowerCase(upper.charAt(0)) + upper.substring(1);
    }

    /** A screen's class name: {@code Screen} after one a bot's code would mistake for {@code java.lang}'s. */
    static String className(String said) {
        // One rule for every screen name, an untitled page's included (ScreenClassNames).
        return ScreenClassNames.className(upperCamel(said));
    }

    /** An input's field name: {@code Input} after a Java keyword ({@code new}, {@code default}). */
    static String fieldName(String said) {
        String name = lowerCamel(said);
        return SourceVersion.isKeyword(name) ? name + "Input" : name;
    }

    /**
     * The inputs of {@code screen} that are another's control, as {@link Locator#inputs} now folds them: each of
     * {@code elements} (its inputs' elements, by field) found alone in {@code tree}, nested in or around another's node
     * of its name. {@code leads} says where each field's ways go (a field with none leads nowhere known). The one
     * {@link Locator#inputs} folds goes, unless only it leads somewhere: then the other goes. When both lead somewhere,
     * one control pressed twice, the one whose places the other's cover goes, the folded one first; a pair that leads
     * apart is left as it is.
     */
    public static List<SameInput> sameInputs(String screen, UiTree tree, Map<String, Element> elements,
                                             Map<String, Set<String>> leads) {
        ElementMatch.Matcher matcher = ElementMatch.in(tree);
        Map<String, UiNode> nodes = new LinkedHashMap<>();
        elements.forEach((field, element) -> {
            List<UiNode> hits = matcher.matches(element);
            if (hits.size() == 1 && Locator.acted(hits.getFirst())) nodes.put(field, hits.getFirst());
        });
        List<SameInput> same = new ArrayList<>();
        Set<String> gone = new HashSet<>();
        for (Map.Entry<String, UiNode> one : nodes.entrySet()) {
            for (Map.Entry<String, UiNode> other : nodes.entrySet()) {
                String a = one.getKey();
                String b = other.getKey();
                if (a.equals(b) || gone.contains(a) || gone.contains(b) || !Locator.folded(one.getValue(), matcher)
                        || !nested(one.getValue(), other.getValue(), matcher)) {
                    continue;
                }
                Set<String> aTo = leads.getOrDefault(a, Set.of());
                Set<String> bTo = leads.getOrDefault(b, Set.of());
                String drop;
                if (aTo.isEmpty() || bTo.isEmpty()) drop = aTo.isEmpty() ? a : b;
                else if (bTo.containsAll(aTo)) drop = a;
                else if (aTo.containsAll(bTo)) drop = b;
                else continue;
                gone.add(drop);
                same.add(new SameInput(screen, drop, drop.equals(a) ? b : a));
            }
        }
        return List.copyOf(same);
    }

    /** Whether {@code one} and {@code other} are one control: either inside the other, both of one name. */
    private static boolean nested(UiNode one, UiNode other, ElementMatch.Matcher matcher) {
        if (one == other || !one.label().strip().equalsIgnoreCase(other.label().strip())) return false;
        return inside(one, other, matcher) || inside(other, one, matcher);
    }

    private static boolean inside(UiNode node, UiNode outer, ElementMatch.Matcher matcher) {
        for (UiNode up = matcher.parentOf(node); up != null; up = matcher.parentOf(up)) {
            if (up == outer) return true;
        }
        return false;
    }

    /** {@code name}, or with the first number from 2 that makes it none of {@code taken}. */
    static String unique(String name, Set<String> taken) {
        if (!taken.contains(name)) return name;
        for (int n = 2; ; n++) {
            if (!taken.contains(name + n)) return name + n;
        }
    }
}
