// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.sdk.internal.explore.Agent;
import com.botmaker.sdk.internal.explore.ExploreEvent;
import com.botmaker.sdk.internal.explore.ExploreLoop;
import com.botmaker.sdk.internal.explore.JournalView;
import com.botmaker.sdk.internal.explore.Stop;
import com.botmaker.sdk.internal.explore.StopKind;
import com.botmaker.sdk.internal.explore.StopRole;

import java.util.List;
import java.util.Optional;

/**
 * What an explore run does at this moment, off its journal alone: {@code who} does {@code what} since
 * {@code sinceMs}, and {@code why}, empty when the journal does not say. {@link Agent#UNKNOWN} is the run waiting on
 * somebody who is not of the crew: the user, or the Claude that drives a run without one.
 */
record RunNow(Agent who, String what, String why, long sinceMs) {

    /** What the run of {@code read} does at {@code nowMs}; empty before one began and once it ended. */
    static Optional<RunNow> of(JournalView read, long nowMs) {
        if (!read.running()) return Optional.empty();
        return Optional.of(read.open().map(stop -> onStop(read, stop, nowMs)).orElseGet(() -> exploring(read)));
    }

    /** The run waits on {@code stop}: whoever has it, or whoever must take it. */
    private static RunNow onStop(JournalView read, Stop stop, long nowMs) {
        long since = stoppedAt(read, stop);
        String why = ledTo(read, stop);
        if (read.settled(stop)) return new RunNow(Agent.EXPLORER, "writes what the page settled", why, since);
        Optional<ExploreEvent.Leased> lease = read.leaseOf(stop.id());
        StopRole role = lease.map(ExploreEvent.Leased::role).orElseGet(() -> read.roleOf(stop));
        if (role == StopRole.USER) {
            return new RunNow(Agent.UNKNOWN, "waits on you: " + read.asked(stop.id()).orElseGet(() -> about(stop)),
                    why, since);
        }
        Agent worker = Agent.of(role);
        if (!read.crewed() || worker == Agent.UNKNOWN) {
            return new RunNow(Agent.UNKNOWN, "waits on Claude: " + about(stop), why, since);
        }
        if (nowMs < read.limitedUntil()) {
            return new RunNow(worker, "waits for the usage limit, until " + ExploreLines.clock(read.limitedUntil()), why,
                    since);
        }
        if (lease.isPresent()) return new RunNow(worker, verb(worker) + about(stop), why, lease.get().at());
        return worker == Agent.EXPLORER ? new RunNow(worker, verb(worker) + about(stop), why, since)
                : new RunNow(Agent.COORDINATOR, "hands the " + worker.displayName() + " " + about(stop), why, since);
    }

    private static String verb(Agent worker) {
        return switch (worker) {
            case READER -> "reads ";
            case EVALUATOR -> "judges ";
            case MECHANIC -> "repairs ";
            case EXPLORER, COORDINATOR, UNKNOWN -> "works on ";
        };
    }

    /** The screen {@code stop} is on, then what it lacks; an unknown screen lacks only its place on the map. */
    private static String about(Stop stop) {
        String on = stop.screen() == null || stop.screen().isBlank() ? "a screen not on the map" : stop.screen();
        boolean said = stop.kind() == StopKind.UNKNOWN_SCREEN || stop.missing() == null || stop.missing().isBlank();
        return said ? on : on + ": " + stop.missing();
    }

    /** No stop is open: the Explorer's own last step. */
    private static RunNow exploring(JournalView read) {
        for (ExploreEvent event : read.events().reversed()) {
            RunNow step = switch (event) {
                case ExploreEvent.Tried e -> explorer("pressed " + e.screen() + "." + e.by(), reason(e.mode()), e.at());
                case ExploreEvent.Refused e -> explorer("did not press " + e.screen() + "." + e.by(),
                        e.why() == null ? "" : e.why(), e.at());
                case ExploreEvent.NewScreen e -> explorer("is on " + e.screen(),
                        e.from() == null ? "" : e.from() + "." + e.by() + " opened it", e.at());
                case ExploreEvent.Restarted e -> explorer("starts again on the rebuilt SDK", "", e.at());
                default -> null;
            };
            if (step != null) return step;
        }
        return explorer("starts", "", read.beganAt());
    }

    private static RunNow explorer(String what, String why, long at) {
        return new RunNow(Agent.EXPLORER, what, why, at);
    }

    /** Why a press chosen in {@code mode} was; empty for a mode this SDK does not know. */
    private static String reason(ExploreLoop.Mode mode) {
        return switch (mode == null ? ExploreLoop.Mode.UNKNOWN : mode) {
            case UNTRIED -> "it was never pressed";
            case PLAN -> "the bot's plan asks for it";
            case WALK -> "it leads to a screen with buttons never pressed";
            case BEST -> "it is the likeliest way to what to map";
            case UNKNOWN -> "";
        };
    }

    /** When the run last stopped on {@code stop}. */
    private static long stoppedAt(JournalView read, Stop stop) {
        return read.events().stream()
                .filter(e -> e instanceof ExploreEvent.Stopped stopped && stopped.stop().id().equals(stop.id()))
                .mapToLong(ExploreEvent::at).reduce((first, last) -> last).orElse(stop.at());
    }

    /** The last press before the run first stopped on {@code stop}, which led there; empty when it pressed none. */
    private static String ledTo(JournalView read, Stop stop) {
        List<ExploreEvent> events = read.events();
        String press = "";
        for (ExploreEvent event : events) {
            if (event instanceof ExploreEvent.Stopped stopped && stopped.stop().id().equals(stop.id())) break;
            if (event instanceof ExploreEvent.Tried tried) press = tried.screen() + "." + tried.by() + " was pressed";
        }
        return press;
    }
}
