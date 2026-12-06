// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.bot.calls.Ending;
import com.botmaker.plugin.api.palette.Hidden;
import com.botmaker.plugin.api.run.RunArguments;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.internal.plan.DoneRecords;
import com.botmaker.sdk.internal.screens.RunReach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.ScreenWalk;
import com.botmaker.sdk.internal.screens.WalkArgs;
import com.botmaker.sdk.internal.screens.WalkWords;
import com.botmaker.sdk.internal.trace.Say;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Studio's <em>Walk to screen</em> run (spec {@code 2026-12-06-tool-walks-and-rests-design.md}, the walk entry): walks
 * the game to one screen of the map as a run of the bot walks, with the run's dealt values, its secret door and its
 * trace, so a way through a field typing a parameter is typed as the bot types it. The assistant's
 * {@code go_to_screen} hands it a walk its own process cannot type. Its last line says where it arrived or why not,
 * after {@link WalkWords#ENDED}.
 */
public final class WalkToScreen {

    private WalkToScreen() {}

    /**
     * The run's main: {@code args} are the binary names of the bot's value holders, as Studio hands a declared run; the
     * screen is its {@link WalkArgs}. An arg that does not load is said, and nothing is walked.
     */
    @Hidden("Studio's Walk to screen run")
    public static void main(String[] args) {
        WalkArgs walk;
        try {
            walk = RunArguments.read(WalkArgs.class);
        } catch (IllegalArgumentException e) {
            Say.info(WalkWords.ENDED + WalkWords.NOT_THERE + ": its arguments do not read: " + e.getMessage());
            return;
        }
        List<Class<?>> holders = new ArrayList<>();
        for (String name : args) {
            try {
                holders.add(Class.forName(name, false, Thread.currentThread().getContextClassLoader()));
            } catch (ClassNotFoundException | LinkageError e) {
                Debug.error("Walk to screen cannot load the bot's " + name + ": " + e);
                Say.info(WalkWords.ENDED + WalkWords.NOT_THERE + ": the bot's " + name + " does not load.");
                return;
            }
        }
        Bot.trial(() -> walk(walk.screen()), holders.toArray(Class<?>[]::new));
    }

    /** Brings the game up as a run's cold start does (nothing when it runs), then walks to {@code screen}. */
    private static void walk(String screen) {
        ScreenGraph map = ScreenMaps.installed();
        Optional<String> target = map.named(screen);
        if (target.isEmpty()) {
            Say.info(WalkWords.ENDED + WalkWords.NOT_THERE + ": no screen " + screen + " in the bot's screen map.");
            return;
        }
        Bot.launchConfiguredTarget(Bot.StartMode.COLD);
        ScreenWalk.Result walked;
        try {
            walked = new ScreenWalk(map, new RunReach(), ScreenWalk.STEP_MS, ScreenMaps::seen)
                    .uncovering().doing(DoneRecords.run()).go(target.get(), ScreenMaps.lastSeen());
        } catch (Ending.Failed ended) {
            // A secret typed twice ends the run: the walk's words say why, then the run ends as it would.
            Say.info(WalkWords.ENDED + WalkWords.NOT_THERE + ": " + ended.getMessage());
            throw ended;
        }
        Say.info(WalkWords.ENDED + WalkWords.said(map, walked));
    }
}
