// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.plan;

import com.botmaker.bot.params.Params;

import java.util.Objects;

/**
 * What a goal keeps the first time it holds (2026-12-09): {@code from}'s value written into {@code into}, a fact no
 * readout feeds, so it is kept across runs and never stale.
 *
 * <pre>{@code
 * public static final Goal GOOGLE_LINKED = Goal.of(Need.equalTo(Progress::googleBound, "Account Bound"))
 *         .keeps(Keep.into(Progress::boundGameId, Progress::gameId));
 * }</pre>
 *
 * <p>Written once: while {@code into} has a value that is not blank, nothing is written again, whatever {@code from}
 * reads later. One value rather than a link of two, since a link takes one.
 *
 * @param into the fact kept, a {@code @Facts} method no readout feeds
 * @param from the fact whose value is kept
 */
public record Keep(Params.Of<?, ?> into, Params.Of<?, ?> from) {

    public Keep {
        Objects.requireNonNull(into, "into");
        Objects.requireNonNull(from, "from");
    }

    /** {@code from}'s value kept into {@code into}, both of one type. */
    public static <G, H, T> Keep into(Params.Of<G, T> into, Params.Of<H, T> from) {
        return new Keep(into, from);
    }
}
