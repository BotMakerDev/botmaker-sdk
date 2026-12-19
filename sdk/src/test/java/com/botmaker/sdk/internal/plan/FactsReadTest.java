// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.internal.params.fixture.params.bot.Link;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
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
}
