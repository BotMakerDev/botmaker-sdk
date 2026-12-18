// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.bot.calls.CalledBot;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.text.Words;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * What achieves something on a {@link Screen}: claim, buy, upgrade, fight. A {@code public final} field of its screen
 * beside the input it presses; an input that only leads to another screen needs none, the map walks it.
 *
 * <pre>{@code
 * public final Do claimChest = Do.press(chest).serves(Goals.ENOUGH_GOLD).first().daily(Reset.daily(LocalTime.of(5, 0)));
 * public final Do sellLoot   = Do.press(sellLootButton).serves(Goals.ENOUGH_GOLD).over(() -> Screens.ARENA.fight);
 * public final Do fight      = Do.press(fightButton).serves(Goals.LEVEL_UP).takes(Duration.ofSeconds(40));
 * public final Do closeAd    = Do.press(adClose).onSight();
 * }</pre>
 *
 * <p>It is one input, whose gesture is the input's own; what is no press is a {@link Custom} input. It is no
 * {@link ScreenPart}: what a screen shows is what the map tells it by, what is done there says nothing of that.
 * {@link Navigate#press(Do)} presses one from a flow and keeps its done-record.
 *
 * <p>Studio reads and writes it as {@code Do.press(…)} and its links ({@code PlanTypes.DO_SHAPE}): the two
 * {@code needs} and the conditions {@code until} and {@code checks} are declared there, since a condition crosses as
 * its method reference's text.
 *
 * @param input          what it presses
 * @param serves         the goals it is meant to meet
 * @param goalNeeds      the goals that must be met first
 * @param conditionNeeds what must hold first, and only blocks: a guard such as "never spend gems"
 * @param isFirst        whether it is preferred among the actions serving a goal
 * @param isLast         whether it is the last resort among them
 * @param over           the actions it is tried before, for a goal both serve; named lazily, as screens name each other
 * @param isOnSight      whether it is done whenever its screen shows and it is ready, whatever the goals
 * @param every          how long after it was done it may be done again; null when no such time holds it back
 * @param daily          the game's reset it may be done again from; null when no reset holds it back
 * @param isOnce         whether it is done once for good, once its check held
 * @param until          what ends it: not done once this says yes; null when nothing does
 * @param checks         how a run knows it worked; null when only its press tells
 * @param onFail         what it does once its check says no
 * @param takes          how long it keeps the game busy once pressed (a fight, an animation), beside the walk there;
 *                       null when it takes no time worth counting
 * @param then           the bot it calls once pressed, its end the press's; null when it calls none
 * @param ifShown        words the game may show just after the press, which {@code answeredBy} answers; null when none
 * @param isIfUnmet      whether {@code answeredBy} answers a press that left the goals it serves unmet, read again on
 *                       its screen
 * @param answeredBy     the bot called when {@code ifShown}'s words show, or the goals stay unmet, before the press is
 *                       made once more; null when none
 * @param ranked         the ways {@link #pressFirst} chooses among, by a parameter's order; null for a plain press
 * @param saying         the list whose words {@link #pressFirstSaying} ranks {@code input}'s rows by; null when it
 *                       ranks none
 */
public record Do(Input input, List<Goal> serves, List<Goal> goalNeeds, List<Condition> conditionNeeds, boolean isFirst,
                 boolean isLast, List<Supplier<Do>> over, boolean isOnSight, Duration every, Reset daily,
                 boolean isOnce, Condition until, Condition checks, Retry onFail, Duration takes, CalledBot then,
                 Words ifShown, boolean isIfUnmet, CalledBot answeredBy, Ranked ranked, Saying saying)
        implements ScreenField {

    public Do {
        Objects.requireNonNull(input, "A Do presses an input of its screen, declared above it.");
        serves = List.copyOf(serves);
        goalNeeds = List.copyOf(goalNeeds);
        conditionNeeds = List.copyOf(conditionNeeds);
        over = List.copyOf(over);
        onFail = onFail == null ? Retry.DEFAULT : onFail;
    }

    /** The action of pressing {@code input}, a field of its screen declared above it. */
    public static Do press(Input input) {
        return new Do(input, List.of(), List.of(), List.of(), false, false, List.of(), false, null, null, false, null,
                null, null, null, null, null, false, null, null, null);
    }

    /** These goals too are what it is meant to meet; the planner chains only through what an action serves. */
    public Do serves(Goal... goals) {
        return new Do(input, plus(serves, goals), goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every,
                daily, isOnce, until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** These goals must be met first: an unmet one becomes a sub-goal. */
    public Do needs(Goal... goals) {
        return new Do(input, serves, plus(goalNeeds, goals), conditionNeeds, isFirst, isLast, over, isOnSight, every,
                daily, isOnce, until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** These must hold first: one that says no only blocks. */
    public Do needs(Condition... conditions) {
        return new Do(input, serves, goalNeeds, plus(conditionNeeds, conditions), isFirst, isLast, over, isOnSight,
                every, daily, isOnce, until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** Preferred among the actions serving the same goal; no more a {@link #last}. */
    public Do first() {
        return new Do(input, serves, goalNeeds, conditionNeeds, true, false, over, isOnSight, every, daily, isOnce,
                until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** The last resort among the actions serving the same goal; no more a {@link #first}. */
    public Do last() {
        return new Do(input, serves, goalNeeds, conditionNeeds, false, true, over, isOnSight, every, daily, isOnce,
                until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** Tried before these, for a goal both serve: {@code .over(() -> Screens.ARENA.fight)}. */
    @SafeVarargs
    public final Do over(Supplier<Do>... others) {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, plus(over, others), isOnSight, every,
                daily, isOnce, until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /**
     * Done whenever a run's walk comes to its screen, it shows and it is ready, whatever the goals: an ad closed, a
     * free reward taken. A {@code .popup()} screen closes by its own way out, and no action on it is done on sight.
     */
    public Do onSight() {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, true, every, daily, isOnce,
                until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** Done again only {@code time} after it was last done, in place of any {@link #daily} or {@link #once}. */
    public Do every(Duration time) {
        Objects.requireNonNull(time, "time");
        if (time.isNegative() || time.isZero()) {
            throw new IllegalArgumentException("Do.every takes a time ahead, not " + time + ".");
        }
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, time, null, false,
                until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /**
     * Done again only once the game's {@code reset} has come since, in place of any {@link #every} or {@link #once}:
     * {@code .daily(Reset.daily(LocalTime.of(5, 0)))}.
     */
    public Do daily(Reset reset) {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, null,
                Objects.requireNonNull(reset, "reset"), false, until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** Done once for good, in place of any {@link #every} or {@link #daily}. */
    public Do once() {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, null, null, true,
                until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** Not done once {@code condition} says yes: "fight until the enemy falls". */
    public Do until(Condition condition) {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily, isOnce,
                condition, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** How a run knows it worked: it held unless {@code condition} says no. */
    public Do checks(Condition condition) {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily, isOnce,
                until, condition, onFail, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /** What it does once its check says no, in place of {@link Retry#DEFAULT}. */
    public Do onFail(Retry retry) {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily, isOnce,
                until, checks, retry, takes, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /**
     * How long it keeps the game busy once pressed: a fight, a chest's animation. The planner counts it beside the
     * walk there, so of two actions serving a goal the quicker in all comes first, and a tier's quick ones before its
     * slow ones.
     */
    public Do takes(Duration time) {
        Objects.requireNonNull(time, "time");
        if (time.isNegative() || time.compareTo(Duration.ofDays(1)) > 0) {
            throw new IllegalArgumentException("Do.takes takes a length of time up to a day, not " + time + ".");
        }
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily, isOnce,
                until, checks, onFail, time, then, ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /**
     * Runs {@code bot}, a bot this one links, once the press went as the map says
     * ({@code .then(Bots.GOOGLE_CHOOSE_ACCOUNT)}): the run waits for its end. The call sets nothing: the called bot
     * runs on the values this bot keeps for it and the run's pool row. A call that fails fails the press, kept as one
     * that did not work; one that is stopped stops this run. A press that left elsewhere runs no call.
     */
    public Do then(CalledBot bot) {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily, isOnce,
                until, checks, onFail, takes, Objects.requireNonNull(bot, "bot"), ifShown, isIfUnmet, answeredBy, ranked, saying);
    }

    /**
     * Words the game may show just after the press ({@code .ifShown(Texts.NO_CREDENTIALS)}), which {@link #answeredBy}'s
     * bot answers: a run that sees them within a few seconds of the press calls that bot, presses once more, and only
     * then goes on to {@link #then}. Each press answers them once at most: words seen again fail the press.
     */
    public Do ifShown(Words words) {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily, isOnce,
                until, checks, onFail, takes, then, Objects.requireNonNull(words, "words"), isIfUnmet, answeredBy, ranked, saying);
    }

    /**
     * {@link #answeredBy}'s bot answers a press that left the goals it serves unmet: once the press settled, the run
     * goes back to this screen, reads those goals' facts again, and when one still says no calls that bot, presses
     * once more, then goes on to {@link #then}. A press that led out of the game (another app's page over it, no
     * screen of the map shown) calls that bot first, since the goals cannot be read under that page; back on this
     * screen it presses once more. The game decides, never what another app shows (Sword x Staff's Link Account,
     * 2026-12-11: Google's sign-in page in place of a toast once Play services updated). Each press answers once at
     * most.
     */
    public Do ifUnmet() {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily, isOnce,
                until, checks, onFail, takes, then, ifShown, true, answeredBy, ranked, saying);
    }

    /**
     * The bot, one this bot links, that answers {@link #ifShown}'s words ({@code .answeredBy(Bots.BOTMAKER_GOOGLE_SIGN_IN)}):
     * it runs as {@link #then}'s does, and one that fails fails the press. One of the two without the other is a fault
     * of the map, and a run answers nothing then.
     */
    public Do answeredBy(CalledBot bot) {
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily, isOnce,
                until, checks, onFail, takes, then, ifShown, isIfUnmet, Objects.requireNonNull(bot, "bot"), ranked,
                saying);
    }

    /**
     * Of several inputs of its screen, each named by a constant of the bot's enum, presses the first the screen shows
     * in the order {@code order}'s parameter gives: {@code Do.pressFirst(Running::twoStepWays, TwoStepWay.TAP_YES,
     * listTapYesChoice).or(TwoStepWay.SMS_CODE, listSmsCodeChoice)}. A constant the order leaves out is never
     * pressed, one the order names but no input of the step is skipped; none shown, nothing is pressed. Which ways a
     * screen offers may differ from one run to another (Google's two-step list, by account, 2026-12-11). Its
     * {@link #input} is the first way's, for whatever reads an action's input.
     */
    public static <G, E extends Enum<E>> Do pressFirst(Params.Of<G, List<E>> order, E constant, Input input) {
        Objects.requireNonNull(order, "order");
        return new Do(Objects.requireNonNull(input, "input"), List.of(), List.of(), List.of(), false, false, List.of(),
                false, null, null, false, null, null, null, null, null, null, false, null,
                new Ranked(order, List.of(new Way(Objects.requireNonNull(constant, "constant"), input)), List.of(),
                        null), null);
    }

    /**
     * Presses the row of {@code rows}, a repeated button of its screen, whose words come first in the list
     * {@code order}'s parameter gives: {@code Do.pressFirstSaying(SignIn::codeDevices, deviceRow)}. Each row's words
     * are read on the frame by OCR, never by the app's tree; a row matches an entry when both read the same, case and
     * spaces aside. When no row matches, or the list is empty, the run asks its user to rank the rows it read
     * ({@code Ask.ordered}), keeps the answer in the parameter ({@code Params.set}, so it is changed during a run) and
     * presses the first; the next run asks nothing. Cancelled, the run ends saying so.
     */
    public static <G> Do pressFirstSaying(Params.Of<G, List<String>> order, Input rows) {
        return new Do(Objects.requireNonNull(rows, "rows"), List.of(), List.of(), List.of(), false, false, List.of(),
                false, null, null, false, null, null, null, null, null, null, false, null, null,
                new Saying(Objects.requireNonNull(order, "order")));
    }

    /**
     * One more of {@link #pressFirst}'s ways: {@code input}, pressed when it comes first of those shown; a link of
     * two arguments, recorded like any other.
     */
    public Do or(Enum<?> constant, Input input) {
        if (ranked == null) throw new IllegalStateException("Do.or follows Do.pressFirst.");
        List<Way> ways = new ArrayList<>(ranked.ways());
        ways.add(new Way(Objects.requireNonNull(constant, "constant"), Objects.requireNonNull(input, "input")));
        return new Do(this.input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily,
                isOnce, until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy,
                new Ranked(ranked.order(), ways, ranked.stays(), ranked.spentIf()), saying);
    }

    /**
     * A way of {@link #pressFirst}'s order that is the screen itself: ranked above every way shown, nothing is
     * pressed and the screen is left to its user. Google's Check your phone is the tap-Yes way, and its Try another
     * way link the others: {@code Do.pressFirst(SignIn::twoStepWays, TwoStepWay.SMS_CODE, tryAnotherWayLink)
     * .or(TwoStepWay.BACKUP_CODE, tryAnotherWayLink).staysFor(TwoStepWay.TAP_YES).onSight()} (2026-12-12, the user's
     * call: the order chooses there too).
     */
    public Do staysFor(Enum<?> constant) {
        if (ranked == null) throw new IllegalStateException("Do.staysFor follows Do.pressFirst.");
        List<Enum<?>> stays = new ArrayList<>(ranked.stays());
        if (!stays.contains(Objects.requireNonNull(constant, "constant"))) stays.add(constant);
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily,
                isOnce, until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy,
                new Ranked(ranked.order(), ranked.ways(), stays, ranked.spentIf()), saying);
    }

    /**
     * Words the game shows after one of {@link #pressFirst}'s ways was pressed when that way cannot be used now: the
     * way is then spent for the rest of the run, and every ranked press after it, on any screen, takes the next way
     * its order gives. Google's two-step list offers SMS, and once too many codes were asked its page says so:
     * {@code .spentIf(Texts.TOO_MANY_FAILED_ATTEMPTS)} (2026-12-12, the user's call).
     */
    public Do spentIf(Words words) {
        if (ranked == null) throw new IllegalStateException("Do.spentIf follows Do.pressFirst.");
        return new Do(input, serves, goalNeeds, conditionNeeds, isFirst, isLast, over, isOnSight, every, daily,
                isOnce, until, checks, onFail, takes, then, ifShown, isIfUnmet, answeredBy,
                new Ranked(ranked.order(), ranked.ways(), ranked.stays(), Objects.requireNonNull(words, "words")),
                saying);
    }

    /**
     * {@link #pressFirst}'s order and ways.
     *
     * @param order   the parameter whose list ranks the ways
     * @param ways    each constant and the input of its way, as the step names them
     * @param stays   the constants whose way is the screen itself ({@link #staysFor}): ranked first, nothing is pressed
     * @param spentIf the words that spend the way just pressed for the run ({@link #spentIf}); null when none do
     */
    public record Ranked(Params.Of<?, ? extends List<? extends Enum<?>>> order, List<Way> ways,
                         List<Enum<?>> stays, Words spentIf) {
        public Ranked {
            Objects.requireNonNull(order, "order");
            ways = List.copyOf(ways);
            stays = List.copyOf(stays);
        }
    }

    /**
     * {@link #pressFirstSaying}'s list.
     *
     * @param order the parameter whose words, first first, rank the rows
     */
    public record Saying(Params.Of<?, ? extends List<String>> order) {
        public Saying {
            Objects.requireNonNull(order, "order");
        }
    }

    /** A way of {@link #pressFirst}: its constant and the input pressed for it. */
    public record Way(Enum<?> constant, Input input) {
        public Way {
            Objects.requireNonNull(constant, "constant");
            Objects.requireNonNull(input, "input");
        }
    }

    /** Whether it names both {@link #ifShown}'s words and the bot that {@link #answeredBy answers} them. */
    public boolean answers() {
        return ifShown != null && answeredBy != null;
    }

    /** Whether its {@link #pressFirst ranked} ways are spent by words the game shows ({@link #spentIf}). */
    public boolean spends() {
        return ranked != null && ranked.spentIf() != null;
    }

    /** Whether {@link #answeredBy}'s bot answers a press that left its goals {@link #ifUnmet unmet}. */
    public boolean answersUnmet() {
        return isIfUnmet && answeredBy != null;
    }

    private static <T> List<T> plus(List<T> had, T[] more) {
        List<T> all = new ArrayList<>(had);
        all.addAll(Arrays.asList(more));
        return all;
    }
}
