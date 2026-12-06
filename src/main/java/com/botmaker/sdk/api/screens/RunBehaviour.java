// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.signin.Refusal;

import java.time.Duration;

/**
 * What a run does on a {@link Setup}'s screen, as opposed to what it taught.
 *
 * @param loads       how long the screen after it may take to show; null for {@link Setup#LOADS}
 * @param takes       how long it takes to show once its way in is done; null while not measured
 * @param needsYou    where the user acts on a screen only they answer; null for a screen the bot answers itself
 * @param says        the sentence shown while a run waits here; null for BotMaker's own
 * @param shows       the element a {@code needsYou} screen shows its user; null for none
 * @param resends     what a {@code needsYou} wait presses when no answer comes; null for nothing
 * @param refuses     why reaching it ends the run short of its goal; null for none
 * @param rests       how long a run that {@code refuses} here rests its identity, so no run is dealt it; null for none
 * @param updatesGame whether it is the game's own forced-update screen: reaching it ends the run, and BotMaker
 *                    updates the game when the bot follows its latest version
 */
public record RunBehaviour(Duration loads, Duration takes, NeedsYou needsYou, String says, Element shows,
                           Resend resends, Refusal refuses, Duration rests, boolean updatesGame) {

    /** Nothing special: the run answers the screen itself. */
    public static final RunBehaviour NONE = new RunBehaviour(null, null, null, null, null, null, null, null, false);

    public RunBehaviour {
        says = says == null || says.isBlank() ? null : says.strip();
        rests = rests == null || rests.isNegative() || rests.isZero() ? null : rests;
    }

    /** This behaviour, giving the screen after it {@code loads}. */
    public RunBehaviour loads(Duration loads) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, updatesGame);
    }

    /** This behaviour, the screen showing within {@code takes}. */
    public RunBehaviour takes(Duration takes) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, updatesGame);
    }

    /** This behaviour, waiting on the user {@code where}. */
    public RunBehaviour needsYou(NeedsYou needsYou) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, updatesGame);
    }

    /** This behaviour, saying {@code says} while it waits. */
    public RunBehaviour says(String says) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, updatesGame);
    }

    /** This behaviour, showing {@code shows} to the user. */
    public RunBehaviour shows(Element shows) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, updatesGame);
    }

    /** This behaviour, its wait pressing {@code resends} when no answer comes; null for nothing. */
    public RunBehaviour resends(Resend resends) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, updatesGame);
    }

    /** This behaviour, ending the run for {@code refuses}. */
    public RunBehaviour refuses(Refusal refuses) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, updatesGame);
    }

    /** This behaviour, resting the run's identity for {@code rests} when it ends the run; null for none. */
    public RunBehaviour rests(Duration rests) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, updatesGame);
    }

    /** This behaviour, the game's forced-update screen. */
    public RunBehaviour forcesUpdate() {
        return new RunBehaviour(loads, takes, needsYou, says, shows, resends, refuses, rests, true);
    }
}
