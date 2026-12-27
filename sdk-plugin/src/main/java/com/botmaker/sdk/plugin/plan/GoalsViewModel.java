// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.internal.plan.PlanWords;
import com.botmaker.sdk.internal.plan.Planner;
import com.botmaker.sdk.internal.plan.Round;
import com.botmaker.sdk.internal.plan.Round.Considered;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.plan.Round.Why;
import com.botmaker.sdk.internal.plan.view.StudioPlan;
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
 * What the Goals view shows, worked out with no window (2026-11-06, layout A): one card per goal of the bot, the plan's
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
     * @param step     the action, its screen and field
     * @param why      what the planner found
     * @param mark     its {@code .first()} or {@code .last()}
     * @param said     {@code why} in a few words
     * @param crossing how many screens a walk shows on its way there, the action's own included; -1 with no way
     * @param walk     what the walk there takes, in ms; -1 with no way
     */
    public record Row(Step step, Why why, Mark mark, String said, int crossing, long walk) {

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
     * The way a row's walk takes, screen by screen from where the game is: only the screens crossed, in order, the
     * last one the action's. {@code edges} is how each leads to the next, one fewer than {@code screens}.
     */
    public record Route(List<String> screens, List<Edge> edges, String action) {}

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

    /** The route of {@code row}: empty when no way leads there now. */
    public Optional<Route> route(Row row) {
        String at = model.at();
        String to = row.step().screen();
        if (at == null || at.equals(to)) {
            return Optional.of(new Route(List.of(to), List.of(), row.step().field()));
        }
        return Planner.way(model, at, to).map(edges -> {
            List<String> screens = new ArrayList<>(List.of(at));
            edges.forEach(edge -> screens.add(edge.to()));
            return new Route(List.copyOf(screens), List.copyOf(edges), row.step().field());
        });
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
        String at = model.at();
        Optional<List<Edge>> way = at == null || at.equals(step.screen()) ? Optional.of(List.of())
                : Planner.way(model, at, step.screen());
        ScreenGraph map = model.map();
        int crossing = way.map(edges -> edges.size() + 1).orElse(-1);
        long walk = way.map(edges -> edges.stream().mapToLong(map::cost).sum()).orElse(-1L);
        return new Row(step, considered.why(), mark, words.why(considered.why()), crossing, walk);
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
