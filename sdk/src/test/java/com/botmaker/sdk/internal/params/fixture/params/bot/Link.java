// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params.fixture.params.bot;

import com.botmaker.bot.params.Facts;
import com.botmaker.bot.params.Param;

/** A game account's link: the ID read now and the one kept when the link held, for {@code NeedTest} and the plan run. */
@Param
@Facts
public class Link {

    /** The game ID the game shows now; no readout feeds it here, a test sets it. */
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public String gameId() { return ""; }

    /** The game ID kept the first time the link held; no readout feeds it. */
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public String boundGameId() { return ""; }
}
