// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.input.Key;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.params.RecordPartTest.Login;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A text field is an input of its own: found as a button is, then typed into. */
class TextFieldTest {

    private static final ImageTemplate SEARCH = new ImageTemplate("images/search.png");

    @Test
    void aTextFieldIsPressedAsTheButtonItsTypingIsKeptOn() {
        TextField field = TextField.of(SEARCH).types(Words.of("Dragons")).clearing().submitting().free();

        assertEquals(Button.of(SEARCH).typing(new Typing(Words.of("Dragons"), true, true)).free(), field.button());
        assertEquals(SEARCH, field.picture());
        assertTrue(field.isClearing());
        assertTrue(field.isSubmitting());
    }

    @Test
    void aSecretFieldNamesItsParameterAndHoldsNoValue() {
        TextField field = TextField.of(SEARCH).typesSecret(Login::password).submitting();

        assertTrue(field.isSecret());
        assertTrue(field.typedParameter() != null);
        assertFalse(field.toString().contains("farm password"), field.toString());
        assertNull(field.types());
    }

    @Test
    void aFieldGivenNoTextIsTypedByItsBody() {
        assertTrue(TextField.of(SEARCH).typed().isTyped());
        assertFalse(TextField.of(SEARCH).types(Words.of("Dragons")).isTyped());
    }

    @Test
    void theChainKeepsTheTypingAndTheTraits() {
        TextField field = TextField.of(SEARCH).clearing().leaving().never("spends gems").occasional().submitting();

        assertTrue(field.isLeaving());
        assertEquals("spends gems", field.never());
        assertTrue(field.isOccasional());
        assertTrue(field.isClearing());
        assertTrue(field.isSubmitting());
    }

    @Test
    void inputKindsIncludeTextField() {
        assertTrue(Arrays.asList(Input.class.getPermittedSubclasses()).contains(TextField.class));
    }

    @Test
    void aWalkFindsTheButtonOfAFieldAndOfNothingElse() {
        Button button = Button.of(SEARCH);

        assertEquals(TextField.of(SEARCH).button(), Input.buttonOf(TextField.of(SEARCH)));
        assertSame(button, Input.buttonOf(button));
        assertNull(Input.buttonOf(Hotkey.of(Key.Q)));
        assertNull(Input.buttonOf(null));
    }
}
