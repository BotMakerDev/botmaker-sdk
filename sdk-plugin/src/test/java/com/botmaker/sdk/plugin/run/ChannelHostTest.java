// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import com.botmaker.plugin.api.TraceLine;
import com.botmaker.plugin.api.run.Lock;
import com.botmaker.plugin.api.run.RunStatus;
import com.botmaker.plugin.api.run.Scope;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.internal.config.HostAxis;
import com.botmaker.sdk.internal.host.Claim;
import com.botmaker.sdk.internal.host.RunCard;
import com.botmaker.sdk.internal.host.RunHost;
import com.botmaker.sdk.internal.host.RunLine;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelHostTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0};

    @Test
    void aClaimIsTheContractsLockOnTheAxesOfItsNames() {
        assertTrue(Arrays.stream(Claim.Axis.values()).allMatch(axis -> HostAxis.valueOf(axis.name()) != null));
        assertEquals(Lock.alone(Scope.of(HostAxis.PC, "pc").and(HostAxis.WINDOW, "7")),
                ChannelHost.lock(Claim.alone(Claim.Axis.PC, "pc").and(Claim.Axis.WINDOW, "7")));
    }

    @Test
    void aCardIsTheContractsStatusAndDropsWhatItWould() {
        assertEquals(RunStatus.MAX_PICTURE_BYTES, RunCard.MAX_PICTURE_BYTES);
        assertEquals(RunStatus.MAX_FACTS, RunCard.MAX_FACTS);
        assertEquals(RunStatus.MAX_PICTURES, RunCard.MAX_PICTURES);
        RunCard card = RunCard.of("Waiting").progress(2, 5).fact("Screen", "Home").picture(PNG, "the code").waitsOnYou();
        assertEquals(RunStatus.of("Waiting").progress(2, 5).fact("Screen", "Home").picture(PNG, "the code").waitsOnYou(),
                ChannelHost.runStatus(card));
    }

    @Test
    void aLineIsTheContractsLine() {
        RunLine line = new RunLine(Instant.EPOCH, RunLine.Level.WARN, "Vision", "missed", 2, "a.B", "c",
                Optional.of(new Rect(1, 2, 3, 4)), Map.of("screen", "Home"));
        TraceLine told = ChannelHost.traceLine(line);
        assertEquals(TraceLine.Level.WARN, told.level());
        assertEquals(Optional.of(new TraceLine.Region(1, 2, 3, 4)), told.where());
        assertEquals(Map.of("screen", "Home"), told.values());
        assertEquals("a.B", told.writerClass());
    }

    @Test
    void aRunNobodyHostsFindsThePluginsHost() {
        assertInstanceOf(ChannelHost.class, RunHost.found());
    }
}
