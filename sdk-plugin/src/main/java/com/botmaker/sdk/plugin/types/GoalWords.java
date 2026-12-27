// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.internal.signin.SignedInCheck;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/** What a goal asks, in words: the one place, so the Goals view and {@code list_goals} say the same thing. */
public final class GoalWords {

    private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("HH:mm");

    private GoalWords() {}

    /**
     * What {@code goal} asks: {@code Progress › gold at least 100}, {@code ARENA.fight done within 1h}. {@code actions}
     * names an action the bot's map holds, {@code zone} is the game's, which a reset naming none is in.
     */
    public static String said(Goal goal, Function<Do, Optional<String>> actions, ZoneId zone) {
        String asks = switch (goal) {
            case Goal.Done done -> action(done.action(), actions) + " done" + (done.within() != null
                    ? " within " + duration(done.within()) : done.since() != null ? " " + since(done.since(), zone) : "");
            case Goal.Of of -> condition(of.check());
        };
        return asks + (goal.when() == null ? "" : ", while " + condition(goal.when()))
                + (goal.keeps() == null ? "" : "; keeps " + named(ScreenTypes.nameOf(goal.keeps().from())) + " into "
                + named(ScreenTypes.nameOf(goal.keeps().into())));
    }

    /** What {@code check} tests; {@code its own check} for one that names nothing. */
    public static String condition(BooleanSupplier check) {
        return switch (check) {
            case Condition.Not not -> "not (" + condition(not.condition()) + ")";
            case Condition.All all -> joined(all.conditions(), " and ");
            case Condition.Any any -> joined(any.conditions(), " or ");
            case Condition.Xor xor -> joined(xor.conditions(), " or else ");
            case ParamCheck param -> ScreenTypes.test(param, GoalWords::named);
            case SignedInCheck signed -> "signed in to " + named(ScreenTypes.nameOf(signed.email()));
            case null, default -> {
                String source = ScreenTypes.sourceOf(check);
                yield source.isBlank() ? "its own check" : named(source);
            }
        };
    }

    private static String joined(List<Condition> conditions, String by) {
        return "(" + String.join(by, conditions.stream().map(GoalWords::condition).toList()) + ")";
    }

    /** {@code reference}, a method reference, as the bot's windows show a parameter: {@code Progress › gold}. */
    private static String named(String reference) {
        return reference.replace("::", " › ");
    }

    /** The action {@code named}, {@code SCREEN.field}: the map's, or, read off the bot's Java alone, a reference to it. */
    private static String action(Supplier<?> named, Function<Do, Optional<String>> actions) {
        Optional<String> name = switch (named.get()) {
            case Do action -> actions.apply(action);
            case Input input -> Optional.ofNullable(BotConstants.inputName(input))
                    .map(each -> each.screen() + "." + each.field());
            case null, default -> Optional.empty();
        };
        return name.orElse("an action");
    }

    /** {@code since 05:00 (Europe/Paris)}: the reset's time, in its zone or else the game's, as the run reads it. */
    private static String since(Reset reset, ZoneId zone) {
        return "since " + AT.format(reset.at()) + " (" + (reset.zone() != null ? reset.zone() : zone).getId() + ")";
    }

    private static String duration(Duration d) {
        if (d.toDaysPart() > 0 && d.toHoursPart() == 0 && d.toMinutesPart() == 0) return d.toDays() + "d";
        if (d.toHours() > 0 && d.toMinutesPart() == 0) return d.toHours() + "h";
        return d.toMinutes() + "min";
    }

    /** How long before {@code now} {@code at} was: {@code just now}, {@code 5 min ago}, {@code 3 h ago}, {@code 2 days ago}. */
    public static String ago(Instant at, Instant now) {
        Duration gone = Duration.between(at, now);
        if (gone.toMinutes() < 1) return "just now";
        if (gone.toHours() < 1) return gone.toMinutes() + " min ago";
        if (gone.toDays() < 2) return gone.toHours() + " h ago";
        return gone.toDays() + " days ago";
    }
}
