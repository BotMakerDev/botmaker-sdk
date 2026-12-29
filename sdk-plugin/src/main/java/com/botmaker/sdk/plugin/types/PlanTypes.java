// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.plugin.api.TypeHolder;
import com.botmaker.plugin.api.value.ComponentType;
import com.botmaker.plugin.api.value.DeclaredCall;
import com.botmaker.plugin.api.value.DeclaredCallType;
import com.botmaker.plugin.api.value.PluginType;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Keep;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Retry;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.plugin.editors.ZoneEditors;
import com.botmaker.sdk.internal.params.ParamCheck.Test;

import java.time.ZoneId;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * How Studio reads and writes what a plan is made of (2026-11-06): {@code Plan.of(Plan.tier(…), …)}, a goal
 * ({@code Goal.of(…)}, {@code Goal.done(() -> …).within(…)}), what a goal or an action needs of a fact
 * ({@code Need.atLeast(Progress::gold, 100)}) and an action of a screen ({@code Do.press(…)} and its links).
 *
 * <p>A goal named inside an action or a tier, {@code Goals.ENOUGH_GOLD}, is a reference to that constant
 * ({@code BotConstants.goal}); an action named inside another's {@code .over(() -> …)} or a {@code Goal.done(() -> …)}
 * is a reference to that field, as an input is ({@code BotConstants.input}). A condition crosses as the
 * method reference the bot wrote, a stand-in that knows its text, or as the test of a fact it is.
 */
public final class PlanTypes implements TypeHolder {

    private PlanTypes() {}

    @Override
    public List<PluginType<?>> types() {
        return List.of(ZONE_ID);
    }

    // ---- a game's day ----------------------------------------------------------------------------------

    /**
     * A time zone, {@code ZoneId.of("Europe/Paris")}: what a {@link Reset} is read in. No JDK plugin declares it, and
     * the SDK's resets and the {@code gameZone()} parameter are its uses. A value of its own since 2026-11-30, so that
     * parameter's card says {@code Europe/Warsaw} and its panel searches the zones ({@link ZoneEditors}).
     */
    public static final DeclaredCallType<ZoneId> ZONE_ID = PluginType.value(ZoneId.class)
            .fresh(() -> ZoneId.of("UTC"))
            .editor(() -> ZoneEditors::zone)
            .preview(() -> ZoneEditors::preview)
            .writtenAs((Ref.Of1<String, ZoneId>) ZoneId::of, ZoneId::getId);

    /**
     * {@code Reset.daily(LocalTime.of(5, 0))} and {@code .in(ZoneId)} when it has its own zone: when the game starts a
     * new day, which {@code Do.daily} and {@code Goal.done(…).since} take.
     */
    public static final DeclaredCall<Reset> RESET = ComponentType.part(Reset.class)
            .writtenAs(Reset::daily);

    @Override
    public List<ComponentType<?>> components() {
        return List.of(PLAN_SHAPE, TIER_SHAPE, GOAL_OF_SHAPE, GOAL_DONE_SHAPE, KEEP_SHAPE, DO_SHAPE, RETRY_AGAIN_SHAPE,
                RETRY_LATER_SHAPE, RETRY_NEVER_SHAPE, NEED_AT_LEAST_SHAPE, NEED_AT_MOST_SHAPE, NEED_EQUAL_TO_SHAPE,
                NEED_IS_SHAPE, NEED_ABOVE_SHAPE, NEED_BELOW_SHAPE, NEED_NOT_SHAPE, RESET);
    }

    // ---- a plan ----------------------------------------------------------------------------------------

    /**
     * {@code Plan.of(Plan.tier(…), …)}: the tiers, most important first. A plan with no tier, the {@code plan}
     * parameter's "run nothing", is written {@code Plan.NONE}.
     */
    public static final DeclaredCall<Plan> PLAN_SHAPE = ComponentType.part(Plan.class)
            .writtenAsEach(Plan::of, Plan::tiers)
            .constants(Plan.NONE)
            .builtBy((Ref.Of1<Plan.Tier[], Plan>) PlanTypes::plan);

    /** {@code Plan.of} of tiers read back, none being {@code Plan.NONE}: {@code of} refuses none. */
    private static Plan plan(Plan.Tier... tiers) {
        return tiers.length == 0 ? Plan.NONE : Plan.of(tiers);
    }

