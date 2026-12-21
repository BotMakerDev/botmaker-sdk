// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.Runs;
import com.botmaker.plugin.api.TraceLine;
import com.botmaker.plugin.api.run.Pin;
import com.botmaker.plugin.api.run.RunEntry;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.screens.WalkWords;
import com.botmaker.sdk.plugin.run.RunAwait;
import com.botmaker.sdk.plugin.run.SdkRuns;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunWalksTest {

    /** A host whose run of the entry says {@code lines}, or never starts. */
    static final class Host implements Runs {
        final List<Consumer<Boolean>> states = new ArrayList<>();
        final List<Consumer<TraceLine>> traces = new ArrayList<>();
        final List<String> lines;
        final boolean starts;
        List<Pin> pinned;
        Map<String, ?> given;

        Host(boolean starts, String... lines) {
            this.starts = starts;
            this.lines = List.of(lines);
        }

        @Override
        public void start(RunEntry entry, Map<String, ?> arguments, List<Pin> pins) {
            given = arguments;
            pinned = pins;
            if (!starts) return;
            Thread.ofVirtual().start(() -> {
                states.forEach(state -> state.accept(true));
                lines.forEach(text -> traces.forEach(trace -> trace.accept(new TraceLine(Instant.now(),
                        TraceLine.Level.INFO, "Bot", text, 1, "", "", "", OptionalInt.empty(), Optional.empty()))));
                states.forEach(state -> state.accept(false));
            });
        }

        @Override
        public void start() {
        }

        @Override
        public void stop() {
        }

        @Override
        public boolean isRunning() {
            return false;
        }

        @Override
        public OptionalLong pid() {
            return OptionalLong.empty();
        }

        @Override
        public AutoCloseable onStateChanged(Consumer<Boolean> listener) {
            states.add(listener);
            return () -> states.remove(listener);
        }

        @Override
        public AutoCloseable onTelemetry(Consumer<byte[]> listener) {
            return () -> {
            };
        }

        @Override
        public AutoCloseable onTrace(Consumer<TraceLine> listener) {
            traces.add(listener);
            return () -> traces.remove(listener);
        }
    }

    private static final RunEntry WALK = SdkRuns.entry(SdkRuns.WALK_TO_SCREEN).orElseThrow();

    @Test
    void theWalksRunAnswersWithItsLastLine() {
        Host host = new Host(true, "On Home.", WalkWords.ENDED + "On Choose an account. Walked: Home › Choose an account.");
        List<Pin> pins = List.of(Pin.written("place=x"));
        RunAwait.Ended ended = RunWalks.await(host, WALK, Map.of("screen", "CHOOSE"), pins, Duration.ofSeconds(5),
                Duration.ofSeconds(5));
        assertEquals(new RunAwait.Ended("On Choose an account. Walked: Home › Choose an account.", true), ended);
        assertEquals(pins, host.pinned);
        assertEquals(Map.of("screen", "CHOOSE"), host.given);
        assertTrue(host.states.isEmpty() && host.traces.isEmpty(), "its listeners are closed");

        RunAwait.Ended silent = RunWalks.await(new Host(true, "Started."), WALK, Map.of(), List.of(),
                Duration.ofSeconds(5), Duration.ofSeconds(5));
        assertTrue(!silent.walked() && silent.words().contains("ended without saying"), silent.toString());
    }

    @Test
    void aRunThatNeverStartsSaysWhereToLook() {
        RunAwait.Ended ended = RunWalks.await(new Host(false), WALK, Map.of(), List.of(), Duration.ofMillis(50),
                Duration.ofSeconds(1));
        assertFalse(ended.walked());
        assertTrue(ended.words().contains("did not start") && ended.words().contains("status line"), ended.words());
    }

    @Test
    void thePlaceIsPinnedAsAValueTheHostWrites() {
        Pin pin = RunWalks.placePin(" BotMaker_android-34_v1 (2) ").orElseThrow();
        assertEquals(SdkValues.PLACE.id(), pin.pool());
        assertEquals(Place.android("BotMaker_android-34_v1 (2)"), pin.value());
        assertTrue(pin.written().isEmpty(), "the SDK writes no Java");
        assertEquals(Optional.empty(), RunWalks.placePin(""));
    }

    @Test
    void theEntryWalksToTheScreenItIsGiven() {
        assertFalse(WALK.onBar(), "started by the map tools only");
        assertEquals(Optional.of("On Home."), WalkWords.ended("[Bot] " + WalkWords.ENDED + "On Home. "));
        assertEquals(Optional.empty(), WalkWords.ended("On Home."));
    }
}
