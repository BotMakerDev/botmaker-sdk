// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.window;

import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.PcSettings.WindowScale;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReferenceDevicesModelTest {

    private static final ReferenceDevice EXACT = ReferenceDevices.ANDROID_34_V1.recipe();
    private static final ReferenceDevice FAST = EXACT.drawnBy(Gpu.HOST);

    private static ReferenceDevicesModel.Card card(ReferenceDevice recipe, boolean built, List<String> games,
                                                   int running, List<String> drift) {
        return new ReferenceDevicesModel.Card(ReferenceDevices.ANDROID_34_V1, recipe, built, games, running, drift,
                false, List.of());
    }

    @Test
    void gameLayerReadsAsPackageAndVersion() {
        assertEquals("com.example.game (42)", ReferenceDevicesModel.game("game-com.example.game-42"));
        assertEquals("2 game layers: a (1), b (7)",
                card(EXACT, true, List.of("game-a-1", "game-b-7"), 0, List.of()).layers());
    }

    /** Memory or cores rebuild each built device with its layers; scale and sound rebuild nothing. */
    @Test
    void memoryChangeRebuildsOnlyBuiltDevices() {
        List<ReferenceDevicesModel.Card> cards = List.of(card(EXACT, true, List.of("game-a-1", "game-b-7"), 0,
                List.of()), card(FAST, false, List.of(), 0, List.of()));
        PcSettings was = new PcSettings(4096, 4, WindowScale.P75, false);

        assertEquals(List.of("android-34 v1 and its 2 game layers"),
                ReferenceDevicesModel.rebuilds(cards, was, new PcSettings(8192, 4, WindowScale.P75, false)));
        assertEquals(List.of(), ReferenceDevicesModel.rebuilds(cards, was,
                new PcSettings(4096, 4, WindowScale.P100, true)));
        // 0 is the recipe's own 4096 MB and 4 cores: no change
        assertEquals(List.of(), ReferenceDevicesModel.rebuilds(cards, was, PcSettings.defaults()));
    }

    @Test
    void owedRebuildSaysWhetherItWaits() {
        List<String> drift = List.of("memory is 4096 MB, this PC's setting 8192 MB");
        assertEquals(Optional.empty(), card(EXACT, true, List.of(), 0, List.of()).waiting());
        assertTrue(card(EXACT, true, List.of(), 2, drift).waiting().orElseThrow().startsWith("A rebuild waits"));
        assertTrue(card(EXACT, true, List.of(), 0, drift).waiting().orElseThrow().startsWith("Rebuilds at its next"));
    }
}
