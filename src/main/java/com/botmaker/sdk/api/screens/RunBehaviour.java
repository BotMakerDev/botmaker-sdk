// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.signin.Refusal;

import java.time.Duration;

/**
 * What a run does on a {@link Setup}'s screen, as opposed to what it taught.
 *
 * @param loads    how long the screen after it may take to show; null for {@link Setup#LOADS}
 * @param takes    how long it takes to show once its way in is done; null while not measured
 * @param needsYou where the user acts on a screen only they answer; null for a screen the bot answers itself
 * @param says     the sentence shown while a run waits here; null for BotMaker's own
 * @param shows    the element a {@code needsYou} screen shows its user; null for none
 * @param refuses  why reaching it ends the run short of its goal; null for none
 */
public record RunBehaviour(Duration loads, Duration takes, NeedsYou needsYou, String says, Element shows,
                           Refusal refuses) {

    /** Nothing special: the run answers the screen itself. */
    public static final RunBehaviour NONE = new RunBehaviour(null, null, null, null, null, null);

    public RunBehaviour {
        says = says == null || says.isBlank() ? null : says.strip();
    }

    /** This behaviour, giving the screen after it {@code loads}. */
    public RunBehaviour loads(Duration loads) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, refuses);
    }

    /** This behaviour, the screen showing within {@code takes}. */
    public RunBehaviour takes(Duration takes) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, refuses);
    }

    /** This behaviour, waiting on the user {@code where}. */
    public RunBehaviour needsYou(NeedsYou needsYou) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, refuses);
    }

    /** This behaviour, saying {@code says} while it waits. */
    public RunBehaviour says(String says) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, refuses);
    }

    /** This behaviour, showing {@code shows} to the user. */
    public RunBehaviour shows(Element shows) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, refuses);
    }

    /** This behaviour, ending the run for {@code refuses}. */
    public RunBehaviour refuses(Refusal refuses) {
        return new RunBehaviour(loads, takes, needsYou, says, shows, refuses);
    }
}
