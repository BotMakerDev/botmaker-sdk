// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.bot.calls.CalledBot;
import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Keep;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.signin.Accounts;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.internal.plan.StudioPlan;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Mark;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * What the 🎯 Goals window changes, worked out with no window (2026-11-06): an action's {@code .over}, ★ or ⤓, a goal
 * moved to another tier or to a tier of its own, and a new goal made from a {@code Need} shortcut over one of the
 * bot's facts. Each gives the value to write; {@link PlanWrites} writes it, through the contract, so Studio's grammar
 * writes the Java.
 */
public final class PlanEdits {

    private PlanEdits() {}

    /**
     * {@code plan} with the goal {@code goal} (its constant's name) moved: into tier {@code to}, or, when
     * {@code newTier}, into a tier of its own put at {@code to} — {@code tiers().size()} puts it last. The tiers it
     * leaves empty go; each goal is the reference {@code Goals.X}, as Studio reads and writes a tier.
     *
     * @throws IllegalArgumentException when {@code to} is no tier, or no place for a new one
     */
    public static Plan moved(Plan plan, String goal, int to, boolean newTier) {
        int size = plan.tiers().size();
        if (to < 0 || to > size || (!newTier && to == size)) {
            throw new IllegalArgumentException("The plan has no tier " + (to + 1) + ".");
        }
        Goal named = BotConstants.goal(goal);
        // Dropped on the tier it is in: a tier has no order, so nothing moves.
        if (!newTier && plan.tiers().get(to).goals().stream().anyMatch(g -> goal.equals(name(g)))) return plan;
        List<List<Goal>> tiers = new ArrayList<>();
        for (Plan.Tier tier : plan.tiers()) {
            tiers.add(new ArrayList<>(tier.goals().stream().filter(g -> !goal.equals(name(g))).toList()));
        }
        if (newTier) tiers.add(to, new ArrayList<>(List.of(named)));
        else tiers.get(to).add(named);
        return new Plan(tiers.stream().filter(t -> !t.isEmpty()).map(Plan.Tier::new).toList());
    }

    /** The first tier of {@code plan} holding the goal {@code goal}, from 0; -1 when none does. */
    public static int tierOf(Plan plan, String goal) {
        for (int i = 0; i < plan.tiers().size(); i++) {
            if (plan.tiers().get(i).goals().stream().anyMatch(g -> goal.equals(name(g)))) return i;
        }
        return -1;
    }

    /** {@code Plan.of(Plan.Tier...)}, varargs: typed so javac takes its list. */
    static final Ref.Of1<Plan.Tier[], Plan> PLAN_OF = Plan::of;
    /** {@code Plan.tier(Goal...)}. */
    static final Ref.Of1<Goal[], Plan.Tier> TIER = Plan::tier;

    /**
     * {@code was}, a plan written {@code Plan.of(Plan.tier(Goals.A, …), …)}, written again with {@code next}'s tiers,
     * each goal named as it was there; empty when it is written another way, which only its Java changes.
     */
    @SuppressWarnings("unchecked")
    static Optional<Expr<Plan>> retiered(Expr<Plan> was, Plan next) {
        if (!was.has(PLAN_OF)) return Optional.empty();
        Map<String, Expr<Goal>> goals = new HashMap<>();
        for (Expr<?> tier : was.args(PLAN_OF)) {
            if (tier.type() != Plan.Tier.class || !((Expr<Plan.Tier>) tier).has(TIER)) return Optional.empty();
            for (Expr<?> goal : ((Expr<Plan.Tier>) tier).args(TIER)) {
                String name;
                try {
                    name = name((Goal) goal.value());
                } catch (Expr.Unreadable unreadable) {
                    return Optional.empty();
                }
                if (name == null) return Optional.empty();
                goals.put(name, (Expr<Goal>) goal);
            }
        }
        List<Expr<Plan.Tier>> tiers = new ArrayList<>();
        for (Plan.Tier tier : next.tiers()) {
            List<Expr<Goal>> named = new ArrayList<>();
            for (Goal goal : tier.goals()) {
                Expr<Goal> written = goals.get(name(goal));
                if (written == null) return Optional.empty();
                named.add(written);
            }
            tiers.add(Expr.call(TIER, named));
        }
        return Optional.of(Expr.call(PLAN_OF, tiers));
    }

