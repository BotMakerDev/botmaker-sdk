// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.bot.chains.Call;
import com.botmaker.bot.chains.Chains;
import com.botmaker.sdk.api.bot.BotSettings;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The host reads a settings value as {@code BotSettings.defaults()} and the links the woven build recorded on it, and
 * writes it back from those calls (2026-12-12): replayed, they give the same value, with every setting changed or none.
 */
class SettingsTypesTest {

    @SuppressWarnings("deprecation")
    private static final BotSettings TUNED = BotSettings.defaults().foundDelay(750).notFoundDelay(125)
            .centredClicks().confidence(0.62).compareMargin(0.11).maxRounds(7).patience(1200).frozenAfter(90_000).where(BotSettings.Where.MY_DESKTOP).takesOver()
            .displayBackend(BotSettings.DisplayBackend.XEPHYR).inputBackend(BotSettings.InputBackend.UINPUT)
            .stuckAfter(Duration.ofMinutes(15)).restartCap(3).restartsWithin(Duration.ofHours(1))
            .debugOff();

    @Test
    void everySettingRoundTrips() {
        assertEquals(TUNED, roundTrip(TUNED));
        BotSettings tighter = BotSettings.defaults().confidence(0.9);
        assertEquals(tighter, roundTrip(tighter));
    }

    @Test
    void everySettingIsALinkAfterTheDefaults() {
        assertEquals(0, SettingsTypes.SETTINGS.factory().getParameterCount());
        assertEquals(List.of(), SettingsTypes.SETTINGS.componentTypes(), "links are recorded, never declared");
        assertEquals(BotSettings.DEFAULTS, SettingsTypes.SETTINGS.build(List.of()), "no part: the defaults");
        assertNull(SettingsTypes.SETTINGS.build(List.of(1, 2)), "not this call");
        List<String> names = Chains.of(TUNED).orElseThrow().stream()
                .map(call -> call instanceof Call.Invoked invoked ? invoked.method().getName() : "?").toList();
        assertEquals("defaults", names.getFirst());
        assertTrue(names.containsAll(List.of("centredClicks", "takesOver", "debugOff")), names::toString);
    }

    private static BotSettings roundTrip(BotSettings value) {
        return (BotSettings) Chains.replay(Chains.of(value).orElseThrow()).orElseThrow();
    }
}
