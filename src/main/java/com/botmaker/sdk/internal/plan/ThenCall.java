// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.calls.Call;
import com.botmaker.bot.calls.CallResult;
import com.botmaker.sdk.api.bot.Bot;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.trace.Say;

import java.util.Optional;

/**
 * The call a pressed {@link Do} makes ({@link Do#then}), run where its press went as the map says: by the plan run, by
 * a walk doing it on sight, and by {@code Navigate.press}. Each keeps the press as one that did not work when the call
 * did not end done.
 */
public final class ThenCall {

    private ThenCall() {}

    /**
     * Runs {@code action}'s call and waits for its end: empty when it has none or the called bot did it, else why not
     * ({@code "GoogleChooseAccount failed: no account"}), said in the run's log. A call that was stopped stops this
     * run ({@link Bot#stop()}).
     */
    public static Optional<String> failed(Do action) {
        Call call = action.then();
        if (call == null) return Optional.empty();
        // A called bot is lent this run's claims, its account among them: a setup walk is dealt none.
        SetupRun.refuseAccount();
        Say.info("Calling " + call.bot().artifactId() + ".");
        CallResult result = call.run();
        // The game stood still or moved while another bot had it: neither is this run's input left unanswered.
        Watchdog.reset();
        if (result instanceof CallResult.Done) return Optional.empty();
        // A stop, this run's or the called one's user's, stops this run too: nothing more is pressed, no failure kept.
        if (result instanceof CallResult.Stopped) Bot.stop();
        String why = call.bot().artifactId() + " " + result.words();
        Say.warn(why);
        return Optional.of(why);
    }
}
