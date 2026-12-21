// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.mapcheck;

import com.botmaker.plugin.api.assist.Describe;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.internal.screens.MapWalk;

import java.time.Duration;
import java.util.Locale;

/**
 * What <em>Explore map</em> takes when the assistant or the shell starts it (web discovery plan, phase 4): how long
 * the walk goes. It walks the map it has, so its screens are the map's: no count of them to give.
 *
 * @param minutes the walk's time at most; {@link MapWalk.Budgets#DEFAULT}'s without it
 * @param tryOn   the reference version to walk the map on in place of the bot's ("Try on v2", spec
 *                {@code 2026-12-06-reference-versions-design.md}); the bot's own without it
 */
public record MapCheckBudget(
        @Describe(value = "minutes the walk goes at most; 30 when not given", optional = true) Integer minutes,
        @Describe(value = "reference device version to walk the map on instead of the bot's, such as android_34_v1,"
                + " to see which screens no longer match on it; the bot's own when not given; never none or unknown",
                optional = true) ReferenceVersion tryOn) {

    public MapCheckBudget {
        if (minutes != null && minutes < 1) throw new IllegalArgumentException("minutes is 1 or more");
        if (tryOn == ReferenceVersion.NONE || tryOn == ReferenceVersion.UNKNOWN) {
            throw new IllegalArgumentException("tryOn names a reference device version, such as android_34_v1, not "
                    + tryOn.name().toLowerCase(Locale.ROOT));
        }
    }

    /** A walk of {@code minutes} on the bot's own reference. */
    public MapCheckBudget(Integer minutes) {
        this(minutes, null);
    }

    /** {@link MapWalk.Budgets#DEFAULT} with this walk's time. */
    public MapWalk.Budgets budgets() {
        MapWalk.Budgets budgets = MapWalk.Budgets.DEFAULT;
        return minutes == null ? budgets
                : new MapWalk.Budgets(budgets.edge(), Duration.ofMinutes(minutes), budgets.restarts());
    }
}
