// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.calls.Ending;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.plan.SetupGoal;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.internal.screens.Conditions;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * The setup walk (2026-12-07, spec {@code 2026-12-07-game-setup-layer-design.md} § The setup walk): the bot's setup
 * plan, then {@link SetupGoal#READY} as its last tier, run by the planner until every goal that applies is met, for at
 * most {@link #LIMIT}. A goal whose {@code .when} says no is skipped; one whose check cannot answer is unmet. No account
 * is dealt to a walk: a typed parameter or a called bot ends it ({@link #refuseAccount}).
 *
 * <p>Its end is one line of the run's trace, after {@link #ENDED}: {@code met <fingerprint> <bot>}, or {@code unmet
 * <fingerprint> <why>}, which the plugin side reads back ({@link #read}).
 */
public final class SetupRun {

    /** The longest a walk runs, from the game's start. */
    public static final Duration LIMIT = Duration.ofMinutes(20);
    /** Why a walk that would sign in ends. */
    public static final String NEEDS_ACCOUNT = "the setup needs an account; setup never signs in";
    /** What starts a walk's last line. */
    public static final String ENDED = "Set up the game: ";
    /** The fingerprint a walk that ended before it read one says. */
    public static final String NO_FINGERPRINT = "-";

    private static final String MET = "met";
    private static final String UNMET = "unmet";
    private static final String READY_NAME = "the ready screen";
    /** How many times a walk goes to the ready screen by the map before it says the screen is not met. */
    private static final int WALKS_TO_READY = 3;
    private static final AtomicBoolean WALKING = new AtomicBoolean();

    private SetupRun() {}

    /** How a walk ended. */
    public sealed interface Verdict permits Met, Unmet {}

    /** Every goal that applies is met. */
    public record Met() implements Verdict {}

    /** The walk ended short, for {@code why}. */
    public record Unmet(String why) implements Verdict {}

    /**
     * A walk's last line read back: whether it met its goals, the fingerprint of the setup it walked
     * ({@link #NO_FINGERPRINT} when none was read), the bot it walked for when met, why not otherwise.
     */
    public record Said(boolean met, String fingerprint, String bot, String why) {}

    /** Whether a setup walk runs in this JVM now. */
    public static boolean walking() {
        return WALKING.get();
    }

    /** Ends a walk that would use an account: a typed parameter or a called bot. Nothing outside a walk. */
    public static void refuseAccount() {
        if (WALKING.get()) throw Ending.fail(NEEDS_ACCOUNT);
    }

    /** {@code authors}' tiers, then one tier holding {@code ready}. */
    public static Plan walkPlan(Plan authors, Goal ready) {
        List<Plan.Tier> tiers = new ArrayList<>(authors == null ? List.of() : authors.tiers());
        tiers.add(Plan.tier(ready));
        return new Plan(tiers);
    }

    /** Walks {@code authors} then the map's ready screen on the game the run plays, its goals named by {@code holders}. */
    public static Verdict walk(Plan authors, Class<?>... holders) {
        ScreenGraph map = ScreenMaps.installed();
        Map<Goal, String> names = RunGame.names(holders);
        return walk(authors, SetupGoal.READY, map, DoneRecords.run(), RunGame.on(map), names::get,
                BotSettings.current().stuckAfter());
    }

    /** The fingerprint of {@code authors} on the installed map, its goals named by {@code holders}. */
    public static String fingerprint(Plan authors, Class<?>... holders) {
        return SetupFingerprint.of(authors, ScreenMaps.installed(), RunGame.names(holders)::get);
    }

    /** The walk of {@code authors} then {@code ready} through {@code game}; a stop ends it by its throw. */
    static Verdict walk(Plan authors, Goal ready, ScreenGraph map, DoneRecords records, PlanRun.Game game,
                        Function<Goal, String> names, Duration stuckAfter) {
        Plan plan = walkPlan(authors, ready);
        Function<Goal, String> named = goal -> goal == ready ? READY_NAME
                : Objects.requireNonNullElse(names.apply(goal), "a goal");
        PlanRun run = new PlanRun(plan, map, records, game, named, stuckAfter);
        Plan theAuthors = authors == null ? Plan.NONE : authors;
        Instant until = records.clock().instant().plus(LIMIT);
        int walksToReady = 0;
        WALKING.set(true);
        try {
            while (records.clock().instant().isBefore(until)) {
                Optional<PlanRun.End> end = run.round();
                if (end.isEmpty()) continue;
                // No action serves the ready screen: once the author's goals leave nothing else, the map walks there
                // (from Consent, past the download, 2026-12-07), and the plan is asked again.
                Optional<String> readyScreen = map.ready();
                if (end.get() == PlanRun.End.STUCK && readyScreen.isPresent() && walksToReady < WALKS_TO_READY
                        && unmet(theAuthors, map, records, named).isEmpty()) {
                    walksToReady++;
                    if (game.walk(readyScreen.get())) continue;
                }
                List<String> unmet = unmet(plan, map, records, named);
                return switch (end.get()) {
                    case MET -> unmet.isEmpty() ? new Met() : new Unmet(String.join("; ", unmet));
                    case STUCK -> new Unmet("nothing can be done for what is left: "
                            + (unmet.isEmpty() ? "a goal of its tier" : String.join("; ", unmet)));
                    case TOO_DEEP -> new Unmet("a goal needs goals nested more than " + Planner.DEEPEST + " deep");
                };
            }
            List<String> unmet = unmet(plan, map, records, named);
            return new Unmet("it did not end in " + LIMIT.toMinutes() + " minutes"
                    + (unmet.isEmpty() ? "" : ": " + String.join("; ", unmet)));
        } catch (Ending.Failed failed) {
            return new Unmet(failed.getMessage());
        } finally {
            WALKING.set(false);
        }
    }

    /** Each goal of {@code plan} that applies and is not met, in words; empty when every one is. */
    static List<String> unmet(Plan plan, ScreenGraph map, DoneRecords records, Function<Goal, String> named) {
        List<String> unmet = new ArrayList<>();
        for (Plan.Tier tier : plan.tiers()) {
            for (Goal goal : tier.goals()) {
                if (goal.applies() == Answer.NO) continue;
                Answer answer = switch (goal) {
                    case Goal.Done done -> Conditions.answer((Condition) () -> Readiness.met(done, map, records));
                    case Goal.Of of -> Conditions.answer(of);
                };
                if (answer == Answer.YES) continue;
                unmet.add(named.apply(goal) + (answer == Answer.UNKNOWN ? " is unknown" : " is not met"));
            }
        }
        return unmet;
    }

    /** The last line of a walk that ended with {@code verdict}, of the setup {@code fingerprint}, for {@code bot}. */
    public static String said(Verdict verdict, String fingerprint, String bot) {
        String print = fingerprint == null || fingerprint.isBlank() ? NO_FINGERPRINT : fingerprint;
        return switch (verdict) {
            case Met met -> ENDED + MET + " " + print + " " + (bot == null || bot.isBlank() ? "?" : bot.strip());
            // One line, so a why of several reads back whole.
            case Unmet(String why) -> ENDED + UNMET + " " + print + " "
                    + (why == null ? "" : why.strip().replaceAll("\\s+", " "));
        };
    }

    /** The words of a walk's last line, after {@link #ENDED}; empty for another line. */
    public static Optional<String> ended(String line) {
        if (line == null) return Optional.empty();
        int at = line.indexOf(ENDED);
        return at < 0 ? Optional.empty() : Optional.of(line.substring(at + ENDED.length()).strip());
    }

    /** {@code words}, a walk's end after {@link #ENDED}, read back; words of no such shape are an unmet end. */
    public static Said read(String words) {
        String[] parts = words == null ? new String[0] : words.strip().split(" ", 3);
        if (parts.length >= 2 && parts[0].equals(MET)) {
            return new Said(true, parts[1], parts.length > 2 ? parts[2] : "", "");
        }
        if (parts.length >= 2 && parts[0].equals(UNMET)) {
            return new Said(false, parts[1], "", parts.length > 2 ? parts[2] : "the walk said no reason");
        }
        return new Said(false, NO_FINGERPRINT, "", words == null || words.isBlank() ? "the walk said nothing" : words);
    }
}
