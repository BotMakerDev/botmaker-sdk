// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.bot.calls.CallResult;
import com.botmaker.bot.calls.CalledBot;
import com.botmaker.bot.calls.Calls;
import com.botmaker.bot.calls.Ending;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link Bot#call} and {@link Bot#called}, the palette's blocks over bot-api's calls. */
class BotCallsTest {

    /** Answers a call by the called bot's name: {@code Done}, {@code Stopped}, else failed saying "no account". */
    @BeforeAll
    static void serve() {
        try {
            Calls.serve(bot -> switch (bot.artifactId()) {
                case "Done" -> new CallResult.Done();
                case "Stopped" -> new CallResult.Stopped();
                default -> new CallResult.Failed("no account");
            });
        } catch (IllegalStateException alreadyServed) {
            // One service a JVM: another class of this fork served it first, the same way.
        }
    }

    @Test
    void aCallThatIsDoneGoesOn() {
        Bot.call(CalledBot.from("g:Done"));
        assertTrue(Bot.called(CalledBot.from("g:Done")));
    }

    @Test
    void aCallThatFailedFailsThisRunSayingWhichBotAndWhy() {
        Ending.Failed failed = assertThrows(Ending.Failed.class, () -> Bot.call(CalledBot.from("g:SignOut")));
        assertEquals("SignOut failed: no account", failed.why());
        assertFalse(Bot.called(CalledBot.from("g:SignOut")), "the test form goes on, answering false");
    }

    @Test
    void aCallThatWasStoppedStopsThisRunWithoutAFailure() {
        RuntimeException stopped = assertThrows(RuntimeException.class, () -> Bot.call(CalledBot.from("g:Stopped")));
        assertFalse(stopped instanceof Ending.Failed, stopped.toString());
        assertThrows(RuntimeException.class, () -> Bot.called(CalledBot.from("g:Stopped")),
                "a stop is not a no: the test form stops too");
    }
}
