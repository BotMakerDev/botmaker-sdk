// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.internal.screens.Conditions;
import com.botmaker.sdk.internal.screens.InputStatus;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Edge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What a <em>Keep exploring</em> run presses next, over the map it plays (split from {@link ExploreLoop},
 * 2026-11-21): the ways and inputs it tried this run, the ways not on their screen when it looked, and from those the
 * way to press here, the inputs left here and the screen to walk to.
 */
final class Chooser {

    private final ExploreLoop.Play play;
    /** Whether a stop is parked on a place: it is not pressed until one is fixed. */
    private final Predicate<String> avoided;
    private ScreenGraph map;

    private final Set<String> tried = new HashSet<>();
    /** The ways refused for want of a verdict, each with the input it presses: pressed once it has one. */
    private final Map<String, InputName> awaiting = new HashMap<>();
    /**
     * The ways and inputs whose button was not on their screen when the run looked, this run: absent is not tried, so
     * each is looked for again once the run reaches its screen again, and is tried only when absent that second time
     * too. Never restored: a restarted run looks again.
     */
    private final Set<String> notSeen = new HashSet<>();
    /** Why each input tried was never pressed, the last time it was: greyed out, locked, gone before the press. */
    private final Map<String, String> missed = new HashMap<>();
    /** Those of {@link #notSeen} looked for on this visit of the screen the run is on: not looked for again on it. */
    private final Set<String> notSeenHere = new HashSet<>();
    /** The last screen of the map a round was on, a frame no screen matched skipped; null before the first. */
    private String lastScreen;

    Chooser(ScreenGraph map, ExploreLoop.Play play, Predicate<String> avoided) {
        this.map = map;
        this.play = play;
        this.avoided = avoided;
    }

    /** Chooses over {@code map} from now on: the bot was loaded again. */
    void use(ScreenGraph map) {
        this.map = map;
        awaiting.values().removeIf(name -> !map.untagged().contains(name));
    }

    /** The ways and inputs tried this run, by key, as a run's memory keeps them. */
    Set<String> tried() {
        return Collections.unmodifiableSet(tried);
    }

    /** Takes back {@code keys}, tried by the run a restart goes on from. */
    void triedBefore(Collection<String> keys) {
        tried.addAll(keys);
    }

    /** Keeps {@code why} the try of the input {@code key} pressed nothing. */
    void missed(String key, String why) {
        missed.put(key, why);
    }

    /** The input {@code key} was pressed. */
    void landed(String key) {
        missed.remove(key);
    }

    /** Whether {@code key}, a way or an input, was tried this run. */
    boolean tried(String key) {
        return tried.contains(key) || awaiting.containsKey(key);
    }

    /** Sets the way {@code key} aside until a reloaded map gives {@code name}, the input it presses, a verdict. */
    void awaitVerdict(String key, InputName name) {
        awaiting.put(key, name);
    }

    /** Counts {@code key}, a way or an input, as tried: it is not pressed again this run. */
    void tryOnce(String key) {
        tried.add(key);
    }

    /**
     * The run is on {@code screen} (null: on none of the map). A screen left for another and reached again is looked
     * at afresh: its ways and inputs not seen are looked for again. A frame no screen matched between two of the same one is no
     * visit elsewhere.
     */
    void visit(String screen) {
        if (screen != null && !screen.equals(lastScreen)) notSeenHere.clear();
        if (screen != null) lastScreen = screen;
    }

    /** Whether {@code screen} has a way or an input left that was looked for on this visit and not seen. */
    boolean hidden(String screen) {
        return notSeenHere.stream().anyMatch(key -> key.startsWith(screen + "."));
    }

    /** What {@code screen} shows changed, its list scrolled on: what was not seen on it is looked for afresh. */
    void lookAgain(String screen) {
        String on = screen + ".";
        notSeen.removeIf(key -> key.startsWith(on) && !tried.contains(key));
        notSeenHere.removeIf(key -> key.startsWith(on));
    }

    /**
     * No screen to leave for, so none to come back from: the ways and inputs not seen here are tried, not waited on. False when
     * there were none.
     */
    boolean giveUpNotSeen() {
        if (notSeenHere.isEmpty()) return false;
        tried.addAll(notSeenHere);
        notSeenHere.clear();
        return true;
    }

