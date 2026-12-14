// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.java.grammar.ValueGrammar;
import com.botmaker.plugin.basics.values.BasicsTypes;
import com.botmaker.sdk.api.bot.BotSettings;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The host reads a settings value as {@code BotSettings.defaults()} and the links the bot wrote on it, by running
 * them; a plugin edits it as that expression, and a tuned value a run made is refused, never written as the defaults
 * (plan {@code 2026-12-13-plugin-expressions.md} phase 9).
 */
class SettingsTypesTest {

    private static final String BOT = "com.botmaker.sdk.api.bot.";

    /** The settings and plugin-basics' {@code Duration}, as a host's grammar has both: a link it cannot read leaves the chain unread. */
    private static final ValueGrammar GRAMMAR = ValueGrammar.of(List.of(BasicsTypes.DURATION), List.of(
            SettingsTypes.SETTINGS, BasicsTypes.DURATION_SECONDS, BasicsTypes.DURATION_MINUTES,
            BasicsTypes.DURATION_HOURS));

    @Test
    void theLinksTheBotWroteRead() {
        BotSettings tuned = BotSettings.defaults().foundDelay(750).centredClicks().confidence(0.62)
                .where(BotSettings.Where.MY_DESKTOP).stuckAfter(Duration.ofMinutes(15)).debugOff();
        String java = BOT + "BotSettings.defaults().foundDelay(750).centredClicks().confidence(0.62).where(" + BOT
                + "BotSettings.Where.MY_DESKTOP).stuckAfter(java.time.Duration.ofMinutes(15)).debugOff()";
        assertEquals(tuned, GRAMMAR.valueOf(BotSettings.class, java)
                .orElseThrow(() -> new AssertionError("read nothing of " + java)));
    }

    @Test
    void everySettingIsALinkAfterTheDefaults() {
        assertEquals(0, SettingsTypes.SETTINGS.factory().getParameterCount());
        assertEquals(List.of(), SettingsTypes.SETTINGS.componentTypes(), "links are the bot's, never declared");
        assertEquals(BotSettings.DEFAULTS, SettingsTypes.SETTINGS.build(List.of()), "no part: the defaults");
        assertNull(SettingsTypes.SETTINGS.build(List.of(1, 2)), "not this call");
    }

    @Test
    void aTunedValueARunMadeIsRefused() {
        BotSettings tighter = BotSettings.defaults().confidence(0.9);
        assertEquals(Optional.empty(), GRAMMAR.spell(BotSettings.class, tighter));
        assertTrue(GRAMMAR.unwritable(tighter).orElseThrow().startsWith("BotSettings's declared factory"));
        assertTrue(GRAMMAR.spell(BotSettings.class, BotSettings.defaults()).isPresent(), "the defaults are written");
    }
}
