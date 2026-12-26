// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.launch;

import com.botmaker.sdk.internal.config.InstalledGame;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Which game a run launches when an earlier run of the same process launched another. */
class TargetTest {

    private String was;

    @BeforeEach
    void keep() {
        was = System.getProperty(InstalledGame.LAUNCH_TARGET);
    }

    @AfterEach
    void putBack() {
        if (was == null) System.clearProperty(InstalledGame.LAUNCH_TARGET);
        else System.setProperty(InstalledGame.LAUNCH_TARGET, was);
        InstalledGame.install();
    }

    @Test
    void aRunLaunchesItsOwnGameNotTheOneBefore() {
        System.setProperty(InstalledGame.LAUNCH_TARGET, "steam:440");
        InstalledGame.install();
        assertEquals("steam:440", Target.current().launchSpec().spec());

        System.setProperty(InstalledGame.LAUNCH_TARGET, "steam:570");
        InstalledGame.install();
        assertEquals("steam:570", Target.current().launchSpec().spec());

        System.clearProperty(InstalledGame.LAUNCH_TARGET);
        InstalledGame.install();
        assertNull(Target.current());
    }
}
