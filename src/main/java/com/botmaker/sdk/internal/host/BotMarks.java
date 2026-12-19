// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.host;

import com.botmaker.sdk.api.bot.BotSettings;

import java.util.List;

/**
 * What a bot's marked values say, read off its values classes and the parameter groups beside them by the plugin,
 * which owns the marks (plan {@code 2026-12-19-sdk-split.md}, phase 3): the library names no mark, it reads these.
 * Each value is as the bot's method returned it, null when no method is marked so; the library checks its type.
 *
 * @param capture       where the bot reads its game
 * @param place         the place a run plays at
 * @param launchTargets the launchers the bot supports
 * @param launchTarget  the launcher the user picked
 * @param vm            the game VM the bot runs in
 * @param gameZone      the time zone the game's day turns in
 * @param plan          the plan the run plays
 * @param setupPlan     the plan that sets the game up
 * @param guardWords    the words a guard watches for while exploring
 * @param groups        the bot's parameter groups, each made once
 * @param settings      the settings the bot's marked values make, {@link BotSettings#DEFAULTS} for those it marks none of
 */
public record BotMarks(Object capture, Object place, Object launchTargets, Object launchTarget, Object vm,
                       Object gameZone, Object plan, Object setupPlan, Object guardWords, List<Object> groups,
                       BotSettings settings) {

    /** What a bot with no marked value says, and what a run nobody hosts reads. */
    public static final BotMarks NONE = new BotMarks(null, null, null, null, null, null, null, null, null, List.of(),
            BotSettings.DEFAULTS);

    public BotMarks {
        groups = groups == null ? List.of() : List.copyOf(groups);
        settings = settings == null ? BotSettings.DEFAULTS : settings;
    }
}