    /** {@code Plan.tier(Goals.A, Goals.B)}: goals with no order among them, each a reference to its constant. */
    public static final DeclaredCall<Plan.Tier> TIER_SHAPE = ComponentType.part(Plan.Tier.class)
            .writtenAsEach(Plan::tier, Plan.Tier::goals);

    /**
     * {@code Goal.of(check)}: a bot method's reference, which the goal wraps in a {@code Condition.of}, or the test of a
     * fact. Its links ({@code .when(…)}, {@code .keeps(…)}) are the bot's calls, read by running them and edited as its
     * expression.
     */
    public static final DeclaredCall<Goal.Of> GOAL_OF_SHAPE = ComponentType.part(Goal.Of.class)
            .<BooleanSupplier, Goal>writtenAs(Goal::of,
                    goal -> goal.check() instanceof Condition.Of(BooleanSupplier method) ? method : goal.check());

    /**
     * {@code Keep.into(Progress::boundGameId, Progress::gameId)} (2026-12-09): what a goal keeps the first time it holds,
     * each fact as the method reference it is written as.
     */
    public static final DeclaredCall<Keep> KEEP_SHAPE = ComponentType.part(Keep.class)
            .<Params.Of, Params.Of, Keep>writtenAs(Keep::into, Keep::into, Keep::from);

    /**
     * {@code Goal.done(() -> Screens.ARENA.fight)}, and {@code .within(Duration)} or {@code .since(Reset)} when its last
     * time is bounded; {@code .when(…)} too. Each link is the bot's call, edited as its expression.
     */
    public static final DeclaredCall<Goal.Done> GOAL_DONE_SHAPE = ComponentType.part(Goal.Done.class)
            .writtenAs(Goal::done);

    // ---- an action -------------------------------------------------------------------------------------

    /**
     * {@code Do.press(input)} and each link it has ({@code .serves(…)}, {@code .needs(…)}, {@code .until(…)}, the
     * flags): the bot's calls, edited as its expression, a condition's lambda kept as written.
     */
    public static final DeclaredCall<Do> DO_SHAPE = ComponentType.part(Do.class)
            .writtenAs(Do::press);

    /** {@code Retry.again(times)}. */
    public static final DeclaredCall<Retry.Again> RETRY_AGAIN_SHAPE = ComponentType.part(Retry.Again.class)
            .writtenAs(Retry::again);

    /** {@code Retry.later(Duration)}. */
    public static final DeclaredCall<Retry.Later> RETRY_LATER_SHAPE = ComponentType.part(Retry.Later.class)
            .writtenAs(Retry::later, Retry.Later::after);

    /** {@code Retry.never()}. */
    public static final DeclaredCall<Retry.Never> RETRY_NEVER_SHAPE = ComponentType.part(Retry.Never.class)
            .<Retry>writtenAs(Retry::never);

    // ---- what is needed of a fact ----------------------------------------------------------------------

    /*
     * Need.atLeast(Progress::gold, 100) is the same test as Need.when(Progress::gold).atLeast(100), marked as written
     * by Need (ParamCheck.byNeed) so each is written back as it was: the host writes a value by the call that rebuilds
     * it equal. Each is built here, not by calling Need, which asks the fact which parameter it names: the host holds
     * the reference the bot wrote as a stand-in, which answers nothing. Need.above, below and not are a Condition.Not
     * of one.
     */

    /** {@code Need.atLeast(Progress::gold, 100)}. */
    public static final DeclaredCall<ParamCheck> NEED_AT_LEAST_SHAPE = ComponentType.part(ParamCheck.class)
            .<Params.Of<Object, Integer>, Integer, Condition>writtenAs(Need::atLeast, part(PlanTypes::fact),
                    part(ParamCheck::value))
            .builtBy((Ref.Of2<Params.Of<?, ?>, Number, ParamCheck>) PlanTypes::atLeast);

    /** {@code Need.atMost(Progress::energy, 0)}. */
    public static final DeclaredCall<ParamCheck> NEED_AT_MOST_SHAPE = ComponentType.part(ParamCheck.class)
            .<Params.Of<Object, Integer>, Integer, Condition>writtenAs(Need::atMost, part(PlanTypes::fact),
                    part(ParamCheck::value))
            .builtBy((Ref.Of2<Params.Of<?, ?>, Number, ParamCheck>) PlanTypes::atMost);

