// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.bot.calls.Ending;
import com.botmaker.bot.params.Param;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.Typed;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.params.RecordPartTest.Login;
import com.botmaker.sdk.internal.params.RecordPartTest.SignInParams;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A field typing a parameter: a value typed by the run as text, a secret only ever handed to the door by name. */
class ParamTypingTest {

    private static final Rect FIELD = new Rect(10, 10, 40, 10);

    /** A game noting every press and every string typed into it. */
    private static final class Field implements Reach {
        final List<String> done = new ArrayList<>();

        @Override
        public Optional<BufferedImage> look() {
            return Optional.empty();
        }

        @Override
        public Optional<Rect> find(ImageTemplate picture, BufferedImage shown) {
            return Optional.empty();
        }

        @Override
        public void drag(Point from, Point to, Duration time) {
            done.add("drag");
        }

        @Override
        public void press(Point at, Gesture gesture, Duration hold) {
            done.add("press");
        }

        @Override
        public void keys(Combo combo) {
            done.add("keys " + combo);
        }

        @Override
        public void toldPressed(Point at) {
            done.add("told " + at.x() + "," + at.y());
        }

        @Override
        public void type(String text, boolean clears, boolean submits) {
            done.add("type " + text + (submits ? " ⏎" : ""));
        }

        @Override
        public void scroll(Point at, int notches) {
            done.add("scroll");
        }

        @Override
        public long nowMs() {
            return 0;
        }

        @Override
        public void pause(long ms) {
        }
    }

    private final Field game = new Field();
    private final List<String> doorAsked = new ArrayList<>();
    private final ParamTyping.Door door = (secret, field) -> {
        doorAsked.add(secret.name() + " at " + field);
        return Typed.typed();
    };

    @BeforeEach
    void dealt() {
        ParamTyping.forgetTyped();
        ParamsMemory.groups(List.of(SignInParams.class));
        SignInParams.dealt = new Login("farm@example.com", Secret.of("farm password"), Secret.of(""));
    }

    @AfterEach
    void forget() {
        SignInParams.dealt = null;
        ParamsMemory.groups(List.of());
    }

    @Test
    void aValueIsTypedAsText() {
        Button email = TextField.of(new ImageTemplate("images/email.png")).typesParameter(Login::email).submitting()
                .button();
        assertTrue(ParamTyping.press(game, email, FIELD, door).isTyped());
        assertEquals(List.of("press", "type farm@example.com ⏎"), game.done);
        assertEquals(List.of(), doorAsked);
    }

    @Test
    void aSecretOnlyGoesThroughTheDoorByName() {
        Button password = TextField.of(new ImageTemplate("images/password.png")).typesSecret(Login::password)
                .submitting().button();
        assertTrue(ParamTyping.press(game, password, FIELD, door).isTyped());
        assertEquals(List.of("farm password at " + FIELD), doorAsked);
        assertTrue(game.done.stream().noneMatch(each -> each.startsWith("type")), "the run types no secret: " + game.done);
        assertTrue(game.done.getLast().startsWith("keys"), "Enter after: " + game.done);
        Point middle = FIELD.center();
        assertTrue(game.done.contains("told " + middle.x() + "," + middle.y()),
                "the door's tap is told to the live view: " + game.done);
    }

    @Test
    void aSecretIsTypedOncePerRunAndASecondTypingEndsTheRun() {
        Button password = TextField.of(new ImageTemplate("images/password.png")).typesSecret(Login::password)
                .submitting().button();
        assertTrue(ParamTyping.press(game, password, FIELD, door).isTyped());
        Ending.Failed ended = assertThrows(Ending.Failed.class,
                () -> ParamTyping.press(game, password, FIELD, door));
        assertTrue(ended.getMessage().contains("goes round"), ended.getMessage());
        assertEquals(List.of("farm password at " + FIELD), doorAsked, "the door is asked once");
    }

    @Test
    void aRefusedSecretIsNotCountedAsTyped() {
        Button password = TextField.of(new ImageTemplate("images/password.png")).typesSecret(Login::password)
                .button();
        ParamTyping.Door refusing = (secret, field) -> Typed.refused("nothing answers");
        assertFalse(ParamTyping.press(game, password, FIELD, refusing).isTyped());
        assertTrue(ParamTyping.press(game, password, FIELD, door).isTyped(), "a refusal typed nothing");
    }

    @Test
    void aBlankValuePressesNothing() {
        Button code = TextField.of(new ImageTemplate("images/code.png")).typesSecret(Login::code).button();
        Typed typed = ParamTyping.press(game, code, FIELD, door);
        assertFalse(typed.isTyped());
        assertEquals(ParamTyping.NO_VALUE, typed.why());
        SignInParams.dealt = null;
        Button email = TextField.of(new ImageTemplate("images/email.png")).typesParameter(Login::email).button();
        assertEquals(ParamTyping.NO_VALUE, ParamTyping.press(game, email, FIELD, door).why());
        assertEquals(List.of(), game.done);
        assertEquals(List.of(), doorAsked);
    }

    @Test
    void aSecretIsNeverTypedAsText() {
        Button password = TextField.of(new ImageTemplate("images/password.png")).typesParameter(Login::password)
                .button();
        Typed typed = ParamTyping.press(game, password, FIELD, door);
        assertFalse(typed.isTyped());
        assertTrue(typed.why().contains("typesSecret"), typed.why());
        assertEquals(List.of(), game.done);
    }

    @Test
    void aPartNoParameterHoldsIsRefusedWithItsWords() {
        ParamsMemory.groups(List.of());
        Button email = TextField.of(new ImageTemplate("images/email.png")).typesParameter(Login::email).button();
        Typed typed = ParamTyping.press(game, email, FIELD, door);
        assertTrue(typed.why().contains("no parameter of that type"), typed.why());
        assertTrue(ParamTyping.dealt(email).isEmpty(), "Discovery leaves it untried");
        assertEquals(List.of(), game.done);
    }

    @Test
    void theDoorsRefusalIsTheFieldsAndEnterIsNotPressed() {
        Button password = TextField.of(new ImageTemplate("images/password.png")).typesSecret(Login::password)
                .submitting().button();
        Typed typed = ParamTyping.press(game, password, FIELD, ParamTyping.door());
        assertFalse(typed.isTyped());
        assertTrue(typed.why().contains("farm password"), typed.why());
        assertEquals(List.of(), game.done);
    }

    /** The SDK's account parameter, as a bot's Game group holds it. */
    @Param
    public static class AccountParams {
        static Account dealt;

        public Account account() {
            return dealt;
        }
    }

    /**
     * A field types the dealt account of the book (2026-11-28): its address as text, its password by the book's
     * secret key only, so no bot keeps a login of its own.
     */
    @Test
    void anAccountOfTheBookTypesItsAddressAndItsPasswordByTheBooksKey() {
        ParamsMemory.groups(List.of(AccountParams.class));
        AccountParams.dealt = Account.google("a@example.com");
        try {
            Button email = TextField.of(new ImageTemplate("images/email.png")).typesParameter(Account::login).button();
            Typed typed = ParamTyping.press(game, email, FIELD, door);
            assertTrue(typed.isTyped(), typed.why());
            assertEquals(List.of("press", "type a@example.com"), game.done);

            Button password = TextField.of(new ImageTemplate("images/password.png")).typesSecret(Account::password)
                    .button();
            assertTrue(ParamTyping.press(game, password, FIELD, door).isTyped());
            assertEquals(List.of(Account.google("a@example.com") + " at " + FIELD), doorAsked);
        } finally {
            AccountParams.dealt = null;
        }
    }
}