    /** The plan of one tier, {@code goal} alone: what {@code + Plan} writes. */
    public static Expr<Plan> startedWith(Expr<Goal> goal) {
        return Expr.call(PLAN_OF, List.of(Expr.call(TIER, List.of(goal))));
    }

    /** What {@code + Plan}'s tooltip says while it can start a plan. */
    public static final String PLAN_HELP = "A plan of one tier: the goal picked.";

    /**
     * Why {@code + Plan} waits (2026-11-09): a new plan's first tier is one of the bot's goals that reads, so with none
     * {@code + Goal} comes first, and a goal is a check over a fact, so with no fact the fact comes before both; empty
     * when a goal is there to start one.
     *
     * @param goals   the bot's goals whose value reads
     * @param anyFact whether the bot has a fact {@code + Goal} can check
     */
    public static Optional<String> planWaits(List<String> goals, boolean anyFact) {
        if (!goals.isEmpty()) return Optional.empty();
        return Optional.of(anyFact
                ? "Add a goal with + Goal first: a plan's first tier is one of the bot's goals."
                : "Add a fact first, a method of a @Facts group, then a goal over it with + Goal: a plan's first tier "
                        + "is one of the bot's goals.");
    }

    /**
     * What the window says while no plan of the bot reads.
     *
     * @param unread  the constants of {@code Plans} there are, none of whose value reads
     * @param anyGoal whether the bot has a goal that reads, to start a plan with
     * @param anyFact whether it has a fact {@code + Goal} can check
     */
    public static String noPlanYet(List<String> unread, boolean anyGoal, boolean anyFact) {
        if (!unread.isEmpty()) {
            return "No plan of the bot reads: Plans." + String.join(", Plans.", unread)
                    + ". Fix it in Plans.java, or start another with + Plan.";
        }
        if (anyGoal) {
            return "The bot has no plan yet: a plan is tiers of the goals in Goals.java, written in Plans.java. "
                    + "+ Plan starts one.";
        }
        String first = anyFact ? "First + Goal: a goal is a check over one of the bot's facts, written in Goals.java."
                : "First a fact, a method of a @Facts group, then + Goal: a goal is a check over a fact, written in "
                        + "Goals.java.";
        return "The bot has no plan yet, and no goal. " + first
                + " Then + Plan: a plan is tiers of those goals, written in Plans.java.";
    }

    // ---- an action's order among those serving its goals: the cards' drags ----------------------------------

    /**
     * {@code action} with one {@code .over} more, naming {@code screen}.{@code field} as Studio's Java does, by
     * reference; itself when it names that one already.
     */
    static Do over(Do action, String screen, String field) {
        InputName named = new InputName(screen, field);
        // Read, a supplier gives the field's reference though typed as a Do.
        boolean already = action.over().stream().<Object>map(Supplier::get)
                .anyMatch(each -> each instanceof Input input && named.equals(BotConstants.inputName(input)));
        return already ? action : action.over(reference(screen, field));
    }

    /** {@code Goal.done(Supplier<Do>)}: the goal met once the action {@code action} names went through. */
    public static Expr<Goal> done(Expr<Do> action) {
        return Expr.call(DONE, Expr.supplier(action));
    }

    private static final Ref.Of1<Supplier<Do>, Goal> DONE = Goal::done;

    /** {@code Do.over(Supplier<Do>...)}. */
    static final Ref.Of2<Do, Supplier<Do>[], Do> OVER = Do::over;

    /**
     * {@code was}, the action {@code action} as written, with {@code .over(() -> <above>)} added, {@code above} the bot's
     * constant of {@code screen}.{@code field}; itself when it names that one already.
     */
    static Expr<Do> over(Expr<Do> was, Do action, String screen, String field, Expr<Do> above) {
        return over(action, screen, field) == action ? was : was.add(OVER, List.of(Expr.supplier(above)));
    }

