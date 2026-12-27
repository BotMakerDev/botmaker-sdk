// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.internal.plan.DoneRecords.Done;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.screens.Conditions;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What {@link Planner} decides from, and nothing else: the plan, the map with every action on it, the done-records with
 * their clock, and where the game is. Facts are as the goals' and actions' own checks read them. Building one reads
 * every {@code .over}, and refuses a cycle with a sentence.
 */
public final class PlanModel {

    /** A plan of one goal nothing answers, for what reads only the map's actions: a plan holds a tier. */
    public static final Plan NO_PLAN = Plan.of(Plan.tier(Goal.of((Condition) () -> Answer.UNKNOWN)));

    private final Plan plan;
    private final ScreenGraph map;
    private final DoneRecords records;
    private final String at;
    private final List<Step> actions;
    /** Each action, by identity: two fields may hold equal values, and each is its own action. */
    private final Map<Do, Step> steps = new IdentityHashMap<>();
    /** What each action is tried before, directly or through another. */
    private final Map<Do, Set<Do>> over = new IdentityHashMap<>();
    /** What a run found it could not do on arrival, by identity, and until when it leaves it be. */
    private final Map<Do, Instant> heldOff;
    /** The goals counted as met by an action that held, before anything read says so. */
    private final Set<Goal> assumedMet;

    /**
     * {@code at} is the screen the game shows; one the map does not hold is taken as the map's home, and so is an
     * overlay that opens {@link ScreenGraph#onlyByItself by itself}: a walk closes it first, whatever lies under it.
     * One an input opens is a place as any other.
     */
    public PlanModel(Plan plan, ScreenGraph map, DoneRecords records, String at) {
        this(plan, map, records, at, Map.of());
    }

    /** As {@link #PlanModel(Plan, ScreenGraph, DoneRecords, String)}, each of {@code heldOff} waiting until its time. */
    public PlanModel(Plan plan, ScreenGraph map, DoneRecords records, String at, Map<Do, Instant> heldOff) {
        this(plan, map, records, at, heldOff, Set.of());
    }

    /**
     * As {@link #PlanModel(Plan, ScreenGraph, DoneRecords, String, Map)}, each of {@code assumedMet} met whatever its
     * check says: a goal an action that held serves, its effect not read yet ({@link #assumedMet}).
     */
    public PlanModel(Plan plan, ScreenGraph map, DoneRecords records, String at, Map<Do, Instant> heldOff,
                     Set<Goal> assumedMet) {
        this.plan = Objects.requireNonNull(plan, "plan");
        this.map = Objects.requireNonNull(map, "map");
        this.records = Objects.requireNonNull(records, "records");
        this.heldOff = new IdentityHashMap<>(heldOff);
        this.assumedMet = Set.copyOf(assumedMet);
        this.at = place(map, at);
        List<Step> all = new ArrayList<>();
        map.screens().forEach((screen, held) -> held.actions().forEach((field, action) -> {
            Step step = new Step(action, screen, field);
            all.add(step);
            steps.put(action, step);
        }));
        this.actions = List.copyOf(all);
        for (Step step : actions) readOver(step.action(), new ArrayList<>());
    }

    /** This model with {@code other} for its plan: the same map, records and place. */
    public PlanModel over(Plan other) {
        return new PlanModel(other, map, records, at, heldOff, assumedMet);
    }

    /**
     * Where a round looks out from with the game on {@code at}: that screen, else, for one off {@code map} or an
     * overlay no input opens, the map's home; {@code at} itself on a map with none.
     */
    public static String place(ScreenGraph map, String at) {
        boolean aPlace = at != null && map.screen(at).isPresent() && !map.onlyByItself(at);
        return aPlace ? at : map.home().orElse(at);
    }

    /** The sentence a model over {@code map} would refuse its {@code .over}s with; empty when they make no circle. */
    public static Optional<String> overCycle(ScreenGraph map) {
        try {
            new PlanModel(NO_PLAN, map, DoneRecords.none(), null);
            return Optional.empty();
        } catch (IllegalArgumentException cycle) {
            return Optional.of(cycle.getMessage());
        }
    }

    /**
     * As {@link #overCycle}, of actions by name alone, {@code SHOP.sell}: {@code over} is each one's {@code .over}s as
     * written, so an editor asks it of a bot no run has evaluated. A name with no entry of its own ends its chain.
     */
    public static Optional<String> circle(Map<String, List<String>> over) {
        Set<String> read = new HashSet<>();
        for (String action : over.keySet()) {
            Optional<String> found = circle(over, action, new ArrayList<>(), read);
            if (found.isPresent()) return found;
        }
        return Optional.empty();
    }

    private static Optional<String> circle(Map<String, List<String>> over, String action, List<String> path,
                                           Set<String> read) {
        int from = path.indexOf(action);
        if (from >= 0) return Optional.of(circled(path.subList(from, path.size()), action));
        if (!read.add(action)) return Optional.empty();
        path.add(action);
        for (String then : over.getOrDefault(action, List.of())) {
            Optional<String> found = circle(over, then, path, read);
            if (found.isPresent()) return found;
        }
        path.removeLast();
        return Optional.empty();
    }

