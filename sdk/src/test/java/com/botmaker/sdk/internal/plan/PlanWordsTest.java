// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.internal.bot.BotConstants;
import com.botmaker.sdk.internal.plan.Round.Block;
import com.botmaker.sdk.internal.plan.Round.Why;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What the planner found, said the same in a run's report and in the Goals tab. */
class PlanWordsTest {

    /** 23:30 in Paris. */
    private static final Instant NOW = Instant.parse("2026-11-06T22:30:00Z");
    private static final PlanWords WORDS = new PlanWords(BotConstants::goalName,
            Clock.fixed(NOW, ZoneId.of("Europe/Paris")));

    @Test
    void eachReasonIsAPlainPhrase() {
        Goal gold = BotConstants.goal("GOLD");
        assertEquals("ready", WORDS.why(new Why.Ready()));
        assertEquals("after GOLD (1 action)", WORDS.why(new Why.Needs(gold, 1)));
        assertEquals("after GOLD (2 actions)", WORDS.why(new Why.Needs(gold, 2)));
        assertEquals("blocked: done for good", WORDS.why(new Why.Blocked(Block.DONE_FOR_GOOD)));
        assertEquals("blocked: done before accounts were told apart",
                WORDS.why(new Why.Blocked(Block.DONE_BEFORE_ACCOUNTS)));
        assertEquals("needs GOLD, which needs it", WORDS.why(new Why.Loop(gold)));
    }

    @Test
    void aTimeHasItsDayOnlyWhenThatIsNotToday() {
        assertEquals("waits until 23:50", WORDS.why(new Why.Waiting(Instant.parse("2026-11-06T22:50:00Z"))));
        assertEquals("waits until 2026-11-07 00:10",
                WORDS.why(new Why.Waiting(Instant.parse("2026-11-06T23:10:00Z"))), "past midnight in the bot's zone");
    }
}