    /**
     * {@code () -> Screens.<screen>.<field>} for the planner to read here: the field's input wherever a Do is asked,
     * which the plan resolves to the action of that name.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Supplier<Do> reference(String screen, String field) {
        Supplier<Object> named = () -> BotConstants.input(screen, field);
        return (Supplier<Do>) (Supplier) named;
    }

    /**
     * {@code was}, an action as written, put first, last, or neither: its {@code .first()} and {@code .last()} calls
     * taken out, and the one {@code mark} names added last.
     */
    static Expr<Do> marked(Expr<Do> was, Mark mark) {
        Expr<Do> plain = was.remove(Do::first).remove(Do::last);
        return switch (mark) {
            case FIRST -> plain.add(Do::first);
            case LAST -> plain.add(Do::last);
            case NONE -> plain;
        };
    }

    /**
     * The planner's sentence when {@code map}, its action {@code constant}.{@code field} being {@code next}, has
     * actions each tried before the next in a circle; empty when it has none.
     */
    static Optional<String> refusedOver(ScreenGraph map, String constant, String field, Do next) {
        Map<String, MapScreen> screens = new LinkedHashMap<>(map.screens());
        MapScreen screen = screens.get(constant);
        if (screen == null) return Optional.empty();
        screens.put(constant, screen.withAction(field, next));
        return PlanModel.overCycle(StudioPlan.of(PlanModel.NO_PLAN, Map.of(), ScreenGraph.of(screens)).map());
    }

    /** The constant a tier's goal names, or null for one that names none. */
    static String name(Goal goal) {
        return BotConstants.goalName(goal).orElse(null);
    }

    /** A {@code Need} shortcut, as the {@code + Goal} picker offers it for a fact's type. */
    public enum Shortcut {
        AT_LEAST("at least", "AT_LEAST"),
        AT_MOST("at most", "AT_MOST"),
        ABOVE("above", "ABOVE"),
        BELOW("below", "BELOW"),
        EQUAL_TO("equal to", "IS"),
        IS("is true", ""),
        NOT("is false", "NOT");

        private final String label;
        private final String word;

        Shortcut(String label, String word) {
            this.label = label;
            this.word = word;
        }

        /** What the picker shows. */
        public String label() {
            return label;
        }

        /** Whether it takes a limit: all but {@link #IS} and {@link #NOT}. */
        public boolean takesLimit() {
            return this != IS && this != NOT;
        }
    }

    /** The shortcuts a fact of {@code type} takes: a whole number all four bounds, a flag is/not, a text equal-to. */
    public static List<Shortcut> shortcuts(String type) {
        return switch (bare(type)) {
            // Need's limits read back as an Integer or a String (2026-11-08): a long or a double is not offered.
            case "int", "Integer" -> List.of(Shortcut.AT_LEAST, Shortcut.AT_MOST, Shortcut.ABOVE, Shortcut.BELOW,
                    Shortcut.EQUAL_TO);
            case "boolean", "Boolean" -> List.of(Shortcut.IS, Shortcut.NOT);
            case "String" -> List.of(Shortcut.EQUAL_TO);
            default -> List.of();
        };
    }

    /** {@code text} as the limit a fact of {@code type} takes; empty when it is none. */
    public static Optional<Object> limit(String type, String text) {
        if (text == null) return Optional.empty();
        return switch (bare(type)) {
            case "int", "Integer" -> {
                try {
                    yield Optional.of(Integer.valueOf(text.strip()));
                } catch (NumberFormatException notOne) {
                    yield Optional.empty();
                }
            }
            case "String" -> Optional.of(text);
            default -> Optional.empty();
        };
    }