    /**
     * Frees {@code place} to be pressed again: the place itself and, for a crash, the way or input it names, so a fix
     * shows only once that press is made again.
     */
    void retry(StopKind kind, String place) {
        tried.remove(place);
        notSeen.remove(place);
        // A fault's place is the crash's when a crash raised it.
        String press = kind == StopKind.CRASH || kind == StopKind.FAULT ? ExploreLoop.pressOf(place) : null;
        if (press != null) {
            tried.removeIf(t -> t.equals(press) || t.startsWith(press + "→"));
            notSeen.removeIf(t -> t.startsWith(press + "→"));
        }
    }

    /**
     * The first edge out of {@code screen} not tried, not avoided, open now. One the moves cannot press here (a custom
     * input, a way back with no close button seen) counts as tried, so no walk comes back for it.
     */
    Optional<Edge> untried(String screen) {
        for (Edge edge : map.edges()) {
            // One taken by waiting is not pressed: the game takes it by itself (untriedEdge leaves it out).
            if (!edge.from().equals(screen) || !untriedEdge(edge)) continue;
            String key = ExploreLoop.key(edge);
            if (notSeenHere.contains(key)) continue;
            if (open(edge)) return Optional.of(edge);
            // Not there now: looked for again on the next visit, tried once absent then too.
            if (notSeen.add(key)) notSeenHere.add(key);
            else tried.add(key);
        }
        return Optional.empty();
    }

    /** Whether {@code edge} is a way the run still presses: not on its own, not tried, not avoided, its when holding. */
    boolean untriedEdge(Edge edge) {
        String key = ExploreLoop.key(edge);
        // An unknown never closes a way: one behind a fact not read yet is pressed, as the screen map asks it.
        return !edge.onItsOwn() && !tried(key) && !avoided.test(key) && Conditions.holds(edge.when());
    }

    /** How many ways out of {@code screen} wait for their condition to hold: it says no now. */
    long waiting(String screen) {
        return map.edges().stream().filter(e -> e.from().equals(screen) && !e.onItsOwn()
                && !tried(ExploreLoop.key(e)) && !avoided.test(ExploreLoop.key(e))
                && Conditions.answer(e.when()) == Answer.NO).count();
    }

    private boolean open(Edge edge) {
        try {
            return play.open(edge);
        } catch (RuntimeException e) {
            ExploreLoop.rethrowStop(e);
            return true;
        }
    }

    /**
     * The inputs of {@code screen} the run presses itself, in the map's order ({@link ScreenGraph#left}: untried or
     * failed, information last): no way, free, not pressed yet this run, however it is found. One the bot's code presses
     * ({@code Custom}) is Claude's. A failed one is pressed again once a run: what failed may have been the page's, or
     * an older run's judging.
     */
    List<String> inputsLeft(String screen) {
        MapScreen on = map.screen(screen).orElse(null);
        if (on == null) return List.of();
        return map.left(screen).stream().filter(field -> ruledOut(on, screen, field).isEmpty()).toList();
    }

    /** What keeps the run from pressing {@code field} of {@code screen}, {@code on}, itself; empty when nothing does. */
    private Optional<String> ruledOut(MapScreen on, String screen, String field) {
        String key = screen + "." + field;
        if (!(on.inputs().get(field) instanceof Button button)) return Optional.of("not a button");
        Verdict verdict = map.verdict(button);
        if (!(verdict instanceof Verdict.Free)) return Optional.of("verdict " + verdict);
        if (map.edges().stream().anyMatch(e -> e.from().equals(screen) && e.field().filter(field::equals).isPresent())) {
            return Optional.of("already a way");
        }
        if (notSeen.contains(key) && tried.contains(key)) return Optional.of(NOT_SEEN);
        if (tried.contains(key)) return Optional.of("tried this run");
        return avoided.test(key) ? Optional.of("waits on a parked stop") : Optional.empty();
    }

    /** Why a button the run looked for on its screen was not pressed. */
    static final String NOT_SEEN = "not on the screen when looked for";

    /** The first of {@link #inputsLeft} the game shows now: one not there is looked for again on the next visit. */
    Optional<String> input(String screen) {
        return inputsLeft(screen).stream().filter(field -> shows(screen, field)).findFirst();
    }

