// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.plan;

import com.botmaker.bot.calls.CalledBot;
import com.botmaker.bot.params.Params;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Keep;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.signin.Accounts;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.plan.PlanModel;
import com.botmaker.sdk.plugin.pictures.MapShape;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.plan.GoalsViewModel.Mark;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What the Goals tab changes, worked out with no window (2026-11-06): an action's {@code .over}, ★ or ⤓, a goal
 * moved to another tier or to a tier of its own, and a new goal made from a {@code Need} shortcut over one of the
 * bot's facts. Each gives the value to write; {@link PlanWrites} writes it, through the contract, so Studio's grammar
 * writes the Java.
 */
public final class PlanEdits {

    private PlanEdits() {}

    /**
     * A plan's {@code tiers}, each goal by its constant's name, with the goal {@code goal} moved: into tier {@code to},
     * or, when {@code newTier}, into a tier of its own put at {@code to} — {@code tiers.size()} puts it last. The tiers
     * it leaves empty go.
     *
     * @throws IllegalArgumentException when {@code to} is no tier, or no place for a new one
     */
    public static List<List<String>> moved(List<List<String>> tiers, String goal, int to, boolean newTier) {
        int size = tiers.size();
        if (to < 0 || to > size || (!newTier && to == size)) {
            throw new IllegalArgumentException("The plan has no tier " + (to + 1) + ".");
        }
        // Dropped on the tier it is in: a tier has no order, so nothing moves.
        if (!newTier && tiers.get(to).contains(goal)) return tiers;
        List<List<String>> out = new ArrayList<>();
        for (List<String> tier : tiers) out.add(new ArrayList<>(tier.stream().filter(g -> !goal.equals(g)).toList()));
        if (newTier) out.add(to, new ArrayList<>(List.of(goal)));
        else out.get(to).add(goal);
        return out.stream().filter(t -> !t.isEmpty()).map(List::copyOf).toList();
    }

    /** The first of {@code tiers} holding the goal {@code goal}, from 0; -1 when none does. */
    public static int tierOf(List<List<String>> tiers, String goal) {
        for (int i = 0; i < tiers.size(); i++) {
            if (tiers.get(i).contains(goal)) return i;
        }
        return -1;
    }

    /** {@code Plan.of(Plan.Tier...)}, varargs: typed so javac takes its list. */
    static final Ref.Of1<Plan.Tier[], Plan> PLAN_OF = Plan::of;
    /** {@code Plan.tier(Goal...)}. */
    static final Ref.Of1<Goal[], Plan.Tier> TIER = Plan::tier;

    /**
     * The tiers of {@code plan}, written {@code Plan.of(Plan.tier(Goals.A, …), …)}, each goal by its {@code Goals}
     * constant's name, read off the Java as written; empty when it is written another way, which only its Java
     * changes.
     */
    @SuppressWarnings("unchecked")
    static Optional<List<List<String>>> tiers(PluginValues values, Expr<Plan> plan) {
        if (!plan.has(PLAN_OF)) return Optional.empty();
        List<List<String>> tiers = new ArrayList<>();
        for (Expr<?> tier : plan.args(PLAN_OF)) {
            if (tier.type() != Plan.Tier.class) return Optional.empty();
            if (!((Expr<Plan.Tier>) tier).has(TIER)) {
                // Plan.tier(Goals.A) of constants alone reads as the plain tier the grammar builds: its goals named
                // by the references it read, nothing of the bot run.
                Optional<List<String>> plain = plainTier(tier);
                if (plain.isEmpty()) return Optional.empty();
                tiers.add(plain.get());
                continue;
            }
            List<String> names = new ArrayList<>();
            for (Expr<?> goal : ((Expr<Plan.Tier>) tier).args(TIER)) {
                Optional<Member> named = values.member(SdkValues.GOALS, goal);
                if (named.isEmpty()) return Optional.empty();
                names.add(named.get().name());
            }
            tiers.add(List.copyOf(names));
        }
        return Optional.of(List.copyOf(tiers));
    }

    /** The goals' names of a tier the grammar read as a plain value; empty when one names no constant. */
    private static Optional<List<String>> plainTier(Expr<?> tier) {
        if (tier.kept() || tier.label().isPresent()) return Optional.empty();
        if (!(SdkExprs.value(tier).orElse(null) instanceof Plan.Tier read)) return Optional.empty();
        List<String> names = new ArrayList<>();
        for (Goal goal : read.goals()) {
            Optional<String> name = BotConstants.goalName(goal);
            if (name.isEmpty()) return Optional.empty();
            names.add(name.get());
        }
        return Optional.of(List.copyOf(names));
    }