    /**
     * The goal {@code Goal.of(Need.<shortcut>(fact, limit))}, {@code fact} the bot's fact as the host names it
     * ({@code StudioServices.parameter}).
     *
     * @throws IllegalArgumentException when the shortcut's limit is missing
     */
    public static Expr<Goal> fromNeed(Expr<?> fact, Shortcut shortcut, Object limit) {
        if (shortcut.takesLimit() && limit == null) throw new IllegalArgumentException(shortcut.label() + " takes a limit.");
        List<Expr<?>> args = shortcut.takesLimit() ? List.of(fact, Expr.of(limit)) : List.of(fact);
        Expr<Condition> check = Expr.call(factory(shortcut), args);
        return Expr.call(GOAL_OF, check);
    }

    /** {@code Need}'s method {@code shortcut} is. */
    private static Ref factory(Shortcut shortcut) {
        return switch (shortcut) {
            case AT_LEAST -> AT_LEAST;
            case AT_MOST -> AT_MOST;
            case ABOVE -> ABOVE;
            case BELOW -> BELOW;
            case EQUAL_TO -> EQUAL_TO;
            case IS -> IS;
            case NOT -> NOT;
        };
    }

    /**
     * What {@code goal} checks, read off its parts as written, each fact and value by what the host shows of it
     * ({@code Progress › gold at_least 100}): what {@code list_goals} says of a goal whose facts have no value in the
     * editor. Empty for a goal written in another way.
     */
    public static Optional<String> said(Expr<Goal> goal) {
        String keeps = goal.arg((Ref) KEEPS).map(keep -> keep.args((Ref) KEEP_INTO))
                .filter(both -> both.size() == 2)
                .map(both -> "; keeps " + shown(both.get(1)) + " into " + shown(both.get(0))).orElse("");
        if (goal.has((Ref) DONE)) return Optional.of("done once its action went through" + keeps);
        String when = goal.arg((Ref) GOAL_WHEN)
                .map(condition -> ", while " + checked(condition).orElse("a condition")).orElse("");
        return goal.arg((Ref) GOAL_OF).flatMap(PlanEdits::checked).map(check -> check + when + keeps);
    }

    /** A check as {@link #said(Expr)} says it; empty when it is none of {@code Need}'s or a sign-in. */
    private static Optional<String> checked(Expr<?> check) {
        Optional<Expr<?>> inner = check.arg((Ref) CONDITION_NOT);
        if (inner.isPresent()) return checked(inner.get()).map(said -> "not (" + said + ")");
        Optional<Expr<?>> email = check.arg((Ref) SIGNED_IN);
        if (email.isPresent()) return Optional.of("signed in to " + shown(email.get()));
        Optional<Expr<?>> fact = check.arg((Ref) WHEN);
        if (fact.isPresent()) {
            String named = shown(fact.get());
            List<Expr<?>> row = check.args((Ref) HAS);
            if (row.size() == 2) {
                return Optional.of(named + " has a row whose " + shown(row.get(0)) + " is " + shown(row.get(1)));
            }
            List<Expr<?>> other = check.args((Ref) SAME_AS);
            if (other.size() == 1) return Optional.of(named + " is the same as " + shown(other.getFirst()));
            if (check.has((Ref) IS_SET)) return Optional.of(named + " is set");
            if (check.has((Ref) IS_UNSET)) return Optional.of(named + " is unset");
            return Optional.empty();
        }
        for (Shortcut shortcut : Shortcut.values()) {
            List<Expr<?>> args = check.args(factory(shortcut));
            if (args.isEmpty()) continue;
            return Optional.of(shown(args.getFirst()) + " " + shortcut.name().toLowerCase(Locale.ROOT)
                    + (args.size() > 1 ? " " + shown(args.get(1)) : ""));
        }
        return Optional.empty();
    }

    /** A part as the host shows it: a reference by its label, a plain value by itself. */
    private static String shown(Expr<?> part) {
        return part.label().orElseGet(() -> SdkExprs.value(part).map(String::valueOf).orElse("?"));
    }

    /** A two-way test of a fact, {@code Need.when(fact).<test>()}: what an action needs, or a goal checks. */
    public enum TwoWay {
        IS_SET, IS_UNSET
    }

