// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Params;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.internal.params.fixture.Screens;
import com.botmaker.sdk.internal.params.fixture.params.bot.Hero;
import com.botmaker.sdk.internal.params.fixture.params.bot.Link;
import com.botmaker.sdk.internal.params.fixture.params.bot.Veteran;
import com.botmaker.sdk.internal.params.fixture.params.bot.Progress;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** {@link Need} answers in three, over a bot's parameters and its facts. */
class NeedTest {

    private final AtomicLong now = new AtomicLong(1_000_000L);

    @BeforeEach
    void aBotWithItsGroups() {
        ParamsMemory.startOver();
        ParamsMemory.clock(now::get);
        ScreenMaps.use(ScreenGraph.ofScreens(Map.of("HOME", new Screens.Home())));
        RunFacts.use(List.of(Hero.class, Veteran.class), (constant, fields) -> Optional.empty());
    }

    @AfterEach
    void noMapLeft() {
        RunFacts.use(List.of(), (constant, fields) -> Optional.empty());
        ScreenMaps.use(null);
        ParamsMemory.startOver();
    }

    @Test
    void numbersCompareThreeValued() {
        Params.set(Progress::level, 5);

        assertEquals(Answer.YES, Need.atLeast(Progress::level, 5).answer());
        assertEquals(Answer.NO, Need.atLeast(Progress::level, 6).answer());
        assertEquals(Answer.YES, Need.atMost(Progress::level, 5).answer());
        assertEquals(Answer.NO, Need.atMost(Progress::level, 4).answer());
        assertEquals(Answer.YES, Need.above(Progress::level, 4).answer());
        assertEquals(Answer.NO, Need.above(Progress::level, 5).answer());
        assertEquals(Answer.YES, Need.below(Progress::level, 6).answer());
        assertEquals(Answer.NO, Need.below(Progress::level, 5).answer());
    }

    @Test
    void booleansAndAnyValue() {
        Params.set(Progress::open, true);
        Params.set(Progress::rank, Progress.Rank.HIGH);

        assertEquals(Answer.YES, Need.is(Progress::open).answer());
        assertEquals(Answer.NO, Need.not(Progress::open).answer());
        assertEquals(Answer.YES, Need.equalTo(Progress::rank, Progress.Rank.HIGH).answer());
        assertEquals(Answer.NO, Need.equalTo(Progress::rank, Progress.Rank.LOW).answer());
    }

    @Test
    void unknownFactIsUnknown() {
        for (Condition need : List.of(Need.atLeast(Hero::level, 1), Need.atMost(Hero::level, 1),
                Need.above(Hero::level, 1), Need.below(Hero::level, 1), Need.equalTo(Hero::level, 1),
                Need.is(Hero::badge), Need.not(Hero::badge))) {
            assertEquals(Answer.UNKNOWN, need.answer(), "a fact never read");
        }
    }

    @Test
    void aStaleFactIsUnknownAgain() {
        Params.set(Hero::level, 12);
        assertEquals(Answer.YES, Need.above(Hero::level, 1).answer());

        now.addAndGet(61 * 60_000L);

        assertEquals(Answer.UNKNOWN, Need.above(Hero::level, 1).answer(), "past the hour its readout holds");
        assertEquals(Answer.UNKNOWN, Need.atLeast(Hero::level, 1).answer());
    }

    @Test
    void refusesWhatCouldNeverAnswer() {
        assertThrows(IllegalArgumentException.class, () -> Need.atLeast(p -> 5, 1), "a lambda");
        assertThrows(IllegalArgumentException.class, () -> Need.atLeast(String::length, 1), "no @Param class");
        assertThrows(NullPointerException.class, () -> Need.atLeast(Progress::level, null));
        assertThrows(NullPointerException.class, () -> Need.equalTo(Progress::rank, null));
        assertThrows(NullPointerException.class, () -> Need.when(Link::gameId).sameAs(null));
    }

    @Test
    void aFactNothingKeptIsUnset() {
        Condition unset = Need.when(Link::boundGameId).isUnset();
        assertEquals(Answer.YES, unset.answer(), "never kept: unset, not unknown");

        Params.set(Link::boundGameId, "  ");
        assertEquals(Answer.YES, unset.answer(), "a blank value is none yet");

        Params.set(Link::boundGameId, "ID: 8md6fubf");
        assertEquals(Answer.NO, unset.answer());
        assertEquals(Answer.YES, Need.when(Link::boundGameId).isSet().answer(), "the opposite of isSet");
    }

    @Test
    void twoFactsCompareAsStrippedText() {
        Condition same = Need.when(Link::gameId).sameAs(Link::boundGameId);
        assertEquals(Answer.UNKNOWN, same.answer(), "neither known");

        Params.set(Link::gameId, "ID: 8md6fubf");
        assertEquals(Answer.UNKNOWN, same.answer(), "the other unknown");

        Params.set(Link::boundGameId, "   ");
        assertEquals(Answer.UNKNOWN, same.answer(), "a blank one is no value yet");

        Params.set(Link::boundGameId, " ID: 8md6fubf\n");
        assertEquals(Answer.YES, same.answer(), "equal once stripped");

        Params.set(Link::gameId, "ID: w05kl5ge");
        assertEquals(Answer.NO, same.answer(), "another game account");
    }
}
