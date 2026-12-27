// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.internal.plan.Round.Block;
import com.botmaker.sdk.internal.plan.Round.Why;

import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.function.Function;

/** What {@link Planner} found, in words: the one place, so a run's report and the Goals tab say the same thing. */
public final class PlanWords {

    private static final DateTimeFormatter TODAY = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter ANOTHER_DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Function<Goal, Optional<String>> names;
    private final Clock clock;

    /** Words naming a goal by {@code names}, and a time in {@code clock}'s zone, with its day when that is not today. */
    public PlanWords(Function<Goal, Optional<String>> names, Clock clock) {
        this.names = names;
        this.clock = clock;
    }

    /** {@code why} in a few words. */
    public String why(Why why) {
        return switch (why) {
            case Why.Ready ignored -> "ready";
            case Why.LastResort ignored -> "last resort";
            case Why.Unknown ignored -> "possible, not known yet";
            case Why.Needs needs -> "after " + name(needs.goal()) + " (" + needs.actions()
                    + (needs.actions() == 1 ? " action)" : " actions)");
            case Why.Waiting waiting -> "waits until " + time(waiting.until());
            case Why.Blocked blocked -> "blocked: " + block(blocked.block());
            case Why.CannotMeet cannot -> "needs " + name(cannot.goal()) + ", which nothing can meet now";
            case Why.TooDeep deep -> "needs " + name(deep.goal()) + ", too many goals deep";
            case Why.Loop loop -> "needs " + name(loop.goal()) + ", which needs it";
        };
    }

    private static String block(Block block) {
        return switch (block) {
            case INPUT -> "its input cannot be pressed now";
            case NO_INPUT -> "its screen has no such input";
            case CONDITION -> "something it needs says no";
            case ENDED -> "its end has come";
            case DONE_FOR_GOOD -> "done for good";
            case DONE_BEFORE_ACCOUNTS -> "done before accounts were told apart";
            case GIVEN_UP -> "given up after its tries";
            case NO_WAY_THERE -> "no way to its screen";
        };
    }

    /** {@code at} as a person reads it: {@code 12:50}, its day before it when that is not today. */
    public String time(Instant at) {
        ZonedDateTime then = at.atZone(clock.getZone());
        boolean today = then.toLocalDate().equals(clock.instant().atZone(clock.getZone()).toLocalDate());
        return (today ? TODAY : ANOTHER_DAY).format(then);
    }

    private String name(Goal goal) {
        return Optional.ofNullable(goal).flatMap(names).orElse("a goal");
    }
}
