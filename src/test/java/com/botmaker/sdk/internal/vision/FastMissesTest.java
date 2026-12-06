// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.plugin.api.TraceLine;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.internal.screens.ScreenValues;
import com.botmaker.sdk.internal.trace.RecordingChannel;
import com.botmaker.sdk.internal.trace.SdkRun;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FastMissesTest {

    private RecordingChannel channel;

    @BeforeEach
    void start() {
        FastMisses.reset();
        channel = RecordingChannel.start(false);
    }

    @AfterEach
    void stop() {
        RecordingChannel.stop();
        FastMisses.reset();
    }

    /** On FAST a near miss is a warning carrying screen, picture and score, once per picture; the run goes on. */
    @Test
    void fastRunReportsFailedMatches() {
        SdkRun.screen("Shop");

        assertTrue(FastMisses.missed(Renderer.FAST, "Pictures.BUY", 0.78, 0.85));
        assertFalse(FastMisses.missed(Renderer.FAST, "Pictures.BUY", 0.79, 0.85), "said once per run");
        assertFalse(FastMisses.missed(Renderer.FAST, "Pictures.SELL", 0.40, 0.85), "not on the screen at all");
        assertFalse(FastMisses.missed(Renderer.FAST, "Pictures.OK", 0.93, 0.85), "matched, lost to a look-alike");

        List<TraceLine> warned = channel.lines.stream().filter(line -> line.level() == TraceLine.Level.WARN).toList();
        assertEquals(1, warned.size(), channel.lines.toString());
        TraceLine line = warned.getFirst();
        assertEquals("Shop", line.values().get(ScreenValues.SCREEN));
        assertEquals("Pictures.BUY", line.values().get(ScreenValues.PICTURE));
        assertEquals("0.78", line.values().get(ScreenValues.SCORE));
    }

    /** EXACT draws the same pixels everywhere: a miss there is the bot's to handle, never listed. */
    @Test
    void exactRunListsNoMiss() {
        assertFalse(FastMisses.missed(Renderer.EXACT, "Pictures.BUY", 0.84, 0.85));
        assertTrue(channel.lines.isEmpty());
    }
}
