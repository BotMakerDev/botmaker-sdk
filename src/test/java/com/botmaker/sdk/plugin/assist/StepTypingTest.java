// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.plugin.assist.ActTools.Typing;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A try_input step says what a field types this once, the tool reading no parameter of the bot (2026-11-28, the user's
 * call): a text, or a secret by its name.
 */
class StepTypingTest {

    private static final Button LOGIN = TextField.of(new ImageTemplate("images/email.png"))
            .typesParameter(Account::login).submitting().button();
    private static final Button PASSWORD = TextField.of(new ImageTemplate("images/password.png"))
            .typesSecret(Account::password).submitting().button();
    private static final Button PLAIN = Button.of(new ImageTemplate("images/next.png"));

    @Test
    void aStepNamingNeitherTypesNothing() {
        assertNull(Typing.of(null, " "));
        assertEquals(new Typing("a@b.c", null), Typing.of("a@b.c", null));
        assertEquals(new Typing(null, "google:a@b.c"), Typing.of("", " google:a@b.c "));
    }

    @Test
    void textGoesIntoAPlainFieldAndASecretIntoASecretOne() {
        assertEquals(Optional.empty(), ActTools.typingRefusal(Typing.of("a@b.c", null), LOGIN));
        assertEquals(Optional.empty(), ActTools.typingRefusal(Typing.of(null, "google:a@b.c"), PASSWORD));
        assertEquals(Optional.empty(), ActTools.typingRefusal(null, PLAIN), "a plain button is only pressed");
    }

    @Test
    void aMismatchOrAParameterFieldGivenNeitherIsRefused() {
        assertTrue(ActTools.typingRefusal(Typing.of("hunter2", null), PASSWORD).orElseThrow().contains("never its text"));
        assertTrue(ActTools.typingRefusal(Typing.of(null, "google:a@b.c"), LOGIN).orElseThrow()
                .contains("no secret field"));
        assertTrue(ActTools.typingRefusal(null, LOGIN).orElseThrow().contains("give types"));
        assertTrue(ActTools.typingRefusal(Typing.of("a@b.c", null), null).orElseThrow().contains("no input"));
    }
}