    /** {@code Need.when(fact).isSet()} or {@code .isUnset()}, {@code fact} as the host names it. */
    public static Expr<Condition> test(Expr<?> fact, TwoWay test) {
        Expr<Need.When<Object>> when = Expr.call(WHEN, List.of(fact));
        return switch (test) {
            case IS_SET -> when.then(Need.When::isSet);
            case IS_UNSET -> when.then(Need.When::isUnset);
        };
    }

    /** {@code Need.when(fact).sameAs(other)}, both facts as the host names them. */
    public static Expr<Condition> sameAs(Expr<?> fact, Expr<?> other) {
        Expr<Need.When<Object>> when = Expr.call(WHEN, List.of(fact));
        return when.then(SAME_AS, List.of(other));
    }

    /**
     * {@code Need.when(fact).has(component, value)}, or its {@code Condition.not} for {@code lacks}: {@code component}
     * the bot's row field ({@code Shapes.Account::email}) and {@code value} its parameter, as the host names them.
     */
    public static Expr<Condition> row(Expr<?> fact, Expr<?> component, Expr<?> value, boolean lacks) {
        Expr<Need.When<Object>> when = Expr.call(WHEN, List.of(fact));
        Expr<Condition> has = when.then(HAS, List.of(component, value));
        return lacks ? Expr.call(Condition::not, has) : has;
    }

    /** {@code Goal.of(check)}. */
    public static Expr<Goal> goalOf(Expr<Condition> check) {
        return Expr.call(GOAL_OF, check);
    }

    /** {@code Goal.of(Accounts.signedIn(email))}, the address's parameter as the host names it. */
    public static Expr<Goal> signedIn(Expr<?> email) {
        Expr<Condition> check = Expr.call(SIGNED_IN, List.of(email));
        return goalOf(check);
    }

    /**
     * {@code goal} keeping {@code from}'s value in {@code into} the first time it holds, {@code .keeps(Keep.into(into,
     * from))}, a keep it had replaced.
     */
    public static Expr<Goal> keeping(Expr<Goal> goal, Expr<?> into, Expr<?> from) {
        Expr<Keep> keep = Expr.call(KEEP_INTO, List.of(into, from));
        return goal.set(Goal::keeps, keep);
    }

    /**
     * {@code action} as written, without what a press says of it: the goals it serves, the bot it calls after, the words
     * it answers or its unmet goal and the bot answering them, its ranked ways, stays and spent words. Its needs, order,
     * timing and checks stay.
     */
    public static Expr<Do> unpressed(Expr<Do> action) {
        return action.remove(SERVES).remove(THEN).remove(IF_SHOWN).remove(Do::ifUnmet)
                .remove(ANSWERED_BY).remove(OR).remove(STAYS_FOR).remove(SPENT_IF);
    }

    // Named apart from the record's accessors of the same names.
    /** {@code Do.then(bot)}. */
    public static final Ref.Of2<Do, CalledBot, Do> THEN = Do::then;
    /** {@code Do.ifShown(words)}. */
    public static final Ref.Of2<Do, Words, Do> IF_SHOWN = Do::ifShown;
    /** {@code Do.answeredBy(bot)}. */
    public static final Ref.Of2<Do, CalledBot, Do> ANSWERED_BY = Do::answeredBy;
    /** {@code Do.spentIf(words)}. */
    public static final Ref.Of2<Do, Words, Do> SPENT_IF = Do::spentIf;

    /** {@code Do.serves(Goal...)}, a varargs method named apart from its arities. */
    public static final Ref.Of2<Do, Goal[], Do> SERVES = Do::serves;
    /** {@code Do.or(constant, input)}, a ranked press's next way. */
    public static final Ref.Of3<Do, Enum<?>, Input, Do> OR = Do::or;
    /** {@code Do.staysFor(constant)}, a ranked press's way the screen itself is. */
    public static final Ref.Of2<Do, Enum<?>, Do> STAYS_FOR = Do::staysFor;
    /** {@code Do.needs(Condition...)}, beside {@code needs(Goal...)}. */
    public static final Ref.Of2<Do, Condition[], Do> NEEDS = Do::needs;

