// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.plugin.api.source.RunParameter;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.internal.params.ParamCheck;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A check answered over the values the last runs kept: never surer than a run would be. */
class KeptFactsTest {

    private static final Instant NOON = Instant.parse("2026-11-06T12:00:00Z");
    private static final Condition RICH = ScreenTypes.test("Progress::gold", ParamCheck.Test.AT_LEAST, 100);

    private static RunParameter kept(String name, String value, Duration ago) {
        return new RunParameter("Progress", name, "int", value, Optional.of(NOON.minus(ago)));
    }

    /** HOME, reading gold twice: one reading holds 30 minutes, the other the hour a readout holds by itself. */
    private static ScreenGraph map() {
        Readout gold = Readout.text(Area.ofFrame(0, 0, 1, 1)).into(ScreenTypes.fact("Progress::gold"));
        Map<String, Readout> readouts = new LinkedHashMap<>();
        readouts.put("gold", gold);
        readouts.put("purse", gold.staleAfter(Duration.ofMinutes(30)));
        return ScreenGraph.of(Map.of("HOME", new MapScreen(Setup.named("Home").start(), Map.of(), readouts, Map.of(),
                Map.of())));
    }

    @Test
    void aReadingHoldsAsLongAsItsShortestReadout() {
        KeptFacts.Reading fresh = KeptFacts.of(List.of(kept("gold", "1,200", Duration.ofMinutes(30))), map())
                .reading(RICH, NOON);
        assertEquals(Answer.YES, fresh.answer());
        assertFalse(fresh.old());
        assertEquals(Optional.of(NOON.minus(Duration.ofMinutes(30))), fresh.at());

        KeptFacts.Reading old = KeptFacts.of(List.of(kept("gold", "1,200", Duration.ofMinutes(31))), map())
                .reading(RICH, NOON);
        assertEquals(Answer.YES, old.answer(), "what it was");
        assertTrue(old.old(), "a run would not count it");
    }

    @Test
    void aFactNoReadoutFeedsNeverGrowsOld() {
        Condition level = ScreenTypes.test("Progress::level", ParamCheck.Test.IS, 7);
        KeptFacts.Reading read = KeptFacts.of(List.of(kept("level", "7", Duration.ofDays(9))), map())
                .reading(level, NOON);
        assertEquals(Answer.YES, read.answer());
        assertFalse(read.old());
    }

    @Test
    void aFactNoRunReadIsUnknownAndSaysSo() {
        RunParameter first = new RunParameter("Progress", "gold", "int", "500", Optional.empty());
        KeptFacts.Reading read = KeptFacts.of(List.of(first), map()).reading(RICH, NOON);
        assertEquals(Answer.UNKNOWN, read.answer(), "500 is what the bot starts with, not what the game shows");
        assertTrue(read.unread());
        assertEquals(Answer.UNKNOWN, KeptFacts.NONE.answer(RICH));
    }

    @Test
    void theOldestOfTwoFactsTellsTheAge() {
        Condition same = ScreenTypes.sameAsTest("Progress::gameId", "Progress::boundGameId");
        KeptFacts facts = KeptFacts.of(List.of(kept("gameId", "42", Duration.ofMinutes(2)),
                kept("boundGameId", " 42 ", Duration.ofHours(5))), map());
        KeptFacts.Reading read = facts.reading(same, NOON);
        assertEquals(Answer.YES, read.answer());
        assertEquals(Optional.of(NOON.minus(Duration.ofHours(5))), read.at());
        assertEquals(Answer.UNKNOWN, KeptFacts.seen(Map.of("Progress::gameId", "42", "Progress::boundGameId", ""))
                .answer(same), "nothing kept to compare with");
    }

    @Test
    void joinedChecksAnswerAsARunDoes() {
        Condition open = ScreenTypes.test("Progress::open", ParamCheck.Test.IS_TRUE, null);
        KeptFacts facts = KeptFacts.seen(Map.of("Progress::gold", "5"));

        assertEquals(Answer.NO, facts.answer(new Condition.All(List.of(open, RICH))), "one no is enough");
        assertEquals(Answer.UNKNOWN, facts.answer(new Condition.Any(List.of(open, RICH))));
        assertEquals(Answer.UNKNOWN, facts.answer(new Condition.Xor(List.of(open, RICH))));
        assertEquals(Answer.YES, facts.answer(new Condition.Not(RICH)));
        assertEquals(Answer.UNKNOWN, facts.answer(() -> true), "a check of the bot's own is a run's to ask");
        assertEquals(Answer.UNKNOWN, KeptFacts.seen(Map.of("Progress::gold", "lots")).answer(RICH), "no number");
    }
}