    /** {@code Need.equalTo(Progress::rank, "gold")}. */
    public static final DeclaredCall<ParamCheck> NEED_EQUAL_TO_SHAPE = ComponentType.part(ParamCheck.class)
            .<Params.Of<Object, String>, String, Condition>writtenAs(Need::equalTo, part(PlanTypes::fact),
                    part(ParamCheck::value))
            .builtBy((Ref.Of2<Params.Of<?, ?>, Comparable<?>, ParamCheck>) PlanTypes::equalTo);

    /** {@code Need.is(Progress::guildJoined)}. */
    public static final DeclaredCall<ParamCheck> NEED_IS_SHAPE = ComponentType.part(ParamCheck.class)
            .<Params.Of<Object, Boolean>, Condition>writtenAs(Need::is, part(PlanTypes::fact))
            .builtBy((Ref.Of1<Params.Of<?, ?>, ParamCheck>) PlanTypes::isTrue);

    /** {@code Need.above(Progress::gold, 100)}: not at most. */
    public static final DeclaredCall<Condition.Not> NEED_ABOVE_SHAPE = ComponentType.part(Condition.Not.class)
            .<Params.Of<Object, Integer>, Integer, Condition>writtenAs(Need::above, part(PlanTypes::notFact),
                    part(PlanTypes::notLimit))
            .builtBy((Ref.Of2<Params.Of<?, ?>, Number, Condition.Not>) PlanTypes::above);

    /** {@code Need.below(Progress::gold, 100)}: not at least. */
    public static final DeclaredCall<Condition.Not> NEED_BELOW_SHAPE = ComponentType.part(Condition.Not.class)
            .<Params.Of<Object, Integer>, Integer, Condition>writtenAs(Need::below, part(PlanTypes::notFact),
                    part(PlanTypes::notLimit))
            .builtBy((Ref.Of2<Params.Of<?, ?>, Number, Condition.Not>) PlanTypes::below);

    /** {@code Need.not(Progress::guildJoined)}: not true. */
    public static final DeclaredCall<Condition.Not> NEED_NOT_SHAPE = ComponentType.part(Condition.Not.class)
            .<Params.Of<Object, Boolean>, Condition>writtenAs(Need::not, part(PlanTypes::notFact))
            .builtBy((Ref.Of1<Params.Of<?, ?>, Condition.Not>) PlanTypes::notTrue);

    private static ParamCheck atLeast(Params.Of<?, ?> fact, Number limit) {
        return need(fact, Test.AT_LEAST, limit);
    }

    private static ParamCheck atMost(Params.Of<?, ?> fact, Number limit) {
        return need(fact, Test.AT_MOST, limit);
    }

    private static ParamCheck equalTo(Params.Of<?, ?> fact, Comparable<?> wanted) {
        return need(fact, Test.IS, wanted);
    }

    private static ParamCheck isTrue(Params.Of<?, ?> fact) {
        return need(fact, Test.IS_TRUE, null);
    }

    private static Condition.Not above(Params.Of<?, ?> fact, Number limit) {
        return new Condition.Not(atMost(fact, limit));
    }

    private static Condition.Not below(Params.Of<?, ?> fact, Number limit) {
        return new Condition.Not(atLeast(fact, limit));
    }

    private static Condition.Not notTrue(Params.Of<?, ?> fact) {
        return new Condition.Not(isTrue(fact));
    }

    /** {@code fact}'s test as {@code Need} writes it; throws with no fact, which is then no such call. */
    private static ParamCheck need(Params.Of<?, ?> fact, Test test, Object value) {
        return new ParamCheck(Need.when(fact), test, value, true);
    }

    /** {@code read} as the part type javac picked {@code Need}'s overload by; a check holds its limit untyped. */
    @SuppressWarnings("unchecked")
    private static <T, P> Function<T, P> part(Function<? super T, ?> read) {
        return (Function<T, P>) read;
    }

    private static Params.Of<?, ?> fact(ParamCheck check) {
        return check.when().parameter();
    }

    /** The fact a negated test is of; null for the negation of anything else, which none of these calls writes. */
    private static Params.Of<?, ?> notFact(Condition.Not not) {
        return not.condition() instanceof ParamCheck check ? fact(check) : null;
    }

    private static Object notLimit(Condition.Not not) {
        return not.condition() instanceof ParamCheck check ? check.value() : null;
    }
}