    /** The plan. */
    public Plan plan() {
        return plan;
    }

    /** The map. */
    public ScreenGraph map() {
        return map;
    }

    /** Where the game is. */
    public String at() {
        return at;
    }

    /** Every action on the map, in the map's order. */
    public List<Step> actions() {
        return actions;
    }

    /** The clock of the records: the time this model is read at. */
    public Clock clock() {
        return records.clock();
    }

    /** Until when the run leaves {@code step} be, having found it could not do it; empty when it does not, or no more. */
    public Optional<Instant> heldOff(Step step) {
        return Optional.ofNullable(heldOff.get(step.action())).filter(until -> until.isAfter(clock().instant()));
    }

    /** {@code step}'s last time. */
    public Optional<Done> last(Step step) {
        return records.last(step.key());
    }

    /**
     * Whether {@code step} is held back for good by a record from before accounts were told apart
     * ({@link DoneRecords#beforeAccounts}): a {@code .once()} one, which only its user can say the account did not do.
     */
    public boolean doneBeforeAccounts(Step step) {
        return step.action().isOnce() && heldBeforeAccounts(step);
    }

    /**
     * What only its user can say the account did not do: each {@link #doneBeforeAccounts} action, and each one a goal of
     * {@code goals} asks for with no time, met by that record for good. A daily's own reset ends it.
     */
    public List<Step> toTellApart(Collection<Goal> goals) {
        Set<Step> asked = goals.stream().filter(Goal.Done.class::isInstance).map(Goal.Done.class::cast)
                .filter(goal -> goal.within() == null && goal.since() == null)
                .flatMap(goal -> map.nameOf(goal.action().get()).stream())
                .flatMap(name -> actions.stream().filter(step -> step.screen().equals(name.screen())
                        && step.field().equals(name.field())))
                .collect(Collectors.toSet());
        return actions.stream().filter(step -> doneBeforeAccounts(step)
                || asked.contains(step) && heldBeforeAccounts(step)).toList();
    }

    private boolean heldBeforeAccounts(Step step) {
        return records.beforeAccounts(step.key()) && last(step).filter(Done::held).isPresent();
    }

    /**
     * The goals counted as met with nothing read to say so, the light effects of what a run pressed: each a goal an
     * action that held serves, until a fact it reads is read again, or, for one that reads none (a bot's own method),
     * until that action's cadence makes it due. Nothing predicts a fact. Only a run fills it; a preview of the plan (a
     * later project) would play it forward, and Studio's Goals tab, which presses nothing, leaves it empty.
     */
    public Set<Goal> assumedMet() {
        return assumedMet;
    }

    /**
     * What {@code goal} says to the plan: yes when it is {@link #assumedMet} or does not {@link Goal#applies} now (it
     * is skipped as one met is), else as {@link #read} has it.
     */
    public Answer answer(Goal goal) {
        return assumedMet.contains(goal) || goal.applies() == Answer.NO ? Answer.YES : read(goal);
    }

    /** What {@code goal}'s own check says, a done-goal from this model's map and records rather than the run's. */
    public Answer read(Goal goal) {
        return switch (goal) {
            case Goal.Done done -> Conditions.answer((Condition) () -> Readiness.met(done, map, records));
            case Goal.Of of -> of.answer();
        };
    }

    /** Whether {@code first} is tried before {@code then}, by {@code .over} directly or through other actions. */
    public boolean over(Do first, Do then) {
        return over.getOrDefault(first, Set.of()).contains(then);
    }

    /** Fills {@link #over} for {@code action}; {@code path} is the {@code .over} chain that led here. */
    private Set<Do> readOver(Do action, List<Do> path) {
        if (path.stream().anyMatch(on -> on == action)) throw cycle(path, action);
        Set<Do> read = over.get(action);
        if (read != null) return read;
        path.add(action);
        Set<Do> after = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Supplier<Do> named : action.over()) {
            Do then = named.get();
            if (then == null) continue;
            after.add(then);
            after.addAll(readOver(then, path));
        }
        path.removeLast();
        over.put(action, after);
        return after;
    }

    private IllegalArgumentException cycle(List<Do> path, Do again) {
        int from = 0;
        while (path.get(from) != again) from++;
        return new IllegalArgumentException(
                circled(path.subList(from, path.size()).stream().map(this::name).toList(), name(again)));
    }

    /** The sentence for {@code around}, each tried before the next and the last before {@code again}, its first. */
    private static String circled(List<String> around, String again) {
        return "These actions each say to be tried before the next, in a circle: " + String.join(" over ", around)
                + " over " + again + ". Take one .over out, so one of them comes first.";
    }

    private String name(Do action) {
        Step step = steps.get(action);
        return step == null ? "an action no screen holds" : step.key();
    }
}
