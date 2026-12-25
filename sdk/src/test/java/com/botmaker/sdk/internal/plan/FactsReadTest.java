// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.params.Param;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.internal.params.fixture.Shapes;
import com.botmaker.sdk.internal.params.fixture.params.bot.Link;
import com.botmaker.sdk.internal.params.fixture.params.bot.Wallet;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The facts a check reads, which a run goes and reads when the check answers unknown. */
class FactsReadTest {

    /** {@code sameAs} reads both its facts, whichever side a screen feeds. */
    @Test
    void sameAsReadsBothFacts() throws ReflectiveOperationException {
        Method gameId = Link.class.getMethod("gameId");
        Method bound = Link.class.getMethod("boundGameId");
        assertEquals(Set.of(bound, gameId), FactsRead.of(Need.when(Link::boundGameId).sameAs(Link::gameId)));
        assertEquals(Set.of(bound), FactsRead.of(Need.when(Link::boundGameId).isUnset()));
    }

    /** A parameter that is no fact, with a part. */
    @Param
    public static class Settings {
        public Login login() {
            return new Login("main");
        }
    }

    /** What {@link Settings} holds. */
    public record Login(String name) {}

    /** A part of a fact is read by reading the fact; a part of what the user set needs no reading. */
    @Test
    void aPartReadsTheFactThatHoldsIt() throws ReflectiveOperationException {
        ParamsMemory.groups(List.of(Wallet.class, Settings.class));
        try {
            Method last = Wallet.class.getMethod("last");
            assertEquals(Set.of(last), FactsRead.of(Need.when(Shapes.Visit::app).isSet()));
            assertEquals(Set.of(last, Wallet.class.getMethod("owner")),
                    FactsRead.of(Need.when(Wallet::owner).sameAs(Shapes.Visit::app)));
            assertEquals(Set.of(), FactsRead.of(Need.when(Login::name).isSet()));
        } finally {
            ParamsMemory.groups(List.of());
        }
    }
}