    /** The plan of {@code tiers}, each goal the reference {@code goal} gives for its name. */
    static Expr<Plan> written(List<List<String>> tiers, Function<String, Expr<Goal>> goal) {
        return Expr.call(PLAN_OF, tiers.stream()
                .map(tier -> Expr.call(TIER, tier.stream().map(goal).toList())).toList());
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

    /** {@code Goal.done(Supplier<Do>)}: the goal met once the action {@code action} names went through. */
    public static Expr<Goal> done(Expr<Do> action) {
        return Expr.call(DONE, Expr.supplier(action));
    }

    private static final Ref.Of1<Supplier<Do>, Goal> DONE = Goal::done;

    /** {@code Do.over(Supplier<Do>...)}. */
    static final Ref.Of2<Do, Supplier<Do>[], Do> OVER = Do::over;

    /**
     * The actions {@code action}'s {@code .over} calls name, every one of them, in the order written; one the host
     * finds no field of the map for (a method of the bot's) is left out.
     */
    static List<Member> above(PluginValues values, Expr<Do> action) {
        return action.allArgs(OVER).stream().flatMap(named -> named.all(Do.class).stream())
                .flatMap(named -> values.member(SdkValues.SCREEN_MAP, named).stream())
                .filter(Member::grouped).distinct().toList();
    }

    /**
     * {@code was}, an action as written, with {@code .over(() -> <above>)} added, {@code above} the bot's constant of
     * {@code named}; itself when it names that one already.
     */
    static Expr<Do> over(PluginValues values, Expr<Do> was, Member named, Expr<Do> above) {
        return above(values, was).contains(named) ? was : was.add(OVER, List.of(Expr.supplier(above)));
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
     * The planner's sentence when {@code map}, its action {@code action} also tried before {@code above}, has actions
     * each tried before the next in a circle; empty when it has none.
     */
    static Optional<String> refusedOver(PluginValues values, MapShape map, Member action, Member above) {
        Map<String, List<String>> over = new LinkedHashMap<>();
        map.screens().forEach((constant, screen) -> screen.own().forEach((field, part) -> {
            if (!part.is(Do.class)) return;
            Member member = Member.of(constant, field);
            List<Member> named = new ArrayList<>(above(values, part.as(Do.class)));
            if (member.equals(action)) named.add(above);
            over.put(member.toString(), named.stream().map(Member::toString).toList());
        }));
        return PlanModel.circle(over);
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

    /** What is said of a goal that shows nothing of itself. */
    static final String BY_HAND = "written by hand";

    /** What {@code goal} asks, for one whose value does not read: {@link #said}, else its text, else that it is there. */
    static String asWritten(Expr<Goal> goal) {
        return said(goal).or(goal::label).orElse(BY_HAND);
    }

    /**
     * What {@code goal} asks, read off its parts as written, each fact and value by what the host shows of it, in the
     * words of {@link com.botmaker.sdk.plugin.types.GoalWords}, which says one whose value reads. Empty for a goal
     * written in another way.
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
            String named = shown(args.getFirst());
            String limit = args.size() > 1 ? shown(args.get(1)) : "";
            return Optional.of(switch (shortcut) {
                case AT_LEAST -> named + " at least " + limit;
                case AT_MOST -> named + " at most " + limit;
                case ABOVE -> named + " above " + limit;
                case BELOW -> named + " below " + limit;
                case EQUAL_TO -> named + " is \"" + limit + "\"";
                case IS -> named + " is true";
                case NOT -> "not (" + named + " is true)";
            });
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
     * {@code was} asking what {@code now} asks, the rest of it as written (2026-12-27): when it applies, what it keeps,
     * and for one done after an action, how long that counts. {@code within} and {@code since} go only from a goal that
     * is done no more, which has neither. One the bot writes another way ({@code helper()}) is {@code now} whole.
     */
    static Expr<Goal> retested(Expr<Goal> was, Expr<Goal> now) {
        Ref factory = now.has((Ref) DONE) ? DONE : GOAL_OF;
        if (was.has(factory)) return was.made(factory, now.args(factory));
        Expr<Goal> next = now;
        for (Ref step : List.of(GOAL_WHEN, KEEPS)) {
            if (was.has(step)) next = next.set(step, was.args(step));
        }
        return next;
    }

    /** What an answer adds on the rest of {@code was} once it is {@code next}: what stays, what went; empty for neither. */
    static String rest(Expr<Goal> was, Expr<Goal> next) {
        List<String> stays = new ArrayList<>();
        List<String> gone = new ArrayList<>();
        REST.forEach((name, step) -> {
            if (says(was, step)) (says(next, step) ? stays : gone).add(name);
        });
        return (stays.isEmpty() ? "" : " Kept as written: " + String.join(", ", stays) + ".")
                + (gone.isEmpty() ? "" : " Gone: " + String.join(", ", gone)
                        + ", which only a goal done after an action has.");
    }

    /** Whether {@code goal} makes the call {@code step}: {@code within} and {@code since} are steps of a done one alone. */
    private static boolean says(Expr<Goal> goal, Ref step) {
        return goal.has((Ref) DONE) ? goal.as(Goal.Done.class).has(step) : step != WITHIN && step != SINCE && goal.has(step);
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
    private static final Ref.Of2<Goal.Done, Duration, Goal.Done> WITHIN = Goal.Done::within;
    private static final Ref.Of2<Goal.Done, Reset, Goal.Done> SINCE = Goal.Done::since;
    /** What a goal says beside its test, each call by its name. */
    private static final SequencedMap<String, Ref> REST = rest();

    private static SequencedMap<String, Ref> rest() {
        SequencedMap<String, Ref> rest = new LinkedHashMap<>();
        rest.put("within", WITHIN);
        rest.put("since", SINCE);
        rest.put("when", GOAL_WHEN);
        rest.put("keeps", KEEPS);
        return rest;
    }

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