    /** {@code Need.when(fact)}, which every need on a fact starts with. */
    static final Ref.Of1<Params.Of<Object, Object>, Need.When<Object>> WHEN = Need::when;
    private static final Ref.Of2<Need.When<Object>, Params.Of<Object, Object>, Condition> SAME_AS = Need.When::sameAs;
    private static final Ref.Of3<Need.When<Object>, ShapeField.Accessor<Object, Object>, Params.Of<Object, Object>,
            Condition> HAS = Need.When::has;
    private static final Ref.Of1<Params.Of<Object, String>, Condition> SIGNED_IN = Accounts::signedIn;
    private static final Ref.Of2<Params.Of<Object, Object>, Params.Of<Object, Object>, Keep> KEEP_INTO = Keep::into;

    // Need's shortcuts, generic over the fact's group: typed here so a reference picks the method; a fact fits the
    // Params.Of each takes (Expr#parameter).
    private static final Ref.Of2<Params.Of<Object, Integer>, Integer, Condition> AT_LEAST = Need::atLeast;
    private static final Ref.Of2<Params.Of<Object, Integer>, Integer, Condition> AT_MOST = Need::atMost;
    private static final Ref.Of2<Params.Of<Object, Integer>, Integer, Condition> ABOVE = Need::above;
    private static final Ref.Of2<Params.Of<Object, Integer>, Integer, Condition> BELOW = Need::below;
    private static final Ref.Of2<Params.Of<Object, String>, String, Condition> EQUAL_TO = Need::equalTo;
    private static final Ref.Of1<Params.Of<Object, Boolean>, Condition> IS = Need::is;
    private static final Ref.Of1<Params.Of<Object, Boolean>, Condition> NOT = Need::not;
    /** {@code Goal.of(Condition)}, beside {@code Goal.of} of a check method. */
    private static final Ref.Of1<Condition, Goal> GOAL_OF = Goal::of;
    private static final Ref.Of2<Goal, Condition, Goal> GOAL_WHEN = Goal::when;
    private static final Ref.Of2<Goal, Keep, Goal> KEEPS = Goal::keeps;
    private static final Ref.Of1<Condition, Condition> CONDITION_NOT = Condition::not;
    private static final Ref.Of1<Need.When<Object>, Condition> IS_SET = Need.When::isSet;
    private static final Ref.Of1<Need.When<Object>, Condition> IS_UNSET = Need.When::isUnset;

    /**
     * The constant a goal from {@link #fromNeed} is named: {@code GOLD_AT_LEAST_100}, {@code GUILD_JOINED},
     * {@code NOT_GUILD_JOINED}; never one of {@code taken}. {@code method} is the fact's own name, {@code gold}.
     */
    public static String goalName(String method, Shortcut shortcut, Object limit, Set<String> taken) {
        String base = snake(method);
        if (shortcut == Shortcut.NOT) base = "NOT_" + base;
        else if (shortcut.takesLimit()) {
            String value = snake(String.valueOf(limit).replaceFirst("^-", "minus ")).replaceAll("[^A-Z0-9_]", "");
            base = base + "_" + shortcut.word + (value.isEmpty() ? "" : "_" + value);
        }
        if (base.isEmpty() || !Character.isJavaIdentifierStart(base.charAt(0))) base = "GOAL_" + base;
        String name = base;
        for (int i = 2; taken.contains(name); i++) name = base + "_" + i;
        return name;
    }

    /** {@code guildJoined} as {@code GUILD_JOINED}; a run of anything else one underscore. */
    private static String snake(String text) {
        String words = text.replaceAll("([a-z0-9])([A-Z])", "$1_$2").replaceAll("[^A-Za-z0-9]+", "_");
        return words.replaceAll("^_+|_+$", "").toUpperCase(Locale.ROOT);
    }

    private static String bare(String type) {
        if (type == null) return "";
        String plain = type.strip();
        return plain.substring(plain.lastIndexOf('.') + 1);
    }
}
