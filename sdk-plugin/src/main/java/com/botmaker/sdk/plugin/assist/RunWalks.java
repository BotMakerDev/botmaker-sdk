// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.plugin.api.run.Pin;
import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.sdk.internal.screens.WalkWords;
import com.botmaker.sdk.plugin.run.RunAwait;
import com.botmaker.sdk.plugin.run.SdkRuns;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A walk the map tools hand to a run of the bot (spec {@code 2026-12-06-tool-walks-and-rests-design.md}, the walk
 * entry): a way through a field typing a parameter is typed only by a run, dealt the bot's values and holding its
 * secret door. The tools start <em>Walk to screen</em> pinned to the place they look at, plus the call's own pins, wait
 * for its end and answer with its words.
 */
final class RunWalks {

    /** How long the run is given to start: past it, the host refused it, saying why on its status line. */
    static final Duration START_WAIT = Duration.ofSeconds(30);
    /** How long the walk is given, its start included: a game brought up, then every step of the way. */
    static final Duration WALK_WAIT = Duration.ofMinutes(3);

    private RunWalks() {}

    /**
     * Walks to {@code screen} in a run of the bot, pinned to the instance the tools look at and {@code pins}, and
     * answers with the walk's words then {@code why}: refused when a run already goes or the run never started.
     */
    static AgentReply walk(AgentContext context, String screen, List<String> pins, String why) {
        Runs runs = context.services().runs();
        if (runs.isRunning()) {
            return AgentReply.refused(why + " Only a run of the bot types it, and a run is going: stop it, then ask "
                    + "again.");
        }
        Optional<RunEntry> entry = SdkRuns.entry(SdkRuns.WALK_TO_SCREEN);
        if (entry.isEmpty()) return AgentReply.refused("The SDK declares no " + SdkRuns.WALK_TO_SCREEN + " run.");
        List<Pin> all = new ArrayList<>();
        CaptureSource source = Frames.emulator(context);
        if (source != null && source.base() instanceof EmulatorSource emulator) {
            placePin(emulator.instanceName()).ifPresent(all::add);
        }
        if (pins != null) pins.stream().filter(pin -> pin != null && !pin.isBlank()).map(Pin::written)
                .forEach(all::add);
        RunAwait.Ended ended = await(runs, entry.get(), Map.of("screen", screen), all, START_WAIT, WALK_WAIT);
        String said = ended.words() + " (" + why + " A run of the bot walked it.)";
        return ended.walked() && !ended.words().startsWith(WalkWords.NOT_THERE) ? AgentReply.text(said)
                : AgentReply.refused(said);
    }

    /** The pin of the place {@code instance} names: the bot's {@code place()} pool, which the host writes; empty for none. */
    static Optional<Pin> placePin(String instance) {
        if (instance == null || instance.isBlank()) return Optional.empty();
        return Optional.of(Pin.of(SdkValues.PLACE, Place.android(instance.strip())));
    }

    /**
     * Starts {@code entry} with {@code arguments} and {@code pins} on {@code runs} and waits for its end: the walk's
     * words from its last line ({@link WalkWords#ENDED}), or why there are none.
     */
    static RunAwait.Ended await(Runs runs, RunEntry entry, Map<String, ?> arguments, List<Pin> pins, Duration start,
                                Duration end) {
        return RunAwait.await(runs, entry, arguments, pins, start, end, WalkWords::ended);
    }
}
