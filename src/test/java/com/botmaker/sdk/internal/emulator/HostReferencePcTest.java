// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.PcSettings.WindowScale;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HostReferencePcTest {

    @Test
    void keepsTheSettingsWhole() {
        PcSettings settings = new PcSettings(8192, 6, WindowScale.P100, true, 2);

        assertEquals(settings, HostReferencePc.of(settings).settings());
        assertEquals(2, HostReferencePc.of(settings).copies());
        assertEquals(PcSettings.defaults(), HostReferencePc.none().settings());
    }

    /** A scale a newer BotMaker wrote reads as the default; a negative count as the recipe's own. */
    @Test
    void readsWhatItDoesNotKnowAsTheDefault() {
        PcSettings read = new HostReferencePc(-5, 3, "33", false, 0).settings();

        assertEquals(WindowScale.P75, read.scale());
        assertEquals(1, read.copies());
        assertEquals(1, new HostReferencePc(2048, 0, "75", false).copies());
        assertEquals(0, read.ramMb());
        assertEquals(3, read.cores());
    }
}
