// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.internal.plan.PlanWords;
import com.botmaker.sdk.internal.plan.Planner;
import com.botmaker.sdk.internal.plan.Round;
import com.botmaker.sdk.internal.plan.Round.Considered;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.plan.Round.Why;
import com.botmaker.sdk.internal.plan.view.StudioPlan;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenGraph.Edge;
import com.botmaker.sdk.plugin.types.GoalWords;
import com.botmaker.sdk.plugin.types.KeptFacts;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * What the Goals tab shows, worked out with no window (2026-11-06, layout A): one card per goal of the bot, the plan's
 * first, each with how it stands by the values the last runs kept and the actions that serve it in the order
 * {@link Planner#round} would take them, and for a row the way to its screen.
 * Built from a {@link PlanModel} over {@link StudioPlan}'s map, so what it says is what a run starting where the
 * model is would do.
 */
public final class GoalsViewModel {

    /** What only a run can tell. */
    private static final String IN_A_RUN = "known in a run";

    private final PlanModel model;
    private final StudioPlan plan;
    private final BotGoals bot;
    private final PlanWords words;
    private final Round round;
    private final List<Card> cards;

    /**
     * What the bot has beside the plan shown.
     *
     * @param shown  the plan shown, by its constant; null when the bot has none that reads
     * @param names  every goal of the bot, in the order {@code Goals.java} declares them, read or not
     * @param asked  what a goal whose value does not read asks, as it is written, by its constant
     * @param plans  the constants of the plans naming a goal, by the goal's
     * @param facts  the values the last runs kept, which a goal's state is told from
     * @param ranked whether what serves the goals could be worked out; false when their actions make a circle
     */
    public record BotGoals(String shown, List<String> names, Map<String, String> asked,
                           Map<String, List<String>> plans, KeptFacts facts, boolean ranked) {

        /** A plan and its goals alone, nothing read by a run. */
        static BotGoals planOnly() {
            return new BotGoals("", List.of(), Map.of(), Map.of(), KeptFacts.NONE, true);
        }
    }

    /**
     * A goal and what serves it.
     *
     * @param goal  its value; null when Studio cannot read it
     * @param tier  its place in the plan shown, from 0; -1 for a goal of no tier of it
     * @param where why the bot has it: its tier, the action that needs it, the plan that names it, or none
     * @param fill  what it asks
     * @param met   whether it is met now
     * @param state {@code met} in a few words, with how long ago what tells it was read
     * @param waits when it is looked at again, while nothing can be done for it now; empty otherwise
     * @param rows  the actions serving it, in the order the planner tries them
     */
    public record Card(Goal goal, String name, int tier, String where, String fill, Met met, String state,
                       Optional<Instant> waits, List<Row> rows) {}

    /** Whether a goal is met, as far as Studio can tell: a value a run would no longer count reads unknown. */
    public enum Met { YES, NO, UNKNOWN, NOT_NOW }

    /** Whether a goal is met, and the words for it. */
    private record Standing(Met met, String said) {}

    /** Where an action is put first or last, or neither: the ★ and ⤓ of a row. */
    public enum Mark { FIRST, LAST, NONE }

    /**
     * One action looked at for a goal.
     *
     * @param step the action, its screen and field
     * @param why  what the planner found
     * @param mark its {@code .first()} or {@code .last()}
     * @param said {@code why} in a few words
     */
    public record Row(Step step, Why why, Mark mark, String said) {

        /** {@code SCREEN.field}: the action as {@link com.botmaker.sdk.internal.plan.PlanValues#ACTION} names it. */
        public String name() {
            return step.screen() + "." + step.field();
        }

        /** Whether the planner could take it now. */
        public boolean possible() {
            return Round.possible(why);
        }
    }

    /**
     * The way a walk takes to the screen of a row's action.
     *
     * @param from  the screen it starts on; null when the map has no first screen and the game's is not known
     * @param to    the action's screen
     * @param steps how each screen leads to the next, none when it starts there; empty when no way is known
     * @param takes what the walk takes, in ms, as the map has it timed; 0 with no way
     */
    public record Way(String from, String to, Optional<List<Edge>> steps, long takes) {

        /** How many of its steps press something; the others only wait. */
        public long presses() {
            return steps.stream().flatMap(List::stream).filter(edge -> !edge.onItsOwn()).count();
        }
    }

    private GoalsViewModel(PlanModel model, StudioPlan plan, BotGoals bot) {
        this.model = model;
        this.plan = plan;
        this.bot = bot;
        this.words = new PlanWords(plan::name, model.clock());
        this.round = Planner.round(model);
        this.cards = readCards();
    }

    /** The view of {@code model}, whose plan and map are {@code plan}'s, with no other goal and nothing read by a run. */
    public static GoalsViewModel of(PlanModel model, StudioPlan plan) {
        return of(model, plan, BotGoals.planOnly());
    }

    /** The view of {@code model}, whose plan and map are {@code plan}'s, then every other goal of {@code bot}. */
    public static GoalsViewModel of(PlanModel model, StudioPlan plan, BotGoals bot) {
        return new GoalsViewModel(model, plan, bot);
    }

    /** Whether what serves the goals is worked out: not while their actions make a circle. */
    public boolean ranked() {
        return bot.ranked();
    }

    /** Whether a plan of the bot is shown and its tiers worked out. */
    public boolean planned() {
        return bot.shown() != null && bot.ranked();
    }

    /** The round the view shows. */
    public Round round() {
        return round;
    }

    /** One card per goal of the bot: the plan's tier by tier, then the others in the order they are declared. */
    public List<Card> cards() {
        return cards;
    }

    /**
     * The way to {@code row}'s screen with the game on {@code here}: from the map's first screen while that is null, or
     * a screen no walk starts on.
     */
    public Way way(Row row, String here) {
        ScreenGraph map = model.map();
        String from = PlanModel.place(map, here);
        String to = row.step().screen();
        Optional<List<Edge>> steps = from == null ? Optional.empty()
                : from.equals(to) ? Optional.of(List.of()) : Planner.way(model, from, to);
        return new Way(from, to, steps, steps.stream().flatMap(List::stream).mapToLong(map::cost).sum());
    }

    /** The name the game shows for the screen {@code constant}. */
    public String screenName(String constant) {
        return model.map().shown(constant);
    }

    /** What {@code row}'s action presses: the field of its screen's input, else what that input acts on. */
    public String inputName(Row row) {
        Input input = row.step().action().input();
        return model.map().keyOn(row.step().screen(), input).map(PartKey::toString).orElseGet(input::label);
    }

    /** The row of the action {@code SCREEN.field} under the first card that has one, or empty. */
    public Optional<Row> row(String action) {
        return cards.stream().flatMap(card -> card.rows().stream()).filter(row -> row.name().equals(action))
                .findFirst();
    }

    private List<Card> readCards() {
        List<Card> out = new ArrayList<>();
        Set<String> placed = new HashSet<>();
        if (bot.shown() != null) {
            List<Goal> seen = new ArrayList<>();
            for (int tier = 0; tier < model.plan().tiers().size(); tier++) {
                for (Goal goal : model.plan().tiers().get(tier).goals()) {
                    if (seen.contains(goal)) continue;
                    seen.add(goal);
                    String name = plan.name(goal).orElse("(a goal)");
                    placed.add(name);
                    out.add(bot.asked().containsKey(name) ? unread(name, tier)
                            : card(goal, name, tier, round));
                }
            }
        }
        Map<String, Goal> goals = new HashMap<>();
        plan.names().forEach((goal, name) -> goals.put(name, goal));
        List<String> others = bot.names().stream().filter(name -> !placed.contains(name)).toList();
        // What serves the goals of no tier is ranked as a plan of them alone would rank it.
        List<Goal> ranked = others.stream().map(goals::get).filter(Objects::nonNull).toList();
        Round apart = ranked.isEmpty() ? round
                : Planner.round(model.over(Plan.of(Plan.tier(ranked.toArray(Goal[]::new)))));
        for (String name : others) {
            Goal goal = goals.get(name);
            out.add(goal == null || bot.asked().containsKey(name) ? unread(name, -1) : card(goal, name, -1, apart));
        }
        return List.copyOf(out);
    }

    private Card card(Goal goal, String name, int tier, Round ranked) {
        List<Row> rows = !bot.ranked() ? List.of()
                : ranked.considered().stream().filter(each -> each.goal().equals(goal)).map(this::row).toList();
        Standing standing = standing(goal);
        return new Card(goal, name, tier, where(goal, name, tier),
                GoalWords.said(goal, this::action, model.clock().getZone()), standing.met(), standing.said(),
                bot.ranked() ? Optional.ofNullable(ranked.waiting().get(goal)) : Optional.empty(), rows);
    }

    /** A goal Studio cannot read: its line all the same, with what is written. */
    private Card unread(String name, int tier) {
        return new Card(null, name, tier, where(null, name, tier), bot.asked().getOrDefault(name, PlanEdits.BY_HAND),
                Met.UNKNOWN, "Studio cannot read it", Optional.empty(), List.of());
    }

    private String where(Goal goal, String name, int tier) {
        if (tier >= 0) return "tier " + (tier + 1);
        Optional<String> needing = goal == null ? Optional.empty() : model.actions().stream()
                .filter(step -> step.action().goalNeeds().stream().anyMatch(need -> need == goal)).findFirst()
                .map(step -> "needed by " + step.screen() + "." + step.field());
        List<String> plans = bot.plans().getOrDefault(name, List.of());
        return needing.orElse(plans.isEmpty() ? "in no plan" : "in plan " + String.join(", ", plans));
    }

    private Optional<String> action(Do action) {
        return model.actions().stream().filter(step -> step.action() == action).findFirst()
                .map(step -> step.screen() + "." + step.field());
    }

    private Row row(Considered considered) {
        Step step = considered.step();
        Mark mark = step.action().isFirst() ? Mark.FIRST : step.action().isLast() ? Mark.LAST : Mark.NONE;
        return new Row(step, considered.why(), mark, words.why(considered.why()));
    }

    /** How {@code goal} stands: by the values the last runs kept when it tests facts, else as the model answers. */
    private Standing standing(Goal goal) {
        Instant now = model.clock().instant();
        if (goal.applies() == Answer.NO) return new Standing(Met.NOT_NOW, "does not apply now");
        if (goal.when() != null) {
            KeptFacts.Reading when = bot.facts().reading(goal.when(), now);
            if (when.answer() == Answer.NO && !when.old()) {
                return new Standing(Met.NOT_NOW, "does not apply now" + read(when, now));
            }
        }
        if (goal instanceof Goal.Of of && !KeptFacts.factsOf(of.check()).isEmpty()) {
            KeptFacts.Reading kept = bot.facts().reading(of.check(), now);
            if (kept.answer() == Answer.UNKNOWN) {
                return new Standing(Met.UNKNOWN, kept.unread() ? "not read by a run yet" : IN_A_RUN);
            }
            String said = kept.answer() == Answer.YES ? "met" : "not met";
            if (kept.old()) return new Standing(Met.UNKNOWN, "was " + said + read(kept, now) + ": too old to count");
            return new Standing(kept.answer() == Answer.YES ? Met.YES : Met.NO, said + read(kept, now));
        }
        return switch (model.answer(goal)) {
            case YES -> new Standing(Met.YES, "met");
            case NO -> new Standing(Met.NO, "not met");
            case UNKNOWN -> new Standing(Met.UNKNOWN, IN_A_RUN);
        };
    }

    private static String read(KeptFacts.Reading reading, Instant now) {
        return reading.at().map(at -> ", read " + GoalWords.ago(at, now)).orElse("");
    }
}