    /**
     * Whether the game shows {@code field} of {@code screen}, the screen it is on. One a tree finds is taken as shown:
     * its press looks for it. Any other is looked for once a visit: absent, it is no press, and the second time it
     * counts as tried.
     */
    boolean shows(String screen, String field) {
        MapScreen on = map.screen(screen).orElse(null);
        if (on == null || !(on.inputs().get(field) instanceof Button button)) return false;
        if (button.element() != null) return true;
        String key = screen + "." + field;
        if (notSeenHere.contains(key)) return false;
        if (play.shows(button)) {
            notSeen.remove(key);
            return true;
        }
        if (notSeen.add(key)) notSeenHere.add(key);
        else tried.add(key);
        return false;
    }

    /**
     * Why {@code field} of {@code screen} was not pressed this run, by what the map and the run's looks say; empty for
     * one that was pressed, or whose part the map knows.
     */
    Optional<String> notPressed(String screen, String field) {
        MapScreen on = map.screen(screen).orElse(null);
        if (on == null || !(on.inputs().get(field) instanceof Button button)) return Optional.empty();
        InputStatus status = map.status(screen, field);
        if (status == InputStatus.LINKED || status == InputStatus.STAYS) return Optional.empty();
        Verdict verdict = map.verdict(button);
        if (verdict instanceof Verdict.Never(String why)) return Optional.of("never pressed: " + why);
        if (verdict instanceof Verdict.Spends) return Optional.of("it spends");
        if (verdict instanceof Verdict.None) return Optional.of("no verdict");
        String key = screen + "." + field;
        if (notSeen.contains(key)) return Optional.of(NOT_SEEN);
        if (missed.containsKey(key)) return Optional.of(missed.get(key));
        if (tried.contains(key)) return Optional.empty();
        return Optional.of(avoided.test(key) ? "waits on a parked stop" : "the run did not get to it");
    }

    /**
     * Why the run presses no input on {@code screen}: each input the map still counts as left, with what rules it out,
     * for the line a run that idles there says once.
     */
    String whyNoInput(String screen) {
        MapScreen on = map.screen(screen).orElse(null);
        if (on == null) return "the map holds no such screen";
        List<String> fields = map.left(screen);
        if (fields.isEmpty()) {
            List<String> all = new ArrayList<>();
            for (String field : map.fields(screen)) all.add(field + " " + map.status(screen, field));
            return "the map counts no input left on it; its fields: " + (all.isEmpty() ? "none" : all);
        }
        return String.join("; ", fields.stream()
                .map(field -> field + ": " + ruledOut(on, screen, field).orElse("pressable")).toList());
    }

    /** What the run still presses itself on {@code screen}: its ways not tried, then its inputs left, by name. */
    List<String> left(String screen) {
        List<String> left = new ArrayList<>();
        map.edges().stream().filter(e -> e.from().equals(screen) && untriedEdge(e)).forEach(e -> left.add(e.label()));
        left.addAll(inputsLeft(screen));
        return left;
    }

    /**
     * The screen the run walks to from {@code screen}: the map's next to explore ({@link ScreenGraph#nextToExplore}),
     * nearest first, among the screens {@code also} lets through with work the run does itself there, an input
     * {@link ScreenGraph#left} or a way not taken this run (a done screen's ways are still taken once a run, which
     * proves them); not {@code screen}, and never one only a way {@code refused} names reaches.
     */
    Optional<String> next(String screen, Predicate<String> also, Predicate<ScreenGraph.Edge> refused) {
        // One no way reaches from here comes last in the map's order: then none is reached, and the run waits here.
        return map.nextToExplore(Optional.of(screen), to -> !to.equals(screen) && also.test(to) && hasWork(to)
                        && map.pathTo(screen, to, edge -> !refused.test(edge)).isPresent())
                // Not through a way not on the screen now.
                .filter(to -> map.pathTo(screen, to, edge -> !notSeenHere.contains(ExploreLoop.key(edge))
                        && !refused.test(edge)).isPresent());
    }

    /** Whether the run has work of its own on {@code screen}: a way not taken this run, or an input it presses. */
    private boolean hasWork(String screen) {
        // A website's input the run presses itself is work too: a dialog's button is no edge until pressed.
        return map.edges().stream().anyMatch(e -> e.from().equals(screen) && untriedEdge(e))
                || !inputsLeft(screen).isEmpty();
    }
}
