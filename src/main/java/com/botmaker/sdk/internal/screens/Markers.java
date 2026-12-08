// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Finder;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.ScreenPart;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What tells a screen or a look: pictures that all show, pictures none of which may show, words that all show, each
 * in its area, and an app's elements that all show in the screen's tree. The one rule every reader of the map tells a
 * screen by — a walk, {@code Navigate.isOn}, the assistant's tools and the audit.
 *
 * <p>A screen's set is its parts that mark and those absent from it ({@link #of(MapScreen)}), with what its setup
 * still names the old way (2026-11-02): a marking button is found by any of its looks, one group of {@link #either}.
 *
 * @param shown          pictures that all show; empty: no picture tells it
 * @param absent         pictures none of which may show
 * @param texts          words that all show, each read in its area
 * @param elements       elements the screen's tree holds, each once or more
 * @param picked         elements the screen's tree holds picked ({@link State#SELECTED}): an app's tab button, which
 *                       shows on every tab and tells only its own picked
 * @param either         groups of pictures, one of each showing: a marking button's looks
 * @param absentTexts    words none of which may be read, each in its area
 * @param absentElements elements the screen's tree may not hold
 * @param route          a website's page: the path pattern the page is at ({@link Routes}); null for none
 * @param looks          sets that tell it as well, one per look with markers ({@code ScreenVariant}): the same page
 *                       drawn otherwise on another device, its title moved (2026-12-05). Each holds the screen's absent
 *                       markers too; it shows when its own set or any of these does
 */
public record Markers(List<ImageTemplate> shown, List<ImageTemplate> absent, List<Caption> texts,
                      List<Element> elements, List<Element> picked, List<List<ImageTemplate>> either,
                      List<Caption> absentTexts, List<Element> absentElements, String route, List<Markers> looks) {

    /** Every kind of marker, told by no look. */
    public Markers(List<ImageTemplate> shown, List<ImageTemplate> absent, List<Caption> texts,
                   List<Element> elements, List<Element> picked, List<List<ImageTemplate>> either,
                   List<Caption> absentTexts, List<Element> absentElements, String route) {
        this(shown, absent, texts, elements, picked, either, absentTexts, absentElements, route, List.of());
    }

    /** Every kind of marker, at no route: a screen of no website. */
    public Markers(List<ImageTemplate> shown, List<ImageTemplate> absent, List<Caption> texts,
                   List<Element> elements, List<Element> picked, List<List<ImageTemplate>> either,
                   List<Caption> absentTexts, List<Element> absentElements) {
        this(shown, absent, texts, elements, picked, either, absentTexts, absentElements, null);
    }

    public Markers {
        shown = shown == null ? List.of() : List.copyOf(shown);
        absent = absent == null ? List.of() : List.copyOf(absent);
        texts = texts == null ? List.of() : List.copyOf(texts);
        elements = elements == null ? List.of() : List.copyOf(elements);
        picked = picked == null ? List.of() : List.copyOf(picked);
        either = either == null ? List.of() : either.stream().filter(group -> !group.isEmpty()).map(List::copyOf)
                .toList();
        absentTexts = absentTexts == null ? List.of() : List.copyOf(absentTexts);
        absentElements = absentElements == null ? List.of() : List.copyOf(absentElements);
        route = route == null || route.isBlank() ? null : route;
        looks = looks == null ? List.of() : looks.stream().filter(Markers::any).toList();
    }

    /** Pictures, words and elements, some picked; nothing in groups, nothing but pictures absent. */
    public Markers(List<ImageTemplate> shown, List<ImageTemplate> absent, List<Caption> texts,
                   List<Element> elements, List<Element> picked) {
        this(shown, absent, texts, elements, picked, List.of(), List.of(), List.of());
    }

    /** Pictures, words and elements, none of them picked. */
    public Markers(List<ImageTemplate> shown, List<ImageTemplate> absent, List<Caption> texts,
                   List<Element> elements) {
        this(shown, absent, texts, elements, List.of());
    }

    /** Pictures and words, no element. */
    public Markers(List<ImageTemplate> shown, List<ImageTemplate> absent, List<Caption> texts) {
        this(shown, absent, texts, List.of());
    }

    /** Pictures only, no words. */
    public Markers(List<ImageTemplate> shown, List<ImageTemplate> absent) {
        this(shown, absent, List.of());
    }

    /**
     * What tells {@code screen}: its parts that mark or are absent, what its setup names, and for a tab its way in's
     * button picked, when that way in is the button itself. One the host reads names it by reference, so {@link
     * ScreenGraph#markers} finds it instead.
     */
    public static Markers of(MapScreen screen) {
        return of(screen, screen.isTab() && screen.fromInput() instanceof Button tab ? tab : null);
    }

    /**
     * What tells {@code screen}, a tab told by {@code tab} picked; null for none. A tab button of an app is picked in
     * the tree; one found by its picture, in its {@link State#SELECTED} looks.
     */
    public static Markers of(MapScreen screen, Button tab) {
        Sets sets = new Sets(screen);
        Selection selection = Selection.of(screen);
        if (tab != null && tab.isElement()) sets.picked.add(tab.element());
        else if (tab != null) {
            sets.tabbed.addAll(selectedLooks(tab));
            sets.shown.addAll(sets.tabbed);
        }
        if (selection.tab() != null && !selection.tab().equals(tab)) {
            if (selection.tab().isElement()) sets.picked.add(selection.tab().element());
            else {
                sets.tabbed.addAll(selection.shown());
                sets.shown.addAll(selection.shown());
            }
        }
        sets.absent.addAll(selection.absent());
        return sets.markers();
    }

    private static List<ImageTemplate> selectedLooks(Button button) {
        return button.looks().stream().filter(look -> look.state() == State.SELECTED).map(Look::picture).toList();
    }

    /**
     * What a screen's selected tab ({@code Setup.selected}) adds to what tells it (spec 2026-12-07): the tab's
     * {@link State#SELECTED} looks show, and those of the other tabs of its group are away. Its group's parts tell
     * no screen of their own, as every screen with the group shows them.
     *
     * @param tab    the selected button; null for none
     * @param shown  its selected looks
     * @param absent the selected looks of its group's other buttons
     */
    public record Selection(Button tab, List<ImageTemplate> shown, List<ImageTemplate> absent) {

        static final Selection NONE = new Selection(null, List.of(), List.of());

        /** What {@code screen}'s selected tab adds; {@link #NONE} when it selects none, or a part that is no button. */
        public static Selection of(MapScreen screen) {
            // The tab as the screen holds it: an editor reads Groups.NAV_BAR.home as a reference to that part.
            Optional<PartKey> held = screen.keyOf(screen.setup().selected());
            if (held.isEmpty() || !(screen.input(held.get()).orElse(null) instanceof Button tab)) return NONE;
            List<ImageTemplate> absent = new ArrayList<>();
            if (held.get() instanceof PartKey.OfGroup(String group, String field)) {
                screen.groups().get(group).inputs().forEach((other, input) -> {
                    if (!other.equals(field) && input instanceof Button button && !button.isElement()) {
                        absent.addAll(selectedLooks(button));
                    }
                });
            }
            return new Selection(tab, tab.isElement() ? List.of() : selectedLooks(tab), absent);
        }
    }

    public static Markers of(ScreenVariant look) {
        return new Markers(look.markers(), look.absent());
    }

    /**
     * Whether {@code part} is a marking input that shows only at times ({@code occasional}, or with a {@code when}):
     * no screen's set requires it, and a set written back as parts leaves its marking as it is.
     */
    static boolean marksAtTimes(ScreenPart part) {
        boolean absent = switch (part) {
            case Button b -> b.isAbsent();
            default -> false;
        };
        return part instanceof Input input && !absent && (input.isOccasional() || input.when() != null);
    }

    /** A screen's set as it is gathered: its setup's lists, then each part's. */
    private static final class Sets {
        final List<ImageTemplate> shown;
        final List<ImageTemplate> absent;
        final List<Caption> texts;
        final List<Element> elements;
        final List<Element> picked = new ArrayList<>();
        /** The tab's own button, picked, as its pictures: every look of a tab needs it too. */
        final List<ImageTemplate> tabbed = new ArrayList<>();
        final List<List<ImageTemplate>> either = new ArrayList<>();
        final List<Caption> absentTexts = new ArrayList<>();
        final List<Element> absentElements = new ArrayList<>();
        final String route;
        final List<ScreenVariant> looks;

        Sets(MapScreen screen) {
            route = screen.setup().route();
            looks = screen.variants().stream().filter(ScreenVariant::tellsScreen).toList();
            // The screen's parts only: the setup names none. A group's parts show on every screen with it and tell
            // none of them.
            shown = new ArrayList<>();
            absent = new ArrayList<>();
            texts = new ArrayList<>();
            elements = new ArrayList<>();
            screen.parts().values().forEach(this::add);
        }

        private void add(ScreenPart part) {
            // A marking input that shows only at times tells nothing while it is away: never a required marker.
            if (marksAtTimes(part)) return;
            switch (part) {
                case Mark m when m.picture() != null -> (m.isAbsent() ? absent : shown).add(m.picture());
                case Mark m when m.caption() != null -> (m.isAbsent() ? absentTexts : texts).add(m.caption());
                case Mark m when m.element() != null -> (m.isAbsent() ? absentElements : elements).add(m.element());
                case Button b when b.isElement() && (b.isMarking() || b.isAbsent()) ->
                        (b.isAbsent() ? absentElements : elements).add(b.element());
                case Button b when b.by() instanceof Finder.Words(Caption words) && (b.isMarking() || b.isAbsent()) ->
                        (b.isAbsent() ? absentTexts : texts).add(words);
                case Button b when b.isMarking() -> {
                    List<ImageTemplate> looks = b.allLooks().stream().map(Look::picture).toList();
                    if (looks.size() == 1) shown.add(looks.getFirst());
                    else either.add(looks);
                }
                case Button b when b.isAbsent() -> b.allLooks().stream().map(Look::picture).forEach(absent::add);
                case Readout r when r.isMarking() || r.isAbsent() ->
                        (r.isAbsent() ? absentElements : elements).add(r.element());
                default -> {}
            }
        }

        Markers markers() {
            // A standalone look tells the screen too, the screen's absent markers still away and a tab's button still
            // picked.
            List<Markers> told = looks.stream().map(look -> new Markers(joined(look.markers(), tabbed),
                    joined(absent, look.absent()), List.of(), List.of(), picked, List.of(), absentTexts,
                    absentElements, route)).toList();
            return new Markers(shown, absent, texts, elements, picked, either, absentTexts, absentElements, route,
                    told);
        }

        private static List<ImageTemplate> joined(List<ImageTemplate> a, List<ImageTemplate> b) {
            List<ImageTemplate> all = new ArrayList<>(a);
            all.addAll(b);
            return all;
        }
    }

    /** This set with {@code shown} and {@code absent} as its pictures, the rest as it is. */
    public Markers withPictures(List<ImageTemplate> shown, List<ImageTemplate> absent) {
        List<Markers> told = looks.stream().map(look -> new Markers(look.shown, swapped(look.absent, this.absent, absent),
                look.texts, look.elements, look.picked, look.either, look.absentTexts, look.absentElements, look.route))
                .toList();
        return new Markers(shown, absent, texts, elements, picked, either, absentTexts, absentElements, route, told);
    }

    /** This set with {@code elements} the tree holds and {@code absentElements} it may not hold instead of its own. */
    public Markers withElements(List<Element> elements, List<Element> absentElements) {
        List<Markers> told = looks.stream().map(look -> new Markers(look.shown, look.absent, look.texts, look.elements,
                look.picked, look.either, look.absentTexts, swapped(look.absentElements, this.absentElements,
                absentElements), look.route)).toList();
        return new Markers(shown, absent, texts, elements, picked, either, absentTexts, absentElements, route, told);
    }

    /** A look's {@code held}, which starts with the screen's {@code was}, starting with {@code now} instead. */
    private static <T> List<T> swapped(List<T> held, List<T> was, List<T> now) {
        List<T> all = new ArrayList<>(now);
        all.addAll(held.subList(Math.min(was.size(), held.size()), held.size()));
        return all;
    }

    /** This set with {@code texts} as its words, the rest as it is. */
    public Markers withTexts(List<Caption> texts) {
        return new Markers(shown, absent, texts, elements, picked, either, absentTexts, absentElements, route, looks);
    }

    /** Whether its own set names anything: at least one marker, a picture, words, an element or a website's route. */
    private boolean own() {
        return !shown.isEmpty() || !texts.isEmpty() || !elements.isEmpty() || !picked.isEmpty() || !either.isEmpty()
                || route != null;
    }

    /** Whether anything tells it: its own markers or a look's. */
    public boolean any() {
        return own() || !looks.isEmpty();
    }

    /** How many things tell it, each picture, group, words and element once: of two sets shown, the larger wins. */
    public int size() {
        return keys().size();
    }

    /**
     * What tells it, each named once: a picture by its id, a group by its ids joined with {@code |}, words as said and
     * an element by what finds it. One set holds another's when its keys hold all of them.
     */
    public Set<String> keys() {
        if (own()) return ownKeys();
        // A screen only its looks tell is named by theirs: no keys would read as held by every other set.
        Set<String> keys = new LinkedHashSet<>();
        looks.forEach(look -> keys.addAll(look.keys()));
        return keys;
    }

    /** What its own set names, as {@link #keys} names it. */
    private Set<String> ownKeys() {
        Set<String> keys = new LinkedHashSet<>(ids(shown));
        either.forEach(group -> keys.add(String.join("|", ids(group))));
        texts.forEach(words -> keys.add(words.said()));
        elements.forEach(element -> keys.add(ElementMatch.named(element)));
        picked.forEach(element -> keys.add(ElementMatch.named(element) + " picked"));
        if (route != null) keys.add("route " + route);
        return keys;
    }

    /** What tells it apart, each named once as {@link #keys} names it: absent pictures, words and elements. */
    public Set<String> absentKeys() {
        Set<String> keys = new LinkedHashSet<>(ids(absent));
        absentTexts.forEach(words -> keys.add(words.said()));
        absentElements.forEach(element -> keys.add(ElementMatch.named(element)));
        return keys;
    }

    /**
     * Its markers as a reply names them: {@code shop_title + shop_tab|shop_tab_on + "Shop" + element "Battery" + wifi
     * picked}.
     */
    public String ids() {
        return String.join(" + ", keys());
    }

    /** Whether {@code other} holds the same pictures, by id, and the same words and elements, in the same order. */
    public boolean same(Markers other) {
        return ids(shown).equals(ids(other.shown)) && ids(absent).equals(ids(other.absent))
                && either.stream().map(Markers::ids).toList().equals(other.either.stream().map(Markers::ids).toList())
                && texts.equals(other.texts) && elements.equals(other.elements) && picked.equals(other.picked)
                && absentTexts.equals(other.absentTexts) && absentElements.equals(other.absentElements)
                && Objects.equals(route, other.route)
                && looks.stream().map(Markers::said).toList().equals(other.looks.stream().map(Markers::said).toList());
    }

    private static List<String> ids(List<ImageTemplate> pictures) {
        return pictures.stream().map(ImageTemplate::id).toList();
    }

    /** Its markers and what tells it apart as a reply names them: {@code shop_title + shop_tab, not gems}. */
    public String said() {
        Set<String> not = absentKeys();
        List<String> sets = new ArrayList<>();
        if (own()) sets.add(String.join(" + ", ownKeys()));
        looks.forEach(look -> sets.add(look.ids()));
        String told = String.join(" or ", sets);
        return (told.isEmpty() ? "no marker" : told) + (not.isEmpty() ? "" : ", not " + String.join(", ", not));
    }

    /** Its markers, its groups' pictures and its absent pictures, each once. */
    public List<ImageTemplate> pictures() {
        Map<String, ImageTemplate> all = new LinkedHashMap<>();
        for (ImageTemplate p : shown) all.putIfAbsent(p.id(), p);
        for (List<ImageTemplate> group : either) for (ImageTemplate p : group) all.putIfAbsent(p.id(), p);
        for (ImageTemplate p : absent) all.putIfAbsent(p.id(), p);
        for (Markers look : looks) for (ImageTemplate p : look.pictures()) all.putIfAbsent(p.id(), p);
        return List.copyOf(all.values());
    }

    /**
     * Whether the frame {@code found} and {@code read} answer for shows it: every marker found, a picture of each group,
     * no absent picture found, every one of its words read and none of its absent words. Its elements need the
     * screen's tree, which only {@link #on(Reach, BufferedImage)} reads: a set with elements is never on here, nor one
     * with a route, which only the page says.
     */
    public boolean on(Predicate<ImageTemplate> found, Predicate<Caption> read) {
        return ownOn(found, read) || looks.stream().anyMatch(look -> look.on(found, read));
    }

    private boolean ownOn(Predicate<ImageTemplate> found, Predicate<Caption> read) {
        return own() && elements.isEmpty() && picked.isEmpty() && absentElements.isEmpty() && route == null
                && shown.stream().allMatch(found) && either.stream().allMatch(group -> group.stream().anyMatch(found))
                && absent.stream().noneMatch(found) && texts.stream().allMatch(read)
                && absentTexts.stream().noneMatch(read);
    }

    /** Whether {@code frame} shows it, by {@code reach}. */
    public boolean on(Reach reach, BufferedImage frame) {
        return onEach(reach, List.of(this), frame).getFirst();
    }

    /**
     * For each of {@code sets}, whether {@code frame} shows it: every picture of them looked for once, all on that one
     * frame, so a picture shared by several sets costs one match. A marker is looked for near its place
     * ({@link Reach#findEachNear}); an absent picture anywhere, as one shown elsewhere still tells the screens apart.
     */
    public static List<Boolean> onEach(Reach reach, List<Markers> sets, BufferedImage frame) {
        return onEach(reach, sets, frame, true);
    }

    /**
     * {@link #onEach}, each marker looked for over the whole frame unless {@code near}: a window whose shape changed
     * since the cut (its UI pinned to the edges) shows its titles away from their places. The whole frame costs many
     * times more, so it is the fallback when no set shows near.
     *
     * <p>Elements are found in the one tree read for the frame ({@link Reach#elements}), after the pictures and only
     * for a set they leave in. Words are read last, and only for a set the rest leaves in: reading costs many times a
     * picture's look, so the pictures decide whenever they can. Words several sets name are read once.
     */
    public static List<Boolean> onEach(Reach reach, List<Markers> sets, BufferedImage frame, boolean near) {
        return onEach(reach, sets, frame, near, false);
    }

    /**
     * {@link #onEach}, near, each marker colour misses then looked for by the picture model when a relit screen shows
     * it ({@link Reach#relitEach}): the last look of a walk that found no screen by colour, so the model never runs
     * while one shows.
     */
    public static List<Boolean> onEachRelit(Reach reach, List<Markers> sets, BufferedImage frame) {
        return onEach(reach, sets, frame, true, true);
    }

    private static List<Boolean> onEach(Reach reach, List<Markers> sets, BufferedImage frame, boolean near,
                                        boolean relit) {
        if (sets.stream().allMatch(set -> set.looks.isEmpty())) return ownEach(reach, sets, frame, near, relit);
        // Each set and its looks are looked for together, on the one frame, and a set shows when any of them does.
        List<Markers> flat = new ArrayList<>();
        for (Markers set : sets) {
            flat.add(set.withLooks(List.of()));
            flat.addAll(set.looks);
        }
        List<Boolean> on = ownEach(reach, flat, frame, near, relit);
        List<Boolean> shown = new ArrayList<>();
        int at = 0;
        for (Markers set : sets) {
            boolean any = false;
            for (int i = 0; i <= set.looks.size(); i++) any |= on.get(at++);
            shown.add(any);
        }
        return shown;
    }

    private Markers withLooks(List<Markers> looks) {
        return new Markers(shown, absent, texts, elements, picked, either, absentTexts, absentElements, route, looks);
    }

    private static List<Boolean> ownEach(Reach reach, List<Markers> sets, BufferedImage frame, boolean near,
                                         boolean relit) {
        Map<String, ImageTemplate> markers = new LinkedHashMap<>();
        Map<String, ImageTemplate> absents = new LinkedHashMap<>();
        for (Markers set : sets) {
            for (ImageTemplate p : set.shown) markers.putIfAbsent(p.id(), p);
            for (List<ImageTemplate> group : set.either) for (ImageTemplate p : group) markers.putIfAbsent(p.id(), p);
            for (ImageTemplate p : set.absent) absents.putIfAbsent(p.id(), p);
        }
        List<ImageTemplate> looked = List.copyOf(markers.values());
        Map<String, Boolean> byColour = looked.isEmpty() ? Map.of() : seen(markers,
                near ? reach.findEachNear(looked, frame) : reach.findEach(looked, frame));
        Map<String, Boolean> shownNear = relit ? relitToo(reach, looked, byColour, frame) : byColour;
        // An absent picture is away only when it scores well under the confidence: a shade over the screen dims it.
        List<Boolean> mayShow = absents.isEmpty() ? List.of() : reach.mayShowEach(List.copyOf(absents.values()), frame);
        List<String> absentIds = new ArrayList<>(absents.keySet());
        Map<String, Boolean> anywhere = new HashMap<>();
        for (int i = 0; i < absentIds.size(); i++) anywhere.put(absentIds.get(i), mayShow.get(i));
        Map<Element, Boolean> inTree = new IdentityHashMap<>();
        Map<Element, Boolean> pickedInTree = new IdentityHashMap<>();
        // Words a read failed on are unknown: neither a marker that shows nor an absent one that is away.
        Map<Caption, Answer> read = new HashMap<>();
        Predicate<ImageTemplate> found = p -> shownNear.getOrDefault(p.id(), false);
        Predicate<Element> held = element -> inTree.computeIfAbsent(element, e -> !reach.elements(e, frame).isEmpty());
        Predicate<Caption> said = words -> read.computeIfAbsent(words, w -> reach.shows(w, frame)) == Answer.YES;
        Predicate<Caption> away = words -> read.computeIfAbsent(words, w -> reach.shows(w, frame)) == Answer.NO;
        // A website's page says where it is: asked once, for every set with a route.
        Optional<String> path = sets.stream().anyMatch(set -> set.route != null) ? reach.path() : Optional.empty();
        return sets.stream().map(set -> set.any()
                && (set.route == null || path.filter(at -> Routes.matches(set.route, at)).isPresent())
                && set.shown.stream().allMatch(found)
                && set.either.stream().allMatch(group -> group.stream().anyMatch(found))
                && set.absent.stream().noneMatch(p -> anywhere.getOrDefault(p.id(), false))
                && set.elements.stream().allMatch(held)
                && set.absentElements.stream().noneMatch(held)
                && set.picked.stream().allMatch(element -> pickedInTree.computeIfAbsent(element,
                        e -> reach.elements(e, frame).stream()
                                .anyMatch(node -> ElementMatch.state(node) == State.SELECTED)))
                && set.texts.stream().allMatch(said)
                && set.absentTexts.stream().allMatch(away)).toList();
    }

    /** {@code shown}, each picture of {@code looked} it misses found by the picture model when the model finds it. */
    private static Map<String, Boolean> relitToo(Reach reach, List<ImageTemplate> looked, Map<String, Boolean> shown,
                                                 BufferedImage frame) {
        List<ImageTemplate> missed = looked.stream().filter(p -> !shown.getOrDefault(p.id(), false)).toList();
        if (missed.isEmpty()) return shown;
        List<Optional<Reach.Found>> found = reach.relitEach(missed, frame);
        Map<String, Boolean> both = new HashMap<>(shown);
        for (int i = 0; i < missed.size(); i++) if (found.get(i).isPresent()) both.put(missed.get(i).id(), true);
        return both;
    }

    private static Map<String, Boolean> seen(Map<String, ImageTemplate> pictures, List<Optional<Rect>> found) {
        List<String> ids = new ArrayList<>(pictures.keySet());
        Map<String, Boolean> seen = new HashMap<>();
        for (int i = 0; i < ids.size(); i++) seen.put(ids.get(i), found.get(i).isPresent());
        return seen;
    }
}
