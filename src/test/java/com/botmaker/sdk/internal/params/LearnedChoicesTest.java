// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.bot.params.Choice;
import com.botmaker.bot.params.Choices;
import com.botmaker.bot.params.Facts;
import com.botmaker.bot.params.Param;
import com.botmaker.bot.params.ParamsMemory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LearnedChoicesTest {

    @Param
    @Facts
    public static class Seen {
        @Param.Shown(changes = Param.Changes.DURING_RUN)
        public List<String> devices() { return List.of("Pixel 10"); }
    }

    @Param
    public static class Account {
        @Param.Shown(changes = Param.Changes.DURING_RUN)
        public List<String> codeDevices() { return List.of(); }
        @Param.Shown(changes = Param.Changes.DURING_RUN)
        public List<String> other() { return List.of(); }
    }

    @Choices
    public static class Offered {
        public Choice<String> devices() {
            return Choice.from(Seen::devices).ranks(Account::codeDevices);
        }
    }

    @AfterEach
    void forget() {
        ParamsMemory.startOver();
        LearnedChoices.use(List.of());
    }

    @Test
    void addsTheNewRowsAfterTheFactsOwn() throws NoSuchMethodException {
        LearnedChoices.use(List.of(Seen.class, Account.class, Offered.class));
        Method ranked = Account.class.getDeclaredMethod("codeDevices");
        Method fact = Seen.class.getDeclaredMethod("devices");

        assertEquals(fact, LearnedChoices.factFor(ranked).orElseThrow());
        LearnedChoices.learn(ranked, List.of("Galaxy S24", "Pixel 10"));
        assertEquals(List.of("Pixel 10", "Galaxy S24"), ParamsMemory.setValue(fact).orElseThrow());

        LearnedChoices.learn(ranked, List.of("iPad"));
        assertEquals(List.of("Pixel 10", "Galaxy S24", "iPad"), ParamsMemory.setValue(fact).orElseThrow());
    }

    @Test
    void learnsNothingForAParameterNoChoiceRanks() throws NoSuchMethodException {
        LearnedChoices.use(List.of(Seen.class, Account.class, Offered.class));

        LearnedChoices.learn(Account.class.getDeclaredMethod("other"), List.of("Galaxy S24"));
        assertTrue(ParamsMemory.setValue(Seen.class.getDeclaredMethod("devices")).isEmpty());
    }
}
